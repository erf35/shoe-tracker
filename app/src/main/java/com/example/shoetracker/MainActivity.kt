package com.example.shoetracker

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.shoetracker.data.local.SettingsManager
import com.example.shoetracker.data.nfc.NfcManager
import com.example.shoetracker.data.update.UpdateState
import com.example.shoetracker.ui.ShoeViewModel
import com.example.shoetracker.ui.UiState
import com.example.shoetracker.ui.components.NfcScanConfirmDialog
import com.example.shoetracker.ui.components.UpdateAvailableDialog
import com.example.shoetracker.ui.screens.AddShoeScreen
import com.example.shoetracker.ui.screens.SettingsScreen
import com.example.shoetracker.ui.screens.SyncScreen
import com.example.shoetracker.ui.theme.ShoeTrackerTheme
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {

    private val viewModel: ShoeViewModel by viewModels()
    private lateinit var nfcManager: NfcManager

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
        if (uri != null) {
            viewModel.exportDataToCsv(this, uri)
        }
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

        handleNfcIntent(intent)

        setContent {
            val darkModeSetting by viewModel.settingsManager.darkMode.collectAsState()
            val useDynamicColor by viewModel.settingsManager.useDynamicColor.collectAsState()
            val isSystemDark = isSystemInDarkTheme()
            val useDarkTheme = when (darkModeSetting) {
                SettingsManager.DARK_MODE_LIGHT -> false
                SettingsManager.DARK_MODE_DARK -> true
                else -> isSystemDark
            }

            ShoeTrackerTheme(darkTheme = useDarkTheme, dynamicColor = useDynamicColor) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    val uiState by viewModel.uiState.collectAsState()
                    val shoes by viewModel.shoes.collectAsState()
                    val pendingPairingShoe by viewModel.pendingPairingShoe.collectAsState()
                    val pendingNfcConfirmShoe by viewModel.pendingNfcConfirmShoe.collectAsState()
                    val activeShoeLiveStats by viewModel.activeShoeLiveStats.collectAsState()
                    val trackingDiagnostics by viewModel.trackingDiagnostics.collectAsState()
                    val updateState by viewModel.updateState.collectAsState()
                    val snackbarMessage by viewModel.snackbarMessage.collectAsState()
                    val distanceUnit by viewModel.settingsManager.distanceUnit.collectAsState()
                    val enableStepTracking by viewModel.settingsManager.enableStepTracking.collectAsState()
                    var showUpdateDialog by remember { mutableStateOf(false) }

                    if (uiState is UiState.AuthRequired) {
                        val intent = (uiState as UiState.AuthRequired).intent
                        if (intent != null) authLauncher.launch(intent)
                        viewModel.clearState()
                    }

                    NavHost(navController = navController, startDestination = "sync_screen") {
                        composable("sync_screen") {
                            SyncScreen(
                                uiState = uiState,
                                shoes = shoes,
                                pendingPairingShoe = pendingPairingShoe,
                                distanceUnit = distanceUnit,
                                enableStepTracking = enableStepTracking,
                                activeShoeLiveStats = activeShoeLiveStats,
                                trackingDiagnostics = trackingDiagnostics,
                                updateState = updateState,
                                snackbarMessage = snackbarMessage,
                                onClearSnackbar = { viewModel.clearSnackbar() },
                                onNavigateToAddShoe = { navController.navigate("add_shoe_screen") },
                                onNavigateToSettings = { navController.navigate("settings_screen") },
                                onToggleShoeState = { viewModel.toggleShoeState(it) },
                                onUpdateShoe = { id, name, steps, distKm, goal -> viewModel.updateShoe(id, name, steps, distKm, goal) },
                                onDeleteShoe = { viewModel.deleteShoe(it) },
                                onStartNfcPairing = { viewModel.startNfcPairing(it) },
                                onCancelNfcPairing = { viewModel.cancelNfcPairing() },
                                onMoveShoeByIndex = { from, to -> viewModel.moveShoeLocal(from, to) },
                                onSyncLedger = { viewModel.syncLedger() },
                                onManualSyncNow = { viewModel.manualSyncNow() },
                                onRequestPermissions = { requestTrackingPermissionsIfNeeded(onlyIfMissing = false) },
                                onOpenUpdateDialog = { showUpdateDialog = true }
                            )
                        }
                        composable("add_shoe_screen") {
                            AddShoeScreen(
                                uiState = uiState,
                                onInitializeTag = { name -> viewModel.pendingShoeName = name },
                                onCancelInitializeTag = { viewModel.pendingShoeName = null },
                                onAddWithoutNfc = { name -> viewModel.saveNewShoe(UUID.randomUUID().toString(), name) },
                                onNavigateBack = {
                                    viewModel.pendingShoeName = null
                                    navController.popBackStack()
                                }
                            )
                        }
                        composable("settings_screen") {
                            val autoSync by viewModel.settingsManager.autoSync.collectAsState()
                            val signedInEmail by viewModel.signedInEmail.collectAsState()
                            val showNotif by viewModel.settingsManager.showActiveShoeNotification.collectAsState()
                            val defaultGoal by viewModel.settingsManager.defaultStepGoal.collectAsState()
                            val trackingSource by viewModel.settingsManager.trackingSource.collectAsState()
                            val strideMeters by viewModel.settingsManager.strideLengthMeters.collectAsState()
                            val instantNfc by viewModel.settingsManager.instantNfcToggle.collectAsState()
                            val githubRepo by viewModel.settingsManager.githubRepo.collectAsState()

                            SettingsScreen(
                                signedInEmail = signedInEmail,
                                showActiveShoeNotification = showNotif,
                                defaultStepGoal = defaultGoal,
                                enableStepTracking = enableStepTracking,
                                trackingSource = trackingSource,
                                strideLengthMeters = strideMeters,
                                trackingDiagnostics = trackingDiagnostics,
                                instantNfcToggle = instantNfc,
                                useDynamicColor = useDynamicColor,
                                distanceUnit = distanceUnit,
                                darkMode = darkModeSetting,
                                autoSync = autoSync,
                                githubRepo = githubRepo,
                                updateState = updateState,
                                onDistanceUnitChanged = { viewModel.settingsManager.setDistanceUnit(it) },
                                onDarkModeChanged = { viewModel.settingsManager.setDarkMode(it) },
                                onUseDynamicColorChanged = { viewModel.settingsManager.setUseDynamicColor(it) },
                                onAutoSyncChanged = { viewModel.settingsManager.setAutoSync(it) },
                                onShowActiveShoeNotificationChanged = { viewModel.setShowActiveShoeNotification(it) },
                                onDefaultStepGoalChanged = { viewModel.setDefaultStepGoal(it) },
                                onEnableStepTrackingChanged = { viewModel.setEnableStepTracking(it) },
                                onTrackingSourceChanged = { viewModel.setTrackingSource(it) },
                                onStrideLengthChanged = { viewModel.settingsManager.setStrideLengthMeters(it) },
                                onInstantNfcToggleChanged = { viewModel.settingsManager.setInstantNfcToggle(it) },
                                onGithubRepoChanged = { viewModel.settingsManager.setGithubRepo(it) },
                                onCheckForUpdates = { viewModel.checkForUpdates(silent = false) },
                                onOpenUpdateDialog = { showUpdateDialog = true },
                                onRequestPermissions = { requestTrackingPermissionsIfNeeded(onlyIfMissing = false) },
                                onOpenHealthConnect = { openHealthConnectSettings() },
                                onSignOut = { viewModel.signOutAccount() },
                                onSignIn = { viewModel.triggerSignIn() },
                                onManualSyncNow = { viewModel.manualSyncNow() },
                                onWipeData = { viewModel.wipeAllData() },
                                onExportCsv = { exportCsvLauncher.launch("shoes_export.csv") },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                    }

                    pendingNfcConfirmShoe?.let { shoe ->
                        NfcScanConfirmDialog(
                            shoe = shoe,
                            onConfirm = { viewModel.confirmNfcToggle() },
                            onDismiss = { viewModel.dismissNfcConfirm() }
                        )
                    }

                    if (showUpdateDialog || updateState is UpdateState.Downloading || updateState is UpdateState.ReadyToInstall) {
                        UpdateAvailableDialog(
                            state = updateState,
                            onDownload = { viewModel.downloadAndInstallUpdate(it) },
                            onInstall = { ready -> installApk(ready) },
                            onDismiss = {
                                showUpdateDialog = false
                                if (updateState !is UpdateState.UpdateAvailable) {
                                    viewModel.dismissUpdate()
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        nfcManager.enableForegroundDispatch()
        viewModel.refreshFromLocalLedger()
    }

    override fun onPause() {
        super.onPause()
        nfcManager.disableForegroundDispatch()
        viewModel.stopLiveUpdates()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNfcIntent(intent)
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

    private fun openHealthConnectSettings() {
        try {
            startActivity(viewModel.healthConnectManager.createManageHealthConnectIntent())
        } catch (_: Exception) {
            Toast.makeText(this, "Could not open Health Connect", Toast.LENGTH_SHORT).show()
        }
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

    private fun handleNfcIntent(intent: Intent?) {
        intent ?: return
        if (intent.action != NfcAdapter.ACTION_NDEF_DISCOVERED &&
            intent.action != NfcAdapter.ACTION_TECH_DISCOVERED &&
            intent.action != NfcAdapter.ACTION_TAG_DISCOVERED
        ) {
            return
        }

        val pairingShoe = viewModel.pendingPairingShoe.value
        val pendingName = viewModel.pendingShoeName

        when {
            pairingShoe != null -> {
                val success = nfcManager.writeShoeId(intent, pairingShoe.shoeId)
                Toast.makeText(
                    this,
                    if (success) "Paired tag with ${pairingShoe.name}!" else "Failed to write NFC tag.",
                    Toast.LENGTH_SHORT
                ).show()
                if (success) viewModel.cancelNfcPairing()
            }
            pendingName != null -> {
                val newShoeId = UUID.randomUUID().toString()
                val success = nfcManager.writeShoeId(intent, newShoeId)
                Toast.makeText(
                    this,
                    if (success) "Tag initialized!" else "Failed to write NFC tag.",
                    Toast.LENGTH_SHORT
                ).show()
                if (success) {
                    viewModel.pendingShoeName = null
                    viewModel.saveNewShoe(newShoeId, pendingName)
                }
            }
            else -> {
                val shoeId = nfcManager.readShoeId(intent)
                if (shoeId != null) {
                    viewModel.onNfcShoeScanned(shoeId)
                } else {
                    Toast.makeText(this, "Unrecognized tag or read error.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
