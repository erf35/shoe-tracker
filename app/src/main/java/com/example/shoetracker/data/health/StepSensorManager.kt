package com.example.shoetracker.data.health

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Reads cumulative steps from Android's hardware TYPE_STEP_COUNTER sensor
 * and persists a per-shoe baseline so tracking works without Health Connect apps.
 */
class StepSensorManager(private val context: Context) {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val stepCounterSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val TAG = "StepSensorManager"
        private const val PREFS_NAME = "shoe_tracker_step_sensor"
        private const val KEY_BASELINE_SHOE_ID = "baseline_shoe_id"
        private const val KEY_BASELINE_STEPS = "baseline_steps"
        private const val UNSET_BASELINE = -1L

        /**
         * Computes delta steps from a stored sensor baseline.
         * Handles device reboot resets where current cumulative steps drop below baseline.
         */
        fun computeDeltaSteps(baselineSteps: Long, currentSteps: Long): Long {
            if (currentSteps < 0L) return 0L
            if (baselineSteps < 0L) return 0L
            return if (currentSteps >= baselineSteps) {
                currentSteps - baselineSteps
            } else {
                // Device rebooted and hardware counter restarted from 0
                currentSteps
            }
        }
    }

    fun isHardwareSensorAvailable(): Boolean = stepCounterSensor != null

    fun hasActivityRecognitionPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACTIVITY_RECOGNITION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun canReadSensor(): Boolean = isHardwareSensorAvailable() && hasActivityRecognitionPermission()

    /**
     * Performs a one-shot read of the hardware step counter.
     * Returns null if unavailable, unpermitted, or timed out (e.g. no step event on idle emulator).
     */
    suspend fun readCurrentCumulativeSteps(timeoutMs: Long = 1500L): Long? {
        val manager = sensorManager ?: return null
        val sensor = stepCounterSensor ?: return null
        if (!hasActivityRecognitionPermission()) return null

        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { continuation ->
                var delivered = false
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent?) {
                        if (delivered) return
                        val rawValue = event?.values?.firstOrNull() ?: return
                        delivered = true
                        manager.unregisterListener(this)
                        if (continuation.isActive) {
                            continuation.resume(rawValue.toLong().coerceAtLeast(0L))
                        }
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }

                val registered = try {
                    manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to register step counter listener", e)
                    false
                }

                if (!registered) {
                    if (continuation.isActive) continuation.resume(null)
                    return@suspendCancellableCoroutine
                }

                continuation.invokeOnCancellation {
                    manager.unregisterListener(listener)
                }
            }
        }
    }

    fun saveBaseline(shoeId: String, cumulativeSteps: Long) {
        prefs.edit()
            .putString(KEY_BASELINE_SHOE_ID, shoeId)
            .putLong(KEY_BASELINE_STEPS, cumulativeSteps.coerceAtLeast(0L))
            .apply()
    }

    fun getBaselineShoeId(): String? = prefs.getString(KEY_BASELINE_SHOE_ID, null)

    fun getBaselineSteps(): Long = prefs.getLong(KEY_BASELINE_STEPS, UNSET_BASELINE)

    fun clearBaseline() {
        prefs.edit()
            .remove(KEY_BASELINE_SHOE_ID)
            .remove(KEY_BASELINE_STEPS)
            .apply()
    }
}
