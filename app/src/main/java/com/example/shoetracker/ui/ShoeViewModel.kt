package com.example.shoetracker.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.shoetracker.BuildConfig
import com.example.shoetracker.data.auth.AuthManager
import com.example.shoetracker.data.drive.DriveManager
import com.example.shoetracker.data.health.HealthConnectManager
import com.example.shoetracker.data.health.LiveTrackingStats
import com.example.shoetracker.data.health.StepTrackingCoordinator
import com.example.shoetracker.data.health.StrideEstimator
import com.example.shoetracker.data.health.TrackingDiagnostics
import com.example.shoetracker.data.importer.ImportHistoryManager
import com.example.shoetracker.data.importer.ImportedActivityRecord
import com.example.shoetracker.data.importer.ParsedActivity
import com.example.shoetracker.data.local.CsvExporter
import com.example.shoetracker.data.local.LocalDataManager
import com.example.shoetracker.data.local.SettingsManager
import com.example.shoetracker.data.model.ShoeRecord
import com.example.shoetracker.data.notification.TrackingNotificationManager
import com.example.shoetracker.data.sessions.SessionHistoryManager
import com.example.shoetracker.data.sessions.TrackingSession
import com.example.shoetracker.data.update.GitHubReleaseInfo
import com.example.shoetracker.data.update.GitHubUpdateManager
import com.example.shoetracker.data.update.UpdateState
import com.example.shoetracker.widget.ShoeWidget
import com.google.api.client.googleapis.extensions.android.gms.auth.UserRecoverableAuthIOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class UiState {
    object Idle : UiState()
    object Loading : UiState()
    data class AuthRequired(val intent: Intent?) : UiState()
    data class Success(val message: String) : UiState()
    data class Error(val error: String) : UiState()
    data class ShoeStateChanged(
        val shoe: ShoeRecord,
        val stepsAdded: Long,
        val distanceAdded: Double,
        val isStarted: Boolean
    ) : UiState()
}

class ShoeViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow<UiState>(UiState.Idle)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()
    private val _shoes = MutableStateFlow<List<ShoeRecord>>(emptyList())
    val shoes: StateFlow<List<ShoeRecord>> = _shoes.asStateFlow()
    private val _signedInEmail = MutableStateFlow<String?>(null); val signedInEmail: StateFlow<String?> = _signedInEmail.asStateFlow()
    private val _pendingPairingShoe = MutableStateFlow<ShoeRecord?>(null); val pendingPairingShoe: StateFlow<ShoeRecord?> = _pendingPairingShoe.asStateFlow()
    private val _pendingNfcConfirmShoe = MutableStateFlow<ShoeRecord?>(null); val pendingNfcConfirmShoe: StateFlow<ShoeRecord?> = _pendingNfcConfirmShoe.asStateFlow()
    private val _activeShoeLiveStats = MutableStateFlow(LiveTrackingStats()); val activeShoeLiveStats: StateFlow<LiveTrackingStats> = _activeShoeLiveStats.asStateFlow()
    private val _trackingDiagnostics = MutableStateFlow(TrackingDiagnostics()); val trackingDiagnostics: StateFlow<TrackingDiagnostics> = _trackingDiagnostics.asStateFlow()
    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle); val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()
    private val _snackbarMessage = MutableStateFlow<String?>(null); val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val authManager = AuthManager(application)
    val trackingCoordinator = StepTrackingCoordinator(application)
    val healthConnectManager: HealthConnectManager get() = trackingCoordinator.healthConnectManager
    val updateManager = GitHubUpdateManager(application)
    private val localDataManager = LocalDataManager(application)
    private val importHistoryManager = ImportHistoryManager(application)
    private val sessionHistoryManager = SessionHistoryManager(application)
    private val strideEstimator = StrideEstimator(application)
    val settingsManager = SettingsManager(application)
    private val trackingNotificationManager = TrackingNotificationManager(application)
    private var driveManager: DriveManager? = null

    var pendingShoeName: String? = null
    private var liveStatsJob: Job? = null

    fun initializeAuth() {
        _shoes.value = localDataManager.getShoesLedger()
        updateTrackingNotification()
        refreshDiagnostics()
        _signedInEmail.value = authManager.getSignedInEmail()
        // Offline-first: silent sign-in only; never force an auth modal on launch.
        authManager.getSilentSignInTask()
            .addOnSuccessListener { account ->
                val googleAccount = account.account
                if (googleAccount != null) {
                    driveManager = DriveManager(getApplication(), googleAccount)
                    _signedInEmail.value = authManager.getSignedInEmail()
                    loadShoes()
                }
            }
            .addOnFailureListener {
                // Stay in offline mode until user opts in from Settings.
            }
    }

    fun handleSignInResult(intent: Intent) {
        val account = authManager.getSignedInAccount(intent)
        if (account != null) {
            driveManager = DriveManager(getApplication(), account)
            _signedInEmail.value = authManager.getSignedInEmail()
            _snackbarMessage.value = "Signed in as ${_signedInEmail.value ?: "Google Account"}"
            loadShoes()
        } else {
            _snackbarMessage.value = "Sign in failed or cancelled"
        }
    }

    fun refreshDiagnostics() {
        viewModelScope.launch {
            _trackingDiagnostics.value = trackingCoordinator.getDiagnostics()
            if (!settingsManager.isStrideManual.value) autoCalibrateStride(force = false)
        }
    }

    fun autoCalibrateStride(force: Boolean = false) {
        viewModelScope.launch {
            val result = strideEstimator.calibrate()
            if (result != null && (force || !settingsManager.isStrideManual.value)) {
                settingsManager.setCalibratedStride(result.walkStrideMeters, result.runStrideMeters, result.sourceLabel)
                if (force) _snackbarMessage.value = "Calibrated: ${String.format(java.util.Locale.US, "%.2f", result.walkStrideMeters)}m walk (${result.sourceLabel})"
            } else if (force) {
                _snackbarMessage.value = "Not enough data yet. Grant Health Connect access or enter height in Edit."
            }
        }
    }

    fun startLiveUpdates() {
        liveStatsJob?.cancel()
        liveStatsJob = viewModelScope.launch {
            while (true) {
                val activeShoe = _shoes.value.firstOrNull { it.isActive }
                if (activeShoe != null) {
                    val stats = trackingCoordinator.getLiveStats(activeShoe)
                    _activeShoeLiveStats.value = stats
                    trackingNotificationManager.updateNotification(
                        activeShoe,
                        settingsManager.showActiveShoeNotification.value,
                        stats.steps
                    )
                    delay(5000L)
                } else {
                    _activeShoeLiveStats.value = LiveTrackingStats()
                    break
                }
            }
        }
    }

    fun stopLiveUpdates() {
        liveStatsJob?.cancel()
        liveStatsJob = null
    }

    fun refreshFromLocalLedger() {
        val localShoes = localDataManager.getShoesLedger()
        if (localShoes != _shoes.value) {
            _shoes.value = localShoes
            updateTrackingNotification()
        }
        refreshDiagnostics()
        startLiveUpdates()
    }

    fun toggleShoeState(shoeId: String) {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            try {
                val result = trackingCoordinator.toggleShoe(shoeId)
                if (result == null) {
                    _uiState.value = UiState.Error("Shoe not found in ledger")
                    return@launch
                }
                _shoes.value = result.updatedLedger
                _uiState.value = UiState.ShoeStateChanged(
                    shoe = result.targetShoe,
                    stepsAdded = result.stepsAdded,
                    distanceAdded = result.distanceAddedKm,
                    isStarted = result.isStarted
                )
                result.warning?.let { _snackbarMessage.value = it }
                refreshDiagnostics()
                startLiveUpdates()
                syncToDriveIfEnabled(result.updatedLedger)
            } catch (e: Exception) {
                _uiState.value = UiState.Error("Toggle failed: ${e.message}")
            }
        }
    }

    fun onNfcShoeScanned(shoeId: String) {
        val shoe = _shoes.value.find { it.shoeId == shoeId }
        if (shoe == null) {
            _snackbarMessage.value = "Unrecognized shoe tag"
            return
        }
        if (settingsManager.instantNfcToggle.value) {
            toggleShoeState(shoe.shoeId)
        } else {
            _pendingNfcConfirmShoe.value = shoe
        }
    }

    fun dismissNfcConfirm() { _pendingNfcConfirmShoe.value = null }
    fun startNfcPairing(shoe: ShoeRecord) { _pendingPairingShoe.value = shoe }
    fun cancelNfcPairing() { _pendingPairingShoe.value = null }
    fun clearState() { _uiState.value = UiState.Idle }
    fun clearSnackbar() { _snackbarMessage.value = null }
    fun dismissUpdate() { _updateState.value = UpdateState.Idle }
    fun triggerSignIn() { _uiState.value = UiState.AuthRequired(authManager.getSignInIntent()) }
    fun setDefaultStepGoal(goal: Long) = settingsManager.setDefaultStepGoal(goal)
    fun setEnableStepTracking(enabled: Boolean) = settingsManager.setEnableStepTracking(enabled)

    fun loadShoes() {
        viewModelScope.launch {
            _shoes.value = localDataManager.getShoesLedger()
            updateTrackingNotification()
            val dManager = driveManager ?: return@launch
            try {
                if (localDataManager.hasUnsyncedChanges()) {
                    if (settingsManager.autoSync.value) {
                        dManager.updateShoesLedger(_shoes.value)
                        localDataManager.setUnsyncedChanges(false)
                    }
                } else {
                    val driveShoes = dManager.getShoesLedger()
                    if (localDataManager.hasUnsyncedChanges()) {
                        if (settingsManager.autoSync.value) {
                            dManager.updateShoesLedger(_shoes.value)
                            localDataManager.setUnsyncedChanges(false)
                        }
                    } else if (driveShoes.isNotEmpty() || _shoes.value.isEmpty()) {
                        localDataManager.saveShoesLedger(driveShoes)
                        _shoes.value = driveShoes
                        refreshWidgetAndNotification()
                    }
                }
            } catch (e: UserRecoverableAuthIOException) {
                _uiState.value = UiState.AuthRequired(e.intent)
            } catch (_: Exception) {
                // Offline: keep local ledger
            }
        }
    }

    fun saveNewShoe(newId: String, name: String, category: String = ShoeRecord.DEFAULT_CATEGORY) = persistLedgerMutation("Added $name") { ledger ->
        ledger.add(ShoeRecord(shoeId = newId, name = name, totalSteps = 0L, totalDistance = 0.0, lastSyncTimestamp = System.currentTimeMillis(), isActive = false, stepGoal = settingsManager.defaultStepGoal.value, category = category.trim().ifBlank { ShoeRecord.DEFAULT_CATEGORY }))
        true
    }

    fun updateShoe(shoeId: String, newName: String, newSteps: Long, newDistanceKm: Double, newStepGoal: Long, newCategory: String? = null) = persistLedgerMutation("Updated $newName") { ledger ->
        val idx = ledger.indexOfFirst { it.shoeId == shoeId }
        if (idx == -1) return@persistLedgerMutation false
        val current = ledger[idx]
        val cat = newCategory?.trim()?.ifBlank { ShoeRecord.DEFAULT_CATEGORY } ?: current.effectiveCategory()
        ledger[idx] = current.copy(name = newName, totalSteps = newSteps, totalDistance = newDistanceKm, stepGoal = newStepGoal, category = cat)
        true
    }

    fun deleteShoe(shoeId: String) = persistLedgerMutation("Shoe removed") { ledger ->
        if (trackingCoordinator.stepSensorManager.getBaselineShoeId() == shoeId) trackingCoordinator.stepSensorManager.clearBaseline()
        ledger.removeAll { it.shoeId == shoeId }
    }

    private fun persistLedgerMutation(successMsg: String, transform: (MutableList<ShoeRecord>) -> Boolean) {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            try {
                val ledger = _shoes.value.toMutableList()
                if (!transform(ledger)) {
                    _uiState.value = UiState.Error("Shoe not found")
                    return@launch
                }
                localDataManager.saveShoesLedger(ledger)
                localDataManager.setUnsyncedChanges(true)
                _shoes.value = ledger
                refreshWidgetAndNotification()
                _uiState.value = UiState.Success(successMsg)
                syncToDriveIfEnabled(ledger)
            } catch (e: Exception) {
                _uiState.value = UiState.Error("Operation failed: ${e.message}")
            }
        }
    }

    fun moveShoeLocal(fromIndex: Int, toIndex: Int) {
        val ledger = _shoes.value.toMutableList()
        if (fromIndex !in ledger.indices || toIndex !in ledger.indices) return
        val item = ledger.removeAt(fromIndex)
        ledger.add(toIndex, item)
        _shoes.value = ledger
    }

    fun syncLedger() {
        viewModelScope.launch {
            val ledger = _shoes.value
            localDataManager.saveShoesLedger(ledger)
            localDataManager.setUnsyncedChanges(true)
            updateWidget()
            syncToDriveIfEnabled(ledger)
        }
    }

    fun manualSyncNow() {
        viewModelScope.launch {
            val ledger = _shoes.value
            localDataManager.saveShoesLedger(ledger)
            val dManager = driveManager
            if (dManager == null) {
                _snackbarMessage.value = "Saved locally. Sign in to sync with Google Drive."
                return@launch
            }
            try {
                dManager.updateShoesLedger(ledger)
                localDataManager.setUnsyncedChanges(false)
                _snackbarMessage.value = "Synced with Google Drive"
            } catch (e: UserRecoverableAuthIOException) {
                _uiState.value = UiState.AuthRequired(e.intent)
            } catch (_: Exception) {
                _snackbarMessage.value = "Sync failed (offline?)"
            }
        }
    }

    private suspend fun syncToDriveIfEnabled(ledger: List<ShoeRecord>) {
        if (!settingsManager.autoSync.value) return
        val dManager = driveManager ?: return
        try {
            dManager.updateShoesLedger(ledger)
            localDataManager.setUnsyncedChanges(false)
        } catch (e: UserRecoverableAuthIOException) {
            _uiState.value = UiState.AuthRequired(e.intent)
        } catch (_: Exception) {
            // Stay dirty; will push when online
        }
    }

    fun signOutAccount() {
        authManager.signOut {
            _signedInEmail.value = null
            driveManager = null
            _snackbarMessage.value = "Signed out"
        }
    }

    private fun refreshWidgetAndNotification() {
        updateWidget()
        updateTrackingNotification()
    }

    fun setShowActiveShoeNotification(enabled: Boolean) {
        settingsManager.setShowActiveShoeNotification(enabled)
        updateTrackingNotification()
    }

    fun confirmNfcToggle() {
        val target = _pendingNfcConfirmShoe.value ?: return
        _pendingNfcConfirmShoe.value = null
        toggleShoeState(target.shoeId)
    }

    fun setTrackingSource(source: String) {
        settingsManager.setTrackingSource(source)
        refreshDiagnostics()
        startLiveUpdates()
    }

    fun checkForUpdates(silent: Boolean = false) {
        val repo = settingsManager.getEffectiveGithubRepo()
        if (repo.isBlank()) { if (!silent) _updateState.value = UpdateState.Error("Set a GitHub repo (owner/repo) in Settings first"); return }
        viewModelScope.launch {
            if (!silent) _updateState.value = UpdateState.Checking
            val result = updateManager.checkForUpdate(repo, BuildConfig.VERSION_NAME)
            _updateState.value = if (silent && (result is UpdateState.UpToDate || result is UpdateState.Error)) UpdateState.Idle else result
        }
    }

    fun downloadAndInstallUpdate(release: GitHubReleaseInfo) {
        viewModelScope.launch {
            _updateState.value = UpdateState.Downloading(release, 0)
            updateManager.downloadApk(release) { _updateState.value = UpdateState.Downloading(release, it) }
                .onSuccess { _updateState.value = UpdateState.ReadyToInstall(release, it) }
                .onFailure { _updateState.value = UpdateState.Error(it.message ?: "APK download failed") }
        }
    }

    fun importActivitiesToShoe(shoeId: String, activities: List<ParsedActivity>, onDone: () -> Unit = {}) {
        if (activities.isEmpty()) return
        viewModelScope.launch {
            val ledger = _shoes.value.toMutableList()
            val idx = ledger.indexOfFirst { it.shoeId == shoeId }
            if (idx == -1) { _snackbarMessage.value = "Target shoe not found"; return@launch }
            val shoe = ledger[idx]
            val addSteps = activities.sumOf { it.steps.coerceAtLeast(0L) }
            val addDistKm = activities.sumOf { it.distanceKm.coerceAtLeast(0.0) }
            ledger[idx] = shoe.copy(totalSteps = shoe.totalSteps + addSteps, totalDistance = shoe.totalDistance + addDistKm)
            val now = System.currentTimeMillis()
            val records = activities.map { act ->
                ImportedActivityRecord(
                    importId = java.util.UUID.randomUUID().toString(),
                    sourceKey = act.sourceKey, sourceType = act.sourceType, title = act.title,
                    shoeId = shoe.shoeId, shoeName = shoe.name,
                    stepsAdded = act.steps.coerceAtLeast(0L), distanceKmAdded = act.distanceKm.coerceAtLeast(0.0),
                    activityTimestampMs = act.timestampMs, importedAtMs = now
                )
            }
            importHistoryManager.recordImports(records)
            sessionHistoryManager.addSessions(records.map { r ->
                TrackingSession(r.importId, r.shoeId, r.shoeName, shoe.effectiveCategory(), r.activityTimestampMs, r.activityTimestampMs, r.stepsAdded, r.distanceKmAdded, "Import • ${r.sourceType}", r.title)
            })
            localDataManager.saveShoesLedger(ledger)
            localDataManager.setUnsyncedChanges(true)
            _shoes.value = ledger
            refreshWidgetAndNotification()
            _snackbarMessage.value = "Imported ${if (activities.size == 1) activities[0].title else "${activities.size} activities"} to ${shoe.name}"
            onDone(); syncToDriveIfEnabled(ledger)
        }
    }

    fun undoImportedActivity(record: ImportedActivityRecord, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            importHistoryManager.removeImport(record.importId) ?: return@launch
            sessionHistoryManager.deleteSession(record.importId)
            adjustShoeTotals(record.shoeId, -record.stepsAdded, -record.distanceKmAdded)
            _snackbarMessage.value = "Undid import: ${record.title}"; onDone()
        }
    }

    fun deleteSessionRecord(session: TrackingSession, subtractFromShoe: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            sessionHistoryManager.deleteSession(session.sessionId) ?: return@launch
            if (subtractFromShoe) adjustShoeTotals(session.shoeId, -session.steps, -session.distanceKm)
            _snackbarMessage.value = if (subtractFromShoe) "Session deleted & totals updated" else "Session deleted"
            onDone()
        }
    }

    private suspend fun adjustShoeTotals(shoeId: String, stepDelta: Long, distKmDelta: Double) {
        val ledger = _shoes.value.toMutableList()
        val idx = ledger.indexOfFirst { it.shoeId == shoeId }
        if (idx == -1) return
        val shoe = ledger[idx]
        ledger[idx] = shoe.copy(totalSteps = (shoe.totalSteps + stepDelta).coerceAtLeast(0L), totalDistance = (shoe.totalDistance + distKmDelta).coerceAtLeast(0.0))
        localDataManager.saveShoesLedger(ledger); localDataManager.setUnsyncedChanges(true)
        _shoes.value = ledger; refreshWidgetAndNotification(); syncToDriveIfEnabled(ledger)
    }

    fun wipeAllData() {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            try {
                trackingCoordinator.stepSensorManager.clearBaseline()
                localDataManager.clearAllLocalData(); importHistoryManager.clearAll(); sessionHistoryManager.clearAll()
                try { driveManager?.clearShoesLedger() } catch (_: Exception) {}
                _shoes.value = emptyList(); _activeShoeLiveStats.value = LiveTrackingStats()
                stopLiveUpdates(); updateWidget(); trackingNotificationManager.cancelNotification()
                _snackbarMessage.value = "All data wiped"; _uiState.value = UiState.Idle
            } catch (e: Exception) { _uiState.value = UiState.Error("Wipe failed: ${e.message}") }
        }
    }

    fun exportDataToCsv(context: Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val csv = CsvExporter.buildShoesCsv(_shoes.value, settingsManager)
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                _snackbarMessage.value = "Exported shoes_export.csv"
            } catch (e: Exception) { _snackbarMessage.value = "Export failed: ${e.message}" }
        }
    }

    private fun updateWidget() {
        viewModelScope.launch(Dispatchers.IO) { try { ShoeWidget().updateAll(getApplication()) } catch (_: Exception) {} }
    }

    private fun updateTrackingNotification() {
        val activeShoe = _shoes.value.firstOrNull { it.isActive }
        trackingNotificationManager.updateNotification(activeShoe, settingsManager.showActiveShoeNotification.value, _activeShoeLiveStats.value.steps.takeIf { it > 0L })
    }
}
