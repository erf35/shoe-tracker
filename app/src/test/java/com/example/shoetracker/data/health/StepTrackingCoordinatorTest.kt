package com.example.shoetracker.data.health

import com.example.shoetracker.data.local.SettingsManager
import org.junit.Assert.assertEquals
import org.junit.Test

class StepTrackingCoordinatorTest {

    @Test
    fun `computeDeltaSteps handles normal delta zero and reboot reset`() {
        assertEquals(500L, StepSensorManager.computeDeltaSteps(1000L, 1500L))
        assertEquals(0L, StepSensorManager.computeDeltaSteps(1000L, 1000L))
        // After device reboot, cumulative hardware counter resets below baseline
        assertEquals(120L, StepSensorManager.computeDeltaSteps(5000L, 120L))
        assertEquals(0L, StepSensorManager.computeDeltaSteps(-1L, 300L))
        assertEquals(0L, StepSensorManager.computeDeltaSteps(100L, -5L))
    }

    @Test
    fun `estimateDistanceKm computes expected distance`() {
        assertEquals(0.76, StepTrackingCoordinator.estimateDistanceKm(1000L, 0.76f), 0.0001)
        assertEquals(0.0, StepTrackingCoordinator.estimateDistanceKm(0L, 0.76f), 0.0001)
        assertEquals(0.0, StepTrackingCoordinator.estimateDistanceKm(-50L, 0.76f), 0.0001)
    }

    @Test
    fun `resolveStats auto mode prefers Health Connect when data present`() {
        val hc = HealthStatsResult(steps = 2000L, distanceKm = 1.6, hadAnyPermission = true)
        val result = StepTrackingCoordinator.resolveStats(
            configuredSource = SettingsManager.SOURCE_AUTO,
            hcResult = hc,
            sensorDeltaSteps = 1800L,
            strideLengthMeters = 0.76f
        )
        assertEquals(2000L, result.steps)
        assertEquals(1.6, result.distanceKm, 0.0001)
        assertEquals(StepTrackingCoordinator.LABEL_HEALTH_CONNECT, result.sourceLabel)
    }

    @Test
    fun `resolveStats auto mode estimates distance when Health Connect only grants steps`() {
        val hc = HealthStatsResult(steps = 1000L, distanceKm = 0.0, hadAnyPermission = true)
        val result = StepTrackingCoordinator.resolveStats(
            configuredSource = SettingsManager.SOURCE_AUTO,
            hcResult = hc,
            sensorDeltaSteps = null,
            strideLengthMeters = 0.80f
        )
        assertEquals(1000L, result.steps)
        assertEquals(0.80, result.distanceKm, 0.0001)
        assertEquals(StepTrackingCoordinator.LABEL_ESTIMATED, result.sourceLabel)
    }

    @Test
    fun `resolveStats auto mode falls back to phone sensor when Health Connect has no permission or zero`() {
        val noPermHc = HealthStatsResult(steps = 0L, distanceKm = 0.0, hadAnyPermission = false)
        val fallback1 = StepTrackingCoordinator.resolveStats(
            configuredSource = SettingsManager.SOURCE_AUTO,
            hcResult = noPermHc,
            sensorDeltaSteps = 650L,
            strideLengthMeters = 0.76f
        )
        assertEquals(650L, fallback1.steps)
        assertEquals(0.494, fallback1.distanceKm, 0.0001)
        assertEquals(StepTrackingCoordinator.LABEL_PHONE_SENSOR, fallback1.sourceLabel)

        val zeroHc = HealthStatsResult(steps = 0L, distanceKm = 0.0, hadAnyPermission = true)
        val fallback2 = StepTrackingCoordinator.resolveStats(
            configuredSource = SettingsManager.SOURCE_AUTO,
            hcResult = zeroHc,
            sensorDeltaSteps = 400L,
            strideLengthMeters = 0.76f
        )
        assertEquals(400L, fallback2.steps)
        assertEquals(StepTrackingCoordinator.LABEL_PHONE_SENSOR, fallback2.sourceLabel)
    }

    @Test
    fun `resolveStats phone sensor mode ignores Health Connect`() {
        val hc = HealthStatsResult(steps = 9999L, distanceKm = 8.0, hadAnyPermission = true)
        val result = StepTrackingCoordinator.resolveStats(
            configuredSource = SettingsManager.SOURCE_PHONE_SENSOR,
            hcResult = hc,
            sensorDeltaSteps = 300L,
            strideLengthMeters = 0.75f
        )
        assertEquals(300L, result.steps)
        assertEquals(0.225, result.distanceKm, 0.0001)
        assertEquals(StepTrackingCoordinator.LABEL_PHONE_SENSOR, result.sourceLabel)
    }

    @Test
    fun `resolveStats health connect mode reports no source when unpermitted`() {
        val result = StepTrackingCoordinator.resolveStats(
            configuredSource = SettingsManager.SOURCE_HEALTH_CONNECT,
            hcResult = HealthStatsResult(0L, 0.0, hadAnyPermission = false),
            sensorDeltaSteps = 500L,
            strideLengthMeters = 0.76f
        )
        assertEquals(0L, result.steps)
        assertEquals(StepTrackingCoordinator.LABEL_NO_SOURCE, result.sourceLabel)
    }
}
