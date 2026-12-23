package com.example.shoetracker.data.health

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll
import com.example.shoetracker.data.local.LocalDataManager
import com.example.shoetracker.data.local.SettingsManager
import com.example.shoetracker.data.model.ShoeRecord
import com.example.shoetracker.data.notification.TrackingNotificationManager
import com.example.shoetracker.data.sessions.SessionHistoryManager
import com.example.shoetracker.data.sessions.TrackingSession
import com.example.shoetracker.widget.ShoeWidget
import java.util.UUID

data class LiveTrackingStats(
    val steps: Long = 0L,
    val distanceKm: Double = 0.0,
    val sourceLabel: String = "Idle"
)

data class TrackingToggleResult(
    val updatedLedger: List<ShoeRecord>,
    val targetShoe: ShoeRecord,
    val stepsAdded: Long,
    val distanceAddedKm: Double,
    val isStarted: Boolean,
    val warning: String? = null
)

data class TrackingDiagnostics(
    val hcAvailable: Boolean = false,
    val hcUpdateRequired: Boolean = false,
    val hasHcSteps: Boolean = false,
    val hasHcDistance: Boolean = false,
    val hasSensorHardware: Boolean = false,
    val hasActivityPermission: Boolean = false,
    val configuredSource: String = SettingsManager.SOURCE_AUTO
) {
    val hasAnyWorkingSource: Boolean
        get() = (hcAvailable && (hasHcSteps || hasHcDistance)) || (hasSensorHardware && hasActivityPermission)
}

/**
 * Unified tracking coordinator used by both ShoeViewModel and the Glance widget action
 * so active-shoe enforcement, sensor fallback, notifications, and widget refresh stay consistent.
 */
class StepTrackingCoordinator(private val context: Context) {

    val healthConnectManager = HealthConnectManager(context)
    val stepSensorManager = StepSensorManager(context)
    private val localDataManager = LocalDataManager(context)
    private val settingsManager = SettingsManager(context)
    private val notificationManager = TrackingNotificationManager(context)
    private val sessionHistoryManager = SessionHistoryManager(context)

    companion object {
        private const val TAG = "StepTrackingCoordinator"
        const val LABEL_HEALTH_CONNECT = "Health Connect"
        const val LABEL_PHONE_SENSOR = "Phone Sensor"
        const val LABEL_ESTIMATED = "Health Connect (est.)"
        const val LABEL_NO_SOURCE = "No source"

        fun estimateDistanceKm(steps: Long, strideLengthMeters: Float): Double {
            if (steps <= 0L) return 0.0
            return (steps * strideLengthMeters.toDouble()) / 1000.0
        }

        fun resolveStats(
            configuredSource: String,
            hcResult: HealthStatsResult?,
            sensorDeltaSteps: Long?,
            strideLengthMeters: Float
        ): LiveTrackingStats {
            return when (configuredSource) {
                SettingsManager.SOURCE_PHONE_SENSOR -> {
                    val steps = sensorDeltaSteps ?: 0L
                    val label = if (sensorDeltaSteps != null) LABEL_PHONE_SENSOR else LABEL_NO_SOURCE
                    LiveTrackingStats(steps, estimateDistanceKm(steps, strideLengthMeters), label)
                }

                SettingsManager.SOURCE_HEALTH_CONNECT -> {
                    if (hcResult != null && hcResult.hadAnyPermission) {
                        val hasDist = hcResult.distanceKm > 0.0
                        val dist = if (hasDist) hcResult.distanceKm else estimateDistanceKm(hcResult.steps, strideLengthMeters)
                        val label = if (!hasDist && hcResult.steps > 0L) LABEL_ESTIMATED else LABEL_HEALTH_CONNECT
                        LiveTrackingStats(hcResult.steps, dist, label)
                    } else {
                        LiveTrackingStats(0L, 0.0, LABEL_NO_SOURCE)
                    }
                }

                else -> { // SOURCE_AUTO: prefer Health Connect when it has data, fall back to phone sensor
                    if (hcResult != null && hcResult.hadAnyPermission && (hcResult.steps > 0L || hcResult.distanceKm > 0.0)) {
                        val hasDist = hcResult.distanceKm > 0.0
                        val dist = if (hasDist) hcResult.distanceKm else estimateDistanceKm(hcResult.steps, strideLengthMeters)
                        val label = if (!hasDist && hcResult.steps > 0L) LABEL_ESTIMATED else LABEL_HEALTH_CONNECT
                        LiveTrackingStats(hcResult.steps, dist, label)
                    } else if (sensorDeltaSteps != null) {
                        LiveTrackingStats(sensorDeltaSteps, estimateDistanceKm(sensorDeltaSteps, strideLengthMeters), LABEL_PHONE_SENSOR)
                    } else if (hcResult != null && hcResult.hadAnyPermission) {
                        LiveTrackingStats(0L, 0.0, LABEL_HEALTH_CONNECT)
                    } else {
                        LiveTrackingStats(0L, 0.0, LABEL_NO_SOURCE)
                    }
                }
            }
        }
    }

    suspend fun getDiagnostics(): TrackingDiagnostics {
        return TrackingDiagnostics(
            hcAvailable = healthConnectManager.isAvailable(),
            hcUpdateRequired = healthConnectManager.isUpdateRequired(),
            hasHcSteps = healthConnectManager.hasStepsPermission(),
            hasHcDistance = healthConnectManager.hasDistancePermission(),
            hasSensorHardware = stepSensorManager.isHardwareSensorAvailable(),
            hasActivityPermission = stepSensorManager.hasActivityRecognitionPermission(),
            configuredSource = settingsManager.trackingSource.value
        )
    }

