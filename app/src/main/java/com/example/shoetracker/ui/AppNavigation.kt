package com.example.shoetracker.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.shoetracker.data.update.UpdateState
import com.example.shoetracker.ui.components.NfcScanConfirmDialog
import com.example.shoetracker.ui.components.UpdateAvailableDialog
import com.example.shoetracker.ui.screens.AddShoeScreen
import com.example.shoetracker.ui.screens.ImportActivityScreen
import com.example.shoetracker.ui.screens.SessionsScreen
import com.example.shoetracker.ui.screens.SettingsScreen
import com.example.shoetracker.ui.screens.SyncScreen
import java.util.UUID

@Composable
fun AppNavigation(
    viewModel: ShoeViewModel,
    importViewModel: ImportViewModel,
    sessionsViewModel: SessionsViewModel,
    darkModeSetting: String,
    useDynamicColor: Boolean,
    openImportTrigger: Boolean,
    onSharedImportConsumed: () -> Unit,
    onRequestTrackingPermissions: () -> Unit,
    onRequestExercisePermissions: () -> Unit,
    onPickRouteFile: () -> Unit,
    onPickCalibrationRouteFile: () -> Unit,
    onOpenHealthConnect: () -> Unit,
    onOpenUrlInBrowser: (String) -> Unit,
    onCopyToClipboard: (label: String, text: String) -> Unit,
    onExportCsv: () -> Unit,
    onInstallApk: (UpdateState.ReadyToInstall) -> Unit,
    onPendingNfcShoeSet: (name: String?, category: String?) -> Unit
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
    val strideMeters by viewModel.settingsManager.strideLengthMeters.collectAsState()
    val runStrideMeters by viewModel.settingsManager.runStrideLengthMeters.collectAsState()
    val strideSourceLabel by viewModel.settingsManager.strideSourceLabel.collectAsState()
    val shoeCategories by viewModel.settingsManager.shoeCategories.collectAsState()
    val sortOrder by viewModel.settingsManager.shoeSortOrder.collectAsState()
    var showUpdateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(openImportTrigger) {
        if (openImportTrigger) {
            onSharedImportConsumed()
            navController.navigate("import_screen") { launchSingleTop = true }
        }
    }

    NavHost(navController = navController, startDestination = "sync_screen") {
        composable("sync_screen") {
            SyncScreen(
                uiState = uiState,
                shoes = shoes,
                shoeCategories = shoeCategories,
                sortOrder = sortOrder,
                pendingPairingShoe = pendingPairingShoe,
                distanceUnit = distanceUnit,
                enableStepTracking = enableStepTracking,
                activeShoeLiveStats = activeShoeLiveStats,
                trackingDiagnostics = trackingDiagnostics,
                updateState = updateState,
                snackbarMessage = snackbarMessage,
                onClearSnackbar = { viewModel.clearSnackbar() },
                onSortOrderChanged = { viewModel.settingsManager.setShoeSortOrder(it) },
                onNavigateToAddShoe = { navController.navigate("add_shoe_screen") },
                onNavigateToImport = { navController.navigate("import_screen") },
                onNavigateToSessions = { navController.navigate("sessions_screen") },
                onNavigateToSettings = { navController.navigate("settings_screen") },
                onToggleShoeState = { viewModel.toggleShoeState(it) },
                onUpdateShoe = { id, name, steps, distKm, goal, category ->
                    viewModel.updateShoe(id, name, steps, distKm, goal, category)
                },
                onDeleteShoe = { viewModel.deleteShoe(it) },
                onStartNfcPairing = { viewModel.startNfcPairing(it) },
                onCancelNfcPairing = { viewModel.cancelNfcPairing() },
                onImportForShoe = { shoeId -> navController.navigate("import_screen?shoeId=$shoeId") },
                onViewSessionsForShoe = { shoeId -> navController.navigate("sessions_screen?shoeId=$shoeId") },
                onMoveShoeByIndex = { from, to -> viewModel.moveShoeLocal(from, to) },
                onSyncLedger = { viewModel.syncLedger() },
                onManualSyncNow = { viewModel.manualSyncNow() },
                onRequestPermissions = onRequestTrackingPermissions,
                onOpenUpdateDialog = { showUpdateDialog = true }
            )
        }
        composable(
            route = "sessions_screen?shoeId={shoeId}",
            arguments = listOf(navArgument("shoeId") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { backStackEntry ->
            val preselectedShoeId = backStackEntry.arguments?.getString("shoeId")
            val sessions by sessionsViewModel.sessions.collectAsState()
            val selectedShoeId by sessionsViewModel.selectedShoeId.collectAsState()
            val selectedCategory by sessionsViewModel.selectedCategory.collectAsState()

            LaunchedEffect(preselectedShoeId) {
                sessionsViewModel.setShoeFilter(preselectedShoeId)
                sessionsViewModel.setCategoryFilter(null)
                sessionsViewModel.refresh()
            }

            SessionsScreen(
                sessions = sessions,
                shoes = shoes,
                selectedShoeId = selectedShoeId,
                selectedCategory = selectedCategory,
                distanceUnit = distanceUnit,
                snackbarMessage = snackbarMessage,
                onClearSnackbar = { viewModel.clearSnackbar() },
                onShoeFilterChanged = { sessionsViewModel.setShoeFilter(it) },
                onCategoryFilterChanged = { sessionsViewModel.setCategoryFilter(it) },
                onDeleteSession = { session, subtract ->
                    viewModel.deleteSessionRecord(session, subtract) { sessionsViewModel.refresh() }
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }
        composable(
            route = "import_screen?shoeId={shoeId}",
            arguments = listOf(navArgument("shoeId") { type = NavType.StringType; nullable = true; defaultValue = null })
        ) { backStackEntry ->
            val preselectedShoeId = backStackEntry.arguments?.getString("shoeId")
            val workouts by importViewModel.workouts.collectAsState()
            val isLoadingWorkouts by importViewModel.isLoadingWorkouts.collectAsState()
            val workoutsError by importViewModel.workoutsError.collectAsState()
            val hasExercisePermission by importViewModel.hasExercisePermission.collectAsState()
            val daysBack by importViewModel.daysBack.collectAsState()
            val includeAllTypes by importViewModel.includeAllTypes.collectAsState()
            val batchMode by importViewModel.batchMode.collectAsState()
            val selectedIds by importViewModel.selectedSessionIds.collectAsState()
            val pendingPreview by importViewModel.pendingPreview.collectAsState()
            val duplicateRecord by importViewModel.duplicateRecord.collectAsState()
            val importHistory by importViewModel.importHistory.collectAsState()
            val importedKeys by importViewModel.importedSourceKeys.collectAsState()
            val importStatus by importViewModel.statusMessage.collectAsState()

            LaunchedEffect(Unit) { importViewModel.refreshAll() }

            ImportActivityScreen(
                shoes = shoes,
                preselectedShoeId = preselectedShoeId,
                distanceUnit = distanceUnit,
                savedStrideMeters = strideMeters,
                savedRunStrideMeters = runStrideMeters,
                workouts = workouts,
                isLoadingWorkouts = isLoadingWorkouts,
                workoutsError = workoutsError,
                hasExercisePermission = hasExercisePermission,
                daysBack = daysBack,
                includeAllTypes = includeAllTypes,
                batchMode = batchMode,
                selectedSessionIds = selectedIds,
                pendingPreview = pendingPreview,
                duplicateRecord = duplicateRecord,
                importHistory = importHistory,
                importedSourceKeys = importedKeys,
                statusMessage = importStatus,
                snackbarMessage = snackbarMessage,
                onClearStatusMessage = { importViewModel.clearStatusMessage() },
                onClearSnackbar = { viewModel.clearSnackbar() },
                onPickRouteFile = onPickRouteFile,
                onRequestExercisePermission = onRequestExercisePermissions,
                onRefreshWorkouts = { importViewModel.refreshWorkouts() },
                onDaysBackChanged = { importViewModel.setDaysBack(it) },
                onIncludeAllTypesChanged = { importViewModel.setIncludeAllTypes(it) },
                onWorkoutClick = { session ->
                    if (batchMode) importViewModel.toggleWorkoutSelection(session.sessionId)
                    else importViewModel.openWorkoutPreview(session)
                },
                onToggleBatchMode = { importViewModel.toggleBatchMode() },
                onGetSelectedActivities = { importViewModel.getSelectedWorkoutsAsActivities() },
                onConfirmImport = { shoeId, list ->
                    viewModel.importActivitiesToShoe(shoeId, list) {
                        importViewModel.clearBatchSelection()
                        importViewModel.refreshHistory()
                        sessionsViewModel.refresh()
                    }
                },
                onCalibrateFromRoute = { walk, run, label ->
                    viewModel.settingsManager.setManualStride(walk ?: strideMeters, run ?: runStrideMeters, label)
                },
                onDismissPreview = { importViewModel.dismissPreview() },
                onUndoImport = { rec ->
                    viewModel.undoImportedActivity(rec) {
                        importViewModel.refreshHistory()
                        sessionsViewModel.refresh()
                    }
                },
                onNavigateBack = { navController.popBackStack() }
            )
        }
        composable("add_shoe_screen") {
            AddShoeScreen(
                uiState = uiState,
                categories = shoeCategories,
                onInitializeTag = { name, category -> onPendingNfcShoeSet(name, category) },
                onCancelInitializeTag = { onPendingNfcShoeSet(null, null) },
                onAddWithoutNfc = { name, category -> viewModel.saveNewShoe(UUID.randomUUID().toString(), name, category) },
                onNavigateBack = { onPendingNfcShoeSet(null, null); navController.popBackStack() }
            )
        }
        composable("settings_screen") {
            val autoSync by viewModel.settingsManager.autoSync.collectAsState()
            val signedInEmail by viewModel.signedInEmail.collectAsState()
            val showNotif by viewModel.settingsManager.showActiveShoeNotification.collectAsState()
            val defaultGoal by viewModel.settingsManager.defaultStepGoal.collectAsState()
            val trackingSource by viewModel.settingsManager.trackingSource.collectAsState()
            val instantNfc by viewModel.settingsManager.instantNfcToggle.collectAsState()
            val githubRepo by viewModel.settingsManager.githubRepo.collectAsState()
            val calibratedFlatRoute by importViewModel.calibrationFlatRoute.collectAsState()

            SettingsScreen(
                signedInEmail = signedInEmail,
                showActiveShoeNotification = showNotif,
                defaultStepGoal = defaultGoal,
                enableStepTracking = enableStepTracking,
                trackingSource = trackingSource,
                strideLengthMeters = strideMeters,
                runStrideLengthMeters = runStrideMeters,
                strideSourceLabel = strideSourceLabel,
                calibratedFlatRoute = calibratedFlatRoute,
                canUseStepSensor = viewModel.trackingCoordinator.stepSensorManager.canReadSensor(),
                trackingDiagnostics = trackingDiagnostics,
                instantNfcToggle = instantNfc,
                shoeCategories = shoeCategories,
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
                onSaveManualStride = { walk, run, label -> viewModel.settingsManager.setManualStride(walk, run, label) },
                onAutoCalibrateStride = { viewModel.autoCalibrateStride(force = true) },
                onPickFlatRouteForCalibration = onPickCalibrationRouteFile,
                onClearFlatRouteForCalibration = { importViewModel.clearCalibrationFlatRoute() },
                onReadLiveSensorSteps = { viewModel.trackingCoordinator.stepSensorManager.readCurrentCumulativeSteps() },
                onInstantNfcToggleChanged = { viewModel.settingsManager.setInstantNfcToggle(it) },
                onAddShoeCategory = { viewModel.settingsManager.addShoeCategory(it) },
                onRemoveShoeCategory = { viewModel.settingsManager.removeShoeCategory(it) },
                onGithubRepoChanged = { viewModel.settingsManager.setGithubRepo(it) },
                onCheckForUpdates = { viewModel.checkForUpdates(silent = false) },
                onOpenUpdateDialog = { showUpdateDialog = true },
                onOpenGitHubIssue = onOpenUrlInBrowser,
                onCopyReport = onCopyToClipboard,
                onRequestPermissions = onRequestTrackingPermissions,
                onOpenHealthConnect = onOpenHealthConnect,
                onSignOut = { viewModel.signOutAccount() },
                onSignIn = { viewModel.triggerSignIn() },
                onManualSyncNow = { viewModel.manualSyncNow() },
                onWipeData = { viewModel.wipeAllData() },
                onExportCsv = onExportCsv,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }

    pendingNfcConfirmShoe?.let { shoe ->
        NfcScanConfirmDialog(shoe, onConfirm = { viewModel.confirmNfcToggle() }, onDismiss = { viewModel.dismissNfcConfirm() })
    }

    if (showUpdateDialog || updateState is UpdateState.Downloading || updateState is UpdateState.ReadyToInstall) {
        UpdateAvailableDialog(
            state = updateState,
            onDownload = { viewModel.downloadAndInstallUpdate(it) },
            onInstall = onInstallApk,
            onDismiss = {
                showUpdateDialog = false
                if (updateState !is UpdateState.UpdateAvailable) viewModel.dismissUpdate()
            }
        )
    }
}
