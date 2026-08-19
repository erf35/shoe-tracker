package com.example.shoetracker.data.local

import android.content.Context
import android.content.SharedPreferences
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

        const val UNIT_KM = "km"
        const val UNIT_MI = "mi"

        const val DARK_MODE_SYSTEM = "system"
        const val DARK_MODE_LIGHT = "light"
        const val DARK_MODE_DARK = "dark"

        private const val KM_TO_MI = 0.621371
    }

    // --- Reactive flows for UI observation ---

    private val _distanceUnit = MutableStateFlow(prefs.getString(KEY_DISTANCE_UNIT, UNIT_KM) ?: UNIT_KM)
    val distanceUnit: StateFlow<String> = _distanceUnit.asStateFlow()

    private val _darkMode = MutableStateFlow(prefs.getString(KEY_DARK_MODE, DARK_MODE_SYSTEM) ?: DARK_MODE_SYSTEM)
    val darkMode: StateFlow<String> = _darkMode.asStateFlow()

    private val _autoSync = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SYNC, true))
    val autoSync: StateFlow<Boolean> = _autoSync.asStateFlow()

    private val _showActiveShoeNotification = MutableStateFlow(prefs.getBoolean(KEY_SHOW_ACTIVE_SHOE_NOTIFICATION, true))
    val showActiveShoeNotification: StateFlow<Boolean> = _showActiveShoeNotification.asStateFlow()

    private val _defaultStepGoal = MutableStateFlow(prefs.getLong(KEY_DEFAULT_STEP_GOAL, 10000L))
    val defaultStepGoal: StateFlow<Long> = _defaultStepGoal.asStateFlow()

    private val _enableStepTracking = MutableStateFlow(prefs.getBoolean(KEY_ENABLE_STEP_TRACKING, true))
    val enableStepTracking: StateFlow<Boolean> = _enableStepTracking.asStateFlow()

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

    // --- Utility ---

    /** Convert a distance stored in km to the user's chosen display unit. */
    fun convertDistance(distanceKm: Double): Double {
        return if (_distanceUnit.value == UNIT_MI) distanceKm * KM_TO_MI else distanceKm
    }

    /** Return the label for the current distance unit. */
    fun distanceUnitLabel(): String = _distanceUnit.value
}
