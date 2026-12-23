package com.example.shoetracker

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import com.example.shoetracker.data.local.SettingsManager
import com.example.shoetracker.data.model.ShoeRecord
import com.example.shoetracker.data.nfc.NfcManager
import com.example.shoetracker.data.update.UpdateState
import com.example.shoetracker.ui.AppNavigation
import com.example.shoetracker.ui.ImportViewModel
import com.example.shoetracker.ui.SessionsViewModel
import com.example.shoetracker.ui.ShoeViewModel
import com.example.shoetracker.ui.UiState
import com.example.shoetracker.ui.theme.ShoeTrackerTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {

    private val viewModel: ShoeViewModel by viewModels()
    private val importViewModel: ImportViewModel by viewModels()
    private val sessionsViewModel: SessionsViewModel by viewModels()
    private lateinit var nfcManager: NfcManager
    private val pendingSharedRouteTrigger = MutableStateFlow(false)
    private var pendingShoeCategory: String = ShoeRecord.DEFAULT_CATEGORY

    private val authLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        viewModel.clearState()
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.handleSignInResult(result.data!!)
        } else {
            Toast.makeText(this, "Sign-in was cancelled or failed.", Toast.LENGTH_SHORT).show()
        }
    }

    private val healthPermissionLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { _ ->
        viewModel.refreshDiagnostics()
        viewModel.startLiveUpdates()
        importViewModel.refreshWorkouts()
    }

    private val exercisePermissionLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { _ ->
        viewModel.refreshDiagnostics()
        importViewModel.refreshWorkouts()
    }

    private val activityRecognitionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshDiagnostics()
        viewModel.startLiveUpdates()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    private val exportCsvLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) viewModel.exportDataToCsv(this, uri)
    }

    private val openRouteFileLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importViewModel.parseRouteUri(this, uri)
    }

    private val openCalibrationRouteLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importViewModel.parseFlatRouteForCalibration(this, uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        nfcManager = NfcManager(this)

        viewModel.initializeAuth()
        viewModel.checkForUpdates(silent = true)
        requestTrackingPermissionsIfNeeded(onlyIfMissing = true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        handleIncomingIntent(intent)

        setContent {
            val darkModeSetting by viewModel.settingsManager.darkMode.collectAsState()
            val useDynamicColor by viewModel.settingsManager.useDynamicColor.collectAsState()
            val uiState by viewModel.uiState.collectAsState()
            val openImportFromShare by pendingSharedRouteTrigger.collectAsState()
            val isSystemDark = isSystemInDarkTheme()
            val useDarkTheme = when (darkModeSetting) {
                SettingsManager.DARK_MODE_LIGHT -> false
                SettingsManager.DARK_MODE_DARK -> true
                else -> isSystemDark
            }

            if (uiState is UiState.AuthRequired) {
                (uiState as UiState.AuthRequired).intent?.let { authLauncher.launch(it) }
                viewModel.clearState()
            }

            ShoeTrackerTheme(darkTheme = useDarkTheme, dynamicColor = useDynamicColor) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppNavigation(
                        viewModel = viewModel,
                        importViewModel = importViewModel,
                        sessionsViewModel = sessionsViewModel,
                        darkModeSetting = darkModeSetting,
                        useDynamicColor = useDynamicColor,
                        openImportTrigger = openImportFromShare,
                        onSharedImportConsumed = { pendingSharedRouteTrigger.value = false },
                        onRequestTrackingPermissions = { requestTrackingPermissionsIfNeeded(onlyIfMissing = false) },
                        onRequestExercisePermissions = { requestExercisePermissions() },
                        onPickRouteFile = { openRouteFileLauncher.launch(arrayOf("*/*")) },
                        onPickCalibrationRouteFile = { openCalibrationRouteLauncher.launch(arrayOf("*/*")) },
                        onOpenHealthConnect = { openHealthConnectSettings() },
                        onOpenUrlInBrowser = { openUrlInBrowser(it) },
                        onCopyToClipboard = { label, text -> copyToClipboard(label, text) },
                        onExportCsv = { exportCsvLauncher.launch("shoes_export.csv") },
                        onInstallApk = { installApk(it) },
                        onPendingNfcShoeSet = { name, category ->
                            viewModel.pendingShoeName = name
                            pendingShoeCategory = category ?: ShoeRecord.DEFAULT_CATEGORY
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        nfcManager.enableForegroundDispatch()
        viewModel.refreshFromLocalLedger()
        sessionsViewModel.refresh()
    }

    override fun onPause() {
        super.onPause()
        nfcManager.disableForegroundDispatch()
        viewModel.stopLiveUpdates()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
                    importViewModel.parseRouteUri(this, it)
                    pendingSharedRouteTrigger.value = true
                }
            }
            Intent.ACTION_VIEW -> {
                intent.data?.let {
                    importViewModel.parseRouteUri(this, it)
                    pendingSharedRouteTrigger.value = true
                }
            }
            NfcAdapter.ACTION_NDEF_DISCOVERED,
            NfcAdapter.ACTION_TECH_DISCOVERED,
            NfcAdapter.ACTION_TAG_DISCOVERED -> handleNfcIntent(intent)
        }
    }

    private fun requestTrackingPermissionsIfNeeded(onlyIfMissing: Boolean) {
        lifecycleScope.launch {
            if (viewModel.healthConnectManager.isAvailable()) {
                val missing = !viewModel.healthConnectManager.hasAllPermissions()
                if (!onlyIfMissing || missing) {
                    healthPermissionLauncher.launch(viewModel.healthConnectManager.requiredPermissions)
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED
            ) {
                activityRecognitionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
            }
        }
    }

    private fun requestExercisePermissions() {
        if (viewModel.healthConnectManager.isAvailable()) {
            exercisePermissionLauncher.launch(viewModel.healthConnectManager.exercisePermissions)
        } else {
            openHealthConnectSettings()
        }
    }

    private fun openHealthConnectSettings() {
        try {
            startActivity(viewModel.healthConnectManager.createManageHealthConnectIntent())
        } catch (_: Exception) {
            Toast.makeText(this, "Could not open Health Connect", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openUrlInBrowser(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(this, "Could not open browser", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyToClipboard(label: String, text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(this, "$label copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    private fun installApk(ready: UpdateState.ReadyToInstall) {
        if (!viewModel.updateManager.canInstallPackages()) {
            Toast.makeText(this, "Allow \"Install unknown apps\" for Shoe Tracker, then tap Install.", Toast.LENGTH_LONG).show()
            startActivity(viewModel.updateManager.createUnknownSourcesSettingsIntent())
            return
        }
        try {
            startActivity(viewModel.updateManager.createInstallIntent(ready.apkFile))
        } catch (e: Exception) {
            Toast.makeText(this, "Install failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun handleNfcIntent(intent: Intent) {
        val pairingShoe = viewModel.pendingPairingShoe.value
        val pendingName = viewModel.pendingShoeName
        when {
            pairingShoe != null -> {
                val success = nfcManager.writeShoeId(intent, pairingShoe.shoeId)
                Toast.makeText(this, if (success) "Paired tag with ${pairingShoe.name}!" else "Failed to write NFC tag.", Toast.LENGTH_SHORT).show()
                if (success) viewModel.cancelNfcPairing()
            }
            pendingName != null -> {
                val newShoeId = UUID.randomUUID().toString()
                val success = nfcManager.writeShoeId(intent, newShoeId)
                Toast.makeText(this, if (success) "Tag initialized!" else "Failed to write NFC tag.", Toast.LENGTH_SHORT).show()
                if (success) {
                    viewModel.pendingShoeName = null
                    viewModel.saveNewShoe(newShoeId, pendingName, pendingShoeCategory)
                    pendingShoeCategory = ShoeRecord.DEFAULT_CATEGORY
                }
            }
            else -> {
                val shoeId = nfcManager.readShoeId(intent)
                if (shoeId != null) viewModel.onNfcShoeScanned(shoeId)
                else Toast.makeText(this, "Unrecognized tag or read error.", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
