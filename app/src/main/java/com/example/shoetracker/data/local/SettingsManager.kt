package com.example.shoetracker.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.shoetracker.BuildConfig
import com.example.shoetracker.data.model.ShoeSorter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("shoe_tracker_settings", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_DISTANCE_UNIT = "distance_unit"
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_AUTO_SYNC = "auto_sync"
        private const val KEY_SHOW_ACTIVE_SHOE_NOTIFICATION = "show_active_shoe_notification"
        private const val KEY_DEFAULT_STEP_GOAL = "default_step_goal"
        private const val KEY_ENABLE_STEP_TRACKING = "enable_step_tracking"
        private const val KEY_TRACKING_SOURCE = "tracking_source"
        private const val KEY_STRIDE_LENGTH_METERS = "stride_length_meters"
        private const val KEY_RUN_STRIDE_LENGTH_METERS = "run_stride_length_meters"
        private const val KEY_STRIDE_SOURCE_LABEL = "stride_source_label"
        private const val KEY_STRIDE_IS_MANUAL = "stride_is_manual"
        private const val KEY_USE_DYNAMIC_COLOR = "use_dynamic_color"
        private const val KEY_INSTANT_NFC_TOGGLE = "instant_nfc_toggle"
        private const val KEY_GITHUB_REPO = "github_repo"
        private const val KEY_SHOE_SORT_ORDER = "shoe_sort_order"
        private const val KEY_SHOE_CATEGORIES = "shoe_categories"

        val DEFAULT_SHOE_CATEGORIES = listOf("Running", "Walking", "Trail", "Gym", "Casual", "Hiking")

        const val UNIT_KM = "km"
        const val UNIT_MI = "mi"

        const val DARK_MODE_SYSTEM = "system"
        const val DARK_MODE_LIGHT = "light"
        const val DARK_MODE_DARK = "dark"

        const val SOURCE_AUTO = "auto"
        const val SOURCE_HEALTH_CONNECT = "health_connect"
        const val SOURCE_PHONE_SENSOR = "phone_sensor"

        const val DEFAULT_STRIDE_LENGTH_METERS = 0.76f
        const val MIN_STRIDE_LENGTH_METERS = 0.3f
        const val MAX_STRIDE_LENGTH_METERS = 2.0f
        const val DEFAULT_RUN_STRIDE_LENGTH_METERS = 1.05f
        const val MIN_RUN_STRIDE_METERS = 0.5f
        const val MAX_RUN_STRIDE_METERS = 2.0f
        const val STRIDE_SOURCE_DEFAULT = "Default"
        const val STRIDE_SOURCE_MANUAL = "Manual"

        private const val KM_TO_MI = 0.621371
    }

    // --- Reactive flows for UI observation ---

    private val _distanceUnit = MutableStateFlow(prefs.getString(KEY_DISTANCE_UNIT, UNIT_KM) ?: UNIT_KM)
    val distanceUnit: StateFlow<String> = _distanceUnit.asStateFlow()

    private val _darkMode = MutableStateFlow(prefs.getString(KEY_DARK_MODE, DARK_MODE_SYSTEM) ?: DARK_MODE_SYSTEM)
    val darkMode: StateFlow<String> = _darkMode.asStateFlow()

    private val _autoSync = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SYNC, true))
    val autoSync: StateFlow<Boolean> = _autoSync.asStateFlow()

    private val _showActiveShoeNotification =
        MutableStateFlow(prefs.getBoolean(KEY_SHOW_ACTIVE_SHOE_NOTIFICATION, true))
    val showActiveShoeNotification: StateFlow<Boolean> = _showActiveShoeNotification.asStateFlow()

    private val _defaultStepGoal = MutableStateFlow(prefs.getLong(KEY_DEFAULT_STEP_GOAL, 10000L))
    val defaultStepGoal: StateFlow<Long> = _defaultStepGoal.asStateFlow()

    private val _enableStepTracking = MutableStateFlow(prefs.getBoolean(KEY_ENABLE_STEP_TRACKING, true))
    val enableStepTracking: StateFlow<Boolean> = _enableStepTracking.asStateFlow()

    private val _trackingSource =
        MutableStateFlow(prefs.getString(KEY_TRACKING_SOURCE, SOURCE_AUTO) ?: SOURCE_AUTO)
    val trackingSource: StateFlow<String> = _trackingSource.asStateFlow()

    private val _strideLengthMeters = MutableStateFlow(
        prefs.getFloat(KEY_STRIDE_LENGTH_METERS, DEFAULT_STRIDE_LENGTH_METERS)
            .coerceIn(MIN_STRIDE_LENGTH_METERS, MAX_STRIDE_LENGTH_METERS)
    )
    val strideLengthMeters: StateFlow<Float> = _strideLengthMeters.asStateFlow()

    private val _runStrideLengthMeters = MutableStateFlow(
        prefs.getFloat(KEY_RUN_STRIDE_LENGTH_METERS, DEFAULT_RUN_STRIDE_LENGTH_METERS)
            .coerceIn(MIN_RUN_STRIDE_METERS, MAX_RUN_STRIDE_METERS)
    )
    val runStrideLengthMeters: StateFlow<Float> = _runStrideLengthMeters.asStateFlow()

    private val _strideSourceLabel = MutableStateFlow(
        prefs.getString(KEY_STRIDE_SOURCE_LABEL, STRIDE_SOURCE_DEFAULT) ?: STRIDE_SOURCE_DEFAULT
    )
    val strideSourceLabel: StateFlow<String> = _strideSourceLabel.asStateFlow()

    private val _isStrideManual = MutableStateFlow(prefs.getBoolean(KEY_STRIDE_IS_MANUAL, false))
    val isStrideManual: StateFlow<Boolean> = _isStrideManual.asStateFlow()

    private val _useDynamicColor = MutableStateFlow(prefs.getBoolean(KEY_USE_DYNAMIC_COLOR, false))
    val useDynamicColor: StateFlow<Boolean> = _useDynamicColor.asStateFlow()

    private val _instantNfcToggle = MutableStateFlow(prefs.getBoolean(KEY_INSTANT_NFC_TOGGLE, false))
    val instantNfcToggle: StateFlow<Boolean> = _instantNfcToggle.asStateFlow()

    private val _githubRepo = MutableStateFlow(
        prefs.getString(KEY_GITHUB_REPO, null) ?: BuildConfig.GITHUB_REPO
    )
    val githubRepo: StateFlow<String> = _githubRepo.asStateFlow()

    private val _shoeSortOrder = MutableStateFlow(
        prefs.getString(KEY_SHOE_SORT_ORDER, ShoeSorter.SORT_MANUAL) ?: ShoeSorter.SORT_MANUAL
    )
    val shoeSortOrder: StateFlow<String> = _shoeSortOrder.asStateFlow()

    private val gson = Gson()
    private val _shoeCategories = MutableStateFlow(loadCategories())
    val shoeCategories: StateFlow<List<String>> = _shoeCategories.asStateFlow()

    private fun loadCategories(): List<String> {
        val raw = prefs.getString(KEY_SHOE_CATEGORIES, null) ?: return DEFAULT_SHOE_CATEGORIES
        return try {
            val type = object : TypeToken<List<String>>() {}.type
            val parsed = gson.fromJson<List<String>>(raw, type).orEmpty()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
            parsed.ifEmpty { DEFAULT_SHOE_CATEGORIES }
        } catch (_: Exception) {
            DEFAULT_SHOE_CATEGORIES
        }
    }

    // --- Setters ---

    fun setDistanceUnit(unit: String) {
        prefs.edit().putString(KEY_DISTANCE_UNIT, unit).apply()
        _distanceUnit.value = unit
    }

    fun setDarkMode(mode: String) {
        prefs.edit().putString(KEY_DARK_MODE, mode).apply()
        _darkMode.value = mode
    }

    fun setAutoSync(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
        _autoSync.value = enabled
    }

    fun setEnableStepTracking(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLE_STEP_TRACKING, enabled).apply()
        _enableStepTracking.value = enabled
    }

    fun setShowActiveShoeNotification(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_ACTIVE_SHOE_NOTIFICATION, enabled).apply()
        _showActiveShoeNotification.value = enabled
    }

    fun setDefaultStepGoal(goal: Long) {
        prefs.edit().putLong(KEY_DEFAULT_STEP_GOAL, goal).apply()
        _defaultStepGoal.value = goal
    }

    fun setTrackingSource(source: String) {
        val valid = when (source) {
            SOURCE_HEALTH_CONNECT, SOURCE_PHONE_SENSOR -> source
            else -> SOURCE_AUTO
        }
        prefs.edit().putString(KEY_TRACKING_SOURCE, valid).apply()
        _trackingSource.value = valid
    }

    fun setStrideLengthMeters(meters: Float) {
        setManualStride(meters)
    }

    fun setManualStride(
        walkMeters: Float,
        runMeters: Float? = null,
        sourceLabel: String = STRIDE_SOURCE_MANUAL
    ) {
        val clampedWalk = walkMeters.coerceIn(MIN_STRIDE_LENGTH_METERS, MAX_STRIDE_LENGTH_METERS)
        val clampedRun = (runMeters ?: _runStrideLengthMeters.value).coerceIn(MIN_RUN_STRIDE_METERS, MAX_RUN_STRIDE_METERS)
        prefs.edit()
            .putFloat(KEY_STRIDE_LENGTH_METERS, clampedWalk)
            .putFloat(KEY_RUN_STRIDE_LENGTH_METERS, clampedRun)
            .putString(KEY_STRIDE_SOURCE_LABEL, sourceLabel)
            .putBoolean(KEY_STRIDE_IS_MANUAL, true)
            .apply()
        _strideLengthMeters.value = clampedWalk
        _runStrideLengthMeters.value = clampedRun
        _strideSourceLabel.value = sourceLabel
        _isStrideManual.value = true
    }

    fun setCalibratedStride(
        walkMeters: Float,
        runMeters: Float?,
        sourceLabel: String
    ) {
        val clampedWalk = walkMeters.coerceIn(MIN_STRIDE_LENGTH_METERS, MAX_STRIDE_LENGTH_METERS)
        val clampedRun = (runMeters ?: _runStrideLengthMeters.value).coerceIn(MIN_RUN_STRIDE_METERS, MAX_RUN_STRIDE_METERS)
        prefs.edit()
            .putFloat(KEY_STRIDE_LENGTH_METERS, clampedWalk)
            .putFloat(KEY_RUN_STRIDE_LENGTH_METERS, clampedRun)
            .putString(KEY_STRIDE_SOURCE_LABEL, sourceLabel)
            .putBoolean(KEY_STRIDE_IS_MANUAL, false)
            .apply()
        _strideLengthMeters.value = clampedWalk
        _runStrideLengthMeters.value = clampedRun
        _strideSourceLabel.value = sourceLabel
        _isStrideManual.value = false
    }

    fun setUseDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_USE_DYNAMIC_COLOR, enabled).apply()
        _useDynamicColor.value = enabled
    }

    fun setInstantNfcToggle(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_INSTANT_NFC_TOGGLE, enabled).apply()
        _instantNfcToggle.value = enabled
    }

    fun setGithubRepo(repo: String) {
        val cleaned = repo.trim()
        prefs.edit().putString(KEY_GITHUB_REPO, cleaned).apply()
        _githubRepo.value = cleaned
    }

    fun setShoeSortOrder(order: String) {
        val valid = when (order) {
            ShoeSorter.SORT_NAME_ASC,
            ShoeSorter.SORT_STEPS_DESC,
            ShoeSorter.SORT_DISTANCE_DESC,
            ShoeSorter.SORT_WEAR_DESC,
            ShoeSorter.SORT_RECENT -> order
            else -> ShoeSorter.SORT_MANUAL
        }
        prefs.edit().putString(KEY_SHOE_SORT_ORDER, valid).apply()
        _shoeSortOrder.value = valid
    }

    fun addShoeCategory(name: String): Boolean {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return false
        val current = _shoeCategories.value
        if (current.any { it.equals(cleaned, ignoreCase = true) }) return false
        val updated = current + cleaned
        prefs.edit().putString(KEY_SHOE_CATEGORIES, gson.toJson(updated)).apply()
        _shoeCategories.value = updated
        return true
    }

    fun removeShoeCategory(name: String): Boolean {
        val current = _shoeCategories.value
        if (current.size <= 1) return false
        val updated = current.filterNot { it.equals(name.trim(), ignoreCase = true) }
        if (updated.size == current.size) return false
        prefs.edit().putString(KEY_SHOE_CATEGORIES, gson.toJson(updated)).apply()
        _shoeCategories.value = updated
        return true
    }

    // --- Utility ---

    /** Return trimmed GitHub repo slug ("owner/repo"), stripping URL prefix if pasted. */
    fun getEffectiveGithubRepo(): String {
        val raw = _githubRepo.value.ifBlank { BuildConfig.GITHUB_REPO }.trim()
        return raw
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .trimEnd('/')
            .removeSuffix(".git")
    }

    /** Convert a distance stored in km to the user's chosen display unit. */
    fun convertDistance(distanceKm: Double): Double {
        return if (_distanceUnit.value == UNIT_MI) distanceKm * KM_TO_MI else distanceKm
    }

    /** Convert a distance from the user's chosen display unit back to km for storage. */
    fun convertToKm(displayDistance: Double): Double {
        return if (_distanceUnit.value == UNIT_MI) displayDistance / KM_TO_MI else displayDistance
    }

    /** Return the label for the current distance unit. */
    fun distanceUnitLabel(): String = _distanceUnit.value
}
