package com.example.shoetracker.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.shoetracker.data.health.HealthConnectManager
import com.example.shoetracker.data.health.HealthWorkoutSession
import com.example.shoetracker.data.importer.ImportHistoryManager
import com.example.shoetracker.data.importer.ImportedActivityRecord
import com.example.shoetracker.data.importer.ParsedActivity
import com.example.shoetracker.data.importer.RouteFileParser
import com.example.shoetracker.data.local.SettingsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ImportViewModel(application: Application) : AndroidViewModel(application) {

    private val healthConnectManager = HealthConnectManager(application)
    private val importHistoryManager = ImportHistoryManager(application)
    private val settingsManager = SettingsManager(application)

    private val _workouts = MutableStateFlow<List<HealthWorkoutSession>>(emptyList())
    val workouts: StateFlow<List<HealthWorkoutSession>> = _workouts.asStateFlow()

    private val _isLoadingWorkouts = MutableStateFlow(false)
    val isLoadingWorkouts: StateFlow<Boolean> = _isLoadingWorkouts.asStateFlow()

    private val _workoutsError = MutableStateFlow<String?>(null)
    val workoutsError: StateFlow<String?> = _workoutsError.asStateFlow()

    private val _hasExercisePermission = MutableStateFlow(false)
    val hasExercisePermission: StateFlow<Boolean> = _hasExercisePermission.asStateFlow()

    private val _daysBack = MutableStateFlow(30)
    val daysBack: StateFlow<Int> = _daysBack.asStateFlow()

    private val _includeAllTypes = MutableStateFlow(false)
    val includeAllTypes: StateFlow<Boolean> = _includeAllTypes.asStateFlow()

    private val _pendingPreview = MutableStateFlow<ParsedActivity?>(null)
    val pendingPreview: StateFlow<ParsedActivity?> = _pendingPreview.asStateFlow()

    private val _calibrationFlatRoute = MutableStateFlow<ParsedActivity?>(null)
    val calibrationFlatRoute: StateFlow<ParsedActivity?> = _calibrationFlatRoute.asStateFlow()

    private val _duplicateRecord = MutableStateFlow<ImportedActivityRecord?>(null)
    val duplicateRecord: StateFlow<ImportedActivityRecord?> = _duplicateRecord.asStateFlow()

    private val _batchMode = MutableStateFlow(false)
    val batchMode: StateFlow<Boolean> = _batchMode.asStateFlow()

    private val _selectedSessionIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedSessionIds: StateFlow<Set<String>> = _selectedSessionIds.asStateFlow()

    private val _importHistory = MutableStateFlow<List<ImportedActivityRecord>>(emptyList())
    val importHistory: StateFlow<List<ImportedActivityRecord>> = _importHistory.asStateFlow()

    private val _importedSourceKeys = MutableStateFlow<Set<String>>(emptySet())
    val importedSourceKeys: StateFlow<Set<String>> = _importedSourceKeys.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    companion object {
        private const val MAX_FILE_BYTES = 25 * 1024 * 1024 // 25 MB safety limit
    }

    fun refreshAll() {
        refreshHistory()
        refreshWorkouts()
    }

    fun refreshHistory() {
        val history = importHistoryManager.getHistory()
        _importHistory.value = history
        _importedSourceKeys.value = history.map { it.sourceKey }.toSet()
    }

    fun setDaysBack(days: Int) {
        if (_daysBack.value == days) return
        _daysBack.value = days
        refreshWorkouts()
    }

    fun setIncludeAllTypes(includeAll: Boolean) {
        if (_includeAllTypes.value == includeAll) return
        _includeAllTypes.value = includeAll
        refreshWorkouts()
    }

    fun refreshWorkouts() {
        viewModelScope.launch {
            _isLoadingWorkouts.value = true
            _workoutsError.value = null
            val hasPerm = healthConnectManager.hasExercisePermission()
            _hasExercisePermission.value = hasPerm
            if (!hasPerm) {
                _workouts.value = emptyList()
                _isLoadingWorkouts.value = false
                return@launch
            }
            val result = healthConnectManager.readRecentWorkouts(
                daysBack = _daysBack.value,
                includeAllTypes = _includeAllTypes.value,
                strideLengthMeters = settingsManager.strideLengthMeters.value,
                runStrideLengthMeters = settingsManager.runStrideLengthMeters.value
            )
            result.onSuccess { list ->
                _workouts.value = list
                _selectedSessionIds.value = _selectedSessionIds.value.intersect(list.map { it.sessionId }.toSet())
            }.onFailure { err ->
                _workoutsError.value = err.message ?: "Failed to load workouts"
            }
            _isLoadingWorkouts.value = false
        }
    }

    fun parseRouteUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val walkStride = settingsManager.strideLengthMeters.value
            val runStride = settingsManager.runStrideLengthMeters.value
            val result = withContext(Dispatchers.IO) {
                try {
                    val fileName = resolveDisplayName(context, uri) ?: "route.gpx"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                        val data = stream.readBytes()
                        if (data.size > MAX_FILE_BYTES) {
                            throw IllegalArgumentException("File exceeds 25 MB limit.")
                        }
                        data
                    } ?: return@withContext Result.failure<ParsedActivity>(
                        IllegalArgumentException("Unable to open selected file.")
                    )
                    RouteFileParser.parse(bytes, fileName, walkStride).map { parsed ->
                        if (parsed.stepsEstimated && parsed.activityLabel.contains("run", ignoreCase = true)) {
                            parsed.copy(steps = RouteFileParser.estimateSteps(parsed.distanceKm, runStride))
                        } else {
                            parsed
                        }
                    }
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            result.onSuccess { activity ->
                _duplicateRecord.value = importHistoryManager.findBySourceKey(activity.sourceKey)
                _pendingPreview.value = activity
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not parse route file"
            }
        }
    }

    fun openWorkoutPreview(session: HealthWorkoutSession) {
        val activity = sessionToParsedActivity(session)
        _duplicateRecord.value = importHistoryManager.findBySourceKey(activity.sourceKey)
        _pendingPreview.value = activity
    }

    fun parseFlatRouteForCalibration(context: Context, uri: Uri) {
        viewModelScope.launch {
            val walkStride = settingsManager.strideLengthMeters.value
            val result = withContext(Dispatchers.IO) {
                try {
                    val fileName = resolveDisplayName(context, uri) ?: "flat_route.kml"
                    val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                        val data = stream.readBytes()
                        if (data.size > MAX_FILE_BYTES) throw IllegalArgumentException("File exceeds 25 MB limit.")
                        data
                    } ?: return@withContext Result.failure<ParsedActivity>(IllegalArgumentException("Unable to open file."))
                    RouteFileParser.parse(bytes, fileName, walkStride)
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
            result.onSuccess { _calibrationFlatRoute.value = it }
                .onFailure { _statusMessage.value = it.message ?: "Could not parse route file" }
        }
    }

    fun clearCalibrationFlatRoute() { _calibrationFlatRoute.value = null }

    fun dismissPreview() {
        _pendingPreview.value = null
        _duplicateRecord.value = null
    }

    fun toggleBatchMode() {
        val next = !_batchMode.value
        _batchMode.value = next
        if (!next) _selectedSessionIds.value = emptySet()
    }

    fun clearBatchSelection() {
        _batchMode.value = false
        _selectedSessionIds.value = emptySet()
    }

    fun toggleWorkoutSelection(sessionId: String) {
        val current = _selectedSessionIds.value.toMutableSet()
        if (!current.add(sessionId)) current.remove(sessionId)
        _selectedSessionIds.value = current
    }

    fun getSelectedWorkoutsAsActivities(): List<ParsedActivity> {
        val selected = _selectedSessionIds.value
        return _workouts.value
            .filter { it.sessionId in selected }
            .map(::sessionToParsedActivity)
    }

    fun sessionToParsedActivity(session: HealthWorkoutSession): ParsedActivity {
        return ParsedActivity(
            sourceKey = "hc:${session.sessionId}",
            sourceType = RouteFileParser.SOURCE_HEALTH_CONNECT,
            title = session.title,
            timestampMs = session.startTimeMs,
            distanceKm = session.distanceKm,
            steps = session.steps,
            stepsEstimated = session.stepsEstimated,
            pointCount = 0,
            activityLabel = session.exerciseLabel
        )
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: uri.lastPathSegment
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }
}
