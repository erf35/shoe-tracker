package com.example.shoetracker

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.shoetracker.data.local.SettingsManager
import com.example.shoetracker.data.nfc.NfcManager
import com.example.shoetracker.ui.ShoeViewModel
import com.example.shoetracker.ui.UiState
import com.example.shoetracker.ui.screens.AddShoeScreen
import com.example.shoetracker.ui.screens.SettingsScreen
import com.example.shoetracker.ui.screens.SyncScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: ShoeViewModel by viewModels()
    private lateinit var nfcManager: NfcManager

    private val authLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        viewModel.clearState()
        if (result.resultCode == android.app.Activity.RESULT_OK && result.data != null) {
            viewModel.handleSignInResult(result.data!!)
        } else {
            Toast.makeText(this, "Sign-in was cancelled or failed.", Toast.LENGTH_SHORT).show()
        }
    }

    private val healthPermissionLauncher = registerForActivityResult(
        androidx.health.connect.client.PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        if (granted.containsAll(viewModel.healthConnectManager.requiredPermissions)) {
            Toast.makeText(this, "Health Connect permissions granted", Toast.LENGTH_SHORT).show()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(this, "Notifications disabled for active shoe status", Toast.LENGTH_SHORT).show()
        }
    }

    private val exportCsvLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            viewModel.exportDataToCsv(this, uri)
        } else {
            Toast.makeText(this, "Export cancelled", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nfcManager = NfcManager(this)
        
        viewModel.initializeAuth()
        
        lifecycleScope.launch {
            if (!viewModel.healthConnectManager.hasAllPermissions()) {
                healthPermissionLauncher.launch(viewModel.healthConnectManager.requiredPermissions)
            }
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        handleNfcIntent(intent)

        setContent {
            val darkModeSetting by viewModel.settingsManager.darkMode.collectAsState()
            val isSystemDark = isSystemInDarkTheme()
            val useDarkTheme = when (darkModeSetting) {
                SettingsManager.DARK_MODE_LIGHT -> false
                SettingsManager.DARK_MODE_DARK -> true
                else -> isSystemDark
            }

            com.example.shoetracker.ui.theme.ShoeTrackerTheme(darkTheme = useDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    val uiState = viewModel.uiState.collectAsState().value
                    val distanceUnit by viewModel.settingsManager.distanceUnit.collectAsState()
                    val enableStepTracking by viewModel.settingsManager.enableStepTracking.collectAsState()

                    if (uiState is UiState.AuthRequired) {
                        if (uiState.intent != null) {
                            authLauncher.launch(uiState.intent)
                        } else {
                            Toast.makeText(this@MainActivity, "Sign-in intent is missing", Toast.LENGTH_SHORT).show()
                        }
                        viewModel.clearState()
                    }

                    NavHost(navController = navController, startDestination = "sync_screen") {
                        composable("sync_screen") {
                            val shoes = viewModel.shoes.collectAsState().value
                            val pendingPairingShoe = viewModel.pendingPairingShoe.collectAsState().value
                            SyncScreen(
                                uiState = uiState,
                                shoes = shoes,
                                pendingPairingShoe = pendingPairingShoe,
                                distanceUnit = distanceUnit,
                                enableStepTracking = enableStepTracking,
                                onNavigateToAddShoe = { navController.navigate("add_shoe_screen") },
                                onNavigateToSettings = { navController.navigate("settings_screen") },
                                onToggleShoeState = { shoeId -> viewModel.toggleShoeState(shoeId) },
                                onUpdateShoe = { shoeId, name, steps, distance, goal -> viewModel.updateShoe(shoeId, name, steps, distance, goal) },
                                onDeleteShoe = { shoeId -> viewModel.deleteShoe(shoeId) },
                                onStartNfcPairing = { shoe -> viewModel.startNfcPairing(shoe) },
                                onCancelNfcPairing = { viewModel.cancelNfcPairing() },
                                onMoveShoeByIndex = { from, to -> viewModel.moveShoeLocal(from, to) },
                                onSyncLedger = { viewModel.syncLedger() }
                            )
                        }
                        composable("add_shoe_screen") {
                            AddShoeScreen(
                                uiState = uiState,
                                onInitializeTag = { name -> viewModel.pendingShoeName = name },
                                onAddWithoutNfc = { name ->
                                    val newShoeId = java.util.UUID.randomUUID().toString()
                                    viewModel.saveNewShoe(newShoeId, name)
                                },
                                onNavigateBack = { 
                                    viewModel.pendingShoeName = null
                                    navController.popBackStack() 
                                }
                            )
                        }
                        composable("settings_screen") {
                            val settingsDistUnit by viewModel.settingsManager.distanceUnit.collectAsState()
                            val darkMode by viewModel.settingsManager.darkMode.collectAsState()
                            val autoSync by viewModel.settingsManager.autoSync.collectAsState()
                            val signedInEmail by viewModel.signedInEmail.collectAsState()
                            val showActiveShoeNotification by viewModel.settingsManager.showActiveShoeNotification.collectAsState()
                            val defaultStepGoal by viewModel.settingsManager.defaultStepGoal.collectAsState()

                            SettingsScreen(
                                signedInEmail = signedInEmail,
                                showActiveShoeNotification = showActiveShoeNotification,
                                defaultStepGoal = defaultStepGoal,
                                enableStepTracking = enableStepTracking,
                                distanceUnit = settingsDistUnit,
                                darkMode = darkMode,
                                autoSync = autoSync,
                                onDistanceUnitChanged = { viewModel.settingsManager.setDistanceUnit(it) },
                                onDarkModeChanged = { viewModel.settingsManager.setDarkMode(it) },
                                onAutoSyncChanged = { viewModel.settingsManager.setAutoSync(it) },
                                onShowActiveShoeNotificationChanged = { viewModel.setShowActiveShoeNotification(it) },
                                onDefaultStepGoalChanged = { viewModel.setDefaultStepGoal(it) },
                                onEnableStepTrackingChanged = { viewModel.setEnableStepTracking(it) },
                                onSignOut = { viewModel.signOutAccount() },
                                onSignIn = { viewModel.triggerSignIn() },
                                onWipeData = { viewModel.wipeAllData() },
                                onExportCsv = { exportCsvLauncher.launch("shoes_export.csv") },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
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
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNfcIntent(intent)
    }

    private fun handleNfcIntent(intent: Intent?) {
        intent ?: return
        if (intent.action != android.nfc.NfcAdapter.ACTION_NDEF_DISCOVERED &&
            intent.action != android.nfc.NfcAdapter.ACTION_TECH_DISCOVERED &&
            intent.action != android.nfc.NfcAdapter.ACTION_TAG_DISCOVERED) {
            return
        }

        val pairingShoe = viewModel.pendingPairingShoe.value
        val pendingName = viewModel.pendingShoeName

        if (pairingShoe != null) {
            val success = nfcManager.writeShoeId(intent, pairingShoe.shoeId)
            if (success) {
                Toast.makeText(this@MainActivity, "NFC tag paired with ${pairingShoe.name}!", Toast.LENGTH_SHORT).show()
                viewModel.cancelNfcPairing()
            } else {
                Toast.makeText(this@MainActivity, "Failed to write to NFC tag.", Toast.LENGTH_SHORT).show()
            }
        } else if (pendingName != null) {
            val newShoeId = java.util.UUID.randomUUID().toString()
            val success = nfcManager.writeShoeId(intent, newShoeId)
            if (success) {
                Toast.makeText(this@MainActivity, "Tag initialized successfully!", Toast.LENGTH_SHORT).show()
                viewModel.pendingShoeName = null
                viewModel.saveNewShoe(newShoeId, pendingName)
            } else {
                Toast.makeText(this@MainActivity, "Failed to write to NFC tag.", Toast.LENGTH_SHORT).show()
            }
        } else {
            val shoeId = nfcManager.readShoeId(intent)
            if (shoeId != null) {
                val shoe = viewModel.shoes.value.find { it.shoeId == shoeId }
                val shoeName = shoe?.name ?: "this shoe"
                val action = if (shoe?.isActive == true) "stop" else "start"
                
                android.app.AlertDialog.Builder(this)
                    .setTitle("NFC Scanned")
                    .setMessage("Do you want to $action tracking for $shoeName?")
                    .setPositiveButton("Yes") { _, _ ->
                        viewModel.toggleShoeState(shoeId)
                    }
                    .setNegativeButton("No", null)
                    .show()
            } else {
                Toast.makeText(this, "Unrecognized tag or read error.", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