    suspend fun getLiveStats(activeShoe: ShoeRecord): LiveTrackingStats {
        if (!activeShoe.isActive || activeShoe.lastSyncTimestamp <= 0L) {
            return LiveTrackingStats()
        }
        val source = settingsManager.trackingSource.value
        val stride = settingsManager.strideLengthMeters.value
        val hcResult = if (source != SettingsManager.SOURCE_PHONE_SENSOR) {
            healthConnectManager.aggregateStatsResultSince(activeShoe.lastSyncTimestamp)
        } else {
            null
        }
        val sensorDelta = if (source != SettingsManager.SOURCE_HEALTH_CONNECT) {
            readSensorDeltaFor(activeShoe.shoeId)
        } else {
            null
        }
        return resolveStats(source, hcResult, sensorDelta, stride)
    }

    private suspend fun readSensorDeltaFor(shoeId: String): Long? {
        if (!stepSensorManager.canReadSensor()) return null
        if (stepSensorManager.getBaselineShoeId() != shoeId) return null
        val baseline = stepSensorManager.getBaselineSteps()
        if (baseline < 0L) return null
        val current = stepSensorManager.readCurrentCumulativeSteps() ?: return null
        return StepSensorManager.computeDeltaSteps(baseline, current)
    }

    private suspend fun recordSensorBaselineIfPossible(shoeId: String) {
        if (!stepSensorManager.canReadSensor()) {
            stepSensorManager.clearBaseline()
            return
        }
        val current = stepSensorManager.readCurrentCumulativeSteps()
        if (current != null) {
            stepSensorManager.saveBaseline(shoeId, current)
        } else {
            stepSensorManager.clearBaseline()
        }
    }

    suspend fun toggleShoe(shoeId: String, forceIsStarting: Boolean? = null): TrackingToggleResult? {
        val ledger = localDataManager.getShoesLedger().toMutableList()
        val index = ledger.indexOfFirst { it.shoeId == shoeId }
        if (index == -1) return null

        val targetShoe = ledger[index]
        val shouldStart = forceIsStarting ?: !targetShoe.isActive
        val now = System.currentTimeMillis()
        var stepsAdded = 0L
        var distanceAddedKm = 0.0
        var warning: String? = null
        val updatedTarget: ShoeRecord

        if (!shouldStart) {
            val stats = getLiveStats(targetShoe)
            stepsAdded = stats.steps
            distanceAddedKm = stats.distanceKm
            updatedTarget = targetShoe.copy(
                totalSteps = targetShoe.totalSteps + stepsAdded,
                totalDistance = targetShoe.totalDistance + distanceAddedKm,
                isActive = false,
                lastSyncTimestamp = now
            )
            ledger[index] = updatedTarget
            if (stepSensorManager.getBaselineShoeId() == shoeId) {
                stepSensorManager.clearBaseline()
            }
            if (targetShoe.lastSyncTimestamp > 0L) {
                sessionHistoryManager.addSession(
                    TrackingSession(
                        sessionId = UUID.randomUUID().toString(),
                        shoeId = targetShoe.shoeId,
                        shoeName = targetShoe.name,
                        shoeCategory = targetShoe.effectiveCategory(),
                        startTimeMs = targetShoe.lastSyncTimestamp,
                        endTimeMs = now,
                        steps = stepsAdded,
                        distanceKm = distanceAddedKm,
                        source = stats.sourceLabel
                    )
                )
            }
            if (stats.sourceLabel == LABEL_NO_SOURCE) {
                warning = "No step tracking permission granted. Grant Health Connect or Activity Recognition permission."
            }
        } else {
            // Stop any other currently active shoe first to prevent double-counting
            val activeIndex = ledger.indexOfFirst { it.isActive }
            if (activeIndex != -1 && activeIndex != index) {
                val activeShoe = ledger[activeIndex]
                val activeStats = getLiveStats(activeShoe)
                ledger[activeIndex] = activeShoe.copy(
                    totalSteps = activeShoe.totalSteps + activeStats.steps,
                    totalDistance = activeShoe.totalDistance + activeStats.distanceKm,
                    isActive = false,
                    lastSyncTimestamp = now
                )
                if (activeShoe.lastSyncTimestamp > 0L) {
                    sessionHistoryManager.addSession(
                        TrackingSession(
                            sessionId = UUID.randomUUID().toString(),
                            shoeId = activeShoe.shoeId,
                            shoeName = activeShoe.name,
                            shoeCategory = activeShoe.effectiveCategory(),
                            startTimeMs = activeShoe.lastSyncTimestamp,
                            endTimeMs = now,
                            steps = activeStats.steps,
                            distanceKm = activeStats.distanceKm,
                            source = activeStats.sourceLabel
                        )
                    )
                }
            }

            updatedTarget = targetShoe.copy(isActive = true, lastSyncTimestamp = now)
            ledger[index] = updatedTarget
            recordSensorBaselineIfPossible(shoeId)

            val diagnostics = getDiagnostics()
            if (!diagnostics.hasAnyWorkingSource) {
                warning = "Tracking started, but no step source is permitted yet. Tap Grant Permissions to count steps."
            }
        }

        localDataManager.saveShoesLedger(ledger)
        localDataManager.setUnsyncedChanges(true)

        val activeNow = ledger.firstOrNull { it.isActive }
        notificationManager.updateNotification(
            activeNow,
            settingsManager.showActiveShoeNotification.value
        )
        try {
            ShoeWidget().updateAll(context)
        } catch (e: Exception) {
            Log.w(TAG, "Widget refresh failed", e)
        }

        return TrackingToggleResult(
            updatedLedger = ledger,
            targetShoe = updatedTarget,
            stepsAdded = stepsAdded,
            distanceAddedKm = distanceAddedKm,
            isStarted = shouldStart,
            warning = warning
        )
    }
}
