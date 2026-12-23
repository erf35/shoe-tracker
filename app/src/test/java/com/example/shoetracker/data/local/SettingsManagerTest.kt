package com.example.shoetracker.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SettingsManagerTest {

    private lateinit var settingsManager: SettingsManager

    @Before
    fun setup() {
        val mockContext = FakeSharedPreferences.createMockContext()
        settingsManager = SettingsManager(mockContext)
    }

    @Test
    fun `test default settings values`() {
        assertEquals(SettingsManager.UNIT_KM, settingsManager.distanceUnit.value)
        assertEquals(SettingsManager.DARK_MODE_SYSTEM, settingsManager.darkMode.value)
        assertTrue(settingsManager.autoSync.value)
        assertTrue(settingsManager.showActiveShoeNotification.value)
        assertEquals(10000L, settingsManager.defaultStepGoal.value)
        assertTrue(settingsManager.enableStepTracking.value)
        assertEquals(SettingsManager.SOURCE_AUTO, settingsManager.trackingSource.value)
        assertEquals(0.76f, settingsManager.strideLengthMeters.value, 0.0001f)
        assertFalse(settingsManager.useDynamicColor.value)
        assertFalse(settingsManager.instantNfcToggle.value)
    }

    @Test
    fun `test setDistanceUnit updates flow and unit conversions`() {
        settingsManager.setDistanceUnit(SettingsManager.UNIT_MI)
        assertEquals(SettingsManager.UNIT_MI, settingsManager.distanceUnit.value)
        assertEquals(SettingsManager.UNIT_MI, settingsManager.distanceUnitLabel())

        val distanceKm = 10.0
        val convertedMi = settingsManager.convertDistance(distanceKm)
        assertEquals(6.21371, convertedMi, 0.0001)
        assertEquals(distanceKm, settingsManager.convertToKm(convertedMi), 0.0001)

        settingsManager.setDistanceUnit(SettingsManager.UNIT_KM)
        assertEquals(10.0, settingsManager.convertDistance(distanceKm), 0.0001)
        assertEquals(10.0, settingsManager.convertToKm(10.0), 0.0001)
    }

    @Test
    fun `test setDarkMode updates flow`() {
        settingsManager.setDarkMode(SettingsManager.DARK_MODE_DARK)
        assertEquals(SettingsManager.DARK_MODE_DARK, settingsManager.darkMode.value)

        settingsManager.setDarkMode(SettingsManager.DARK_MODE_LIGHT)
        assertEquals(SettingsManager.DARK_MODE_LIGHT, settingsManager.darkMode.value)
    }

    @Test
    fun `test toggling boolean settings`() {
        settingsManager.setAutoSync(false)
        assertFalse(settingsManager.autoSync.value)

        settingsManager.setShowActiveShoeNotification(false)
        assertFalse(settingsManager.showActiveShoeNotification.value)

        settingsManager.setEnableStepTracking(false)
        assertFalse(settingsManager.enableStepTracking.value)

        settingsManager.setUseDynamicColor(true)
        assertTrue(settingsManager.useDynamicColor.value)

        settingsManager.setInstantNfcToggle(true)
        assertTrue(settingsManager.instantNfcToggle.value)
    }

    @Test
    fun `test setDefaultStepGoal updates default goal`() {
        settingsManager.setDefaultStepGoal(15000L)
        assertEquals(15000L, settingsManager.defaultStepGoal.value)
    }

    @Test
    fun `test trackingSource validation and strideLength clamping`() {
        settingsManager.setTrackingSource(SettingsManager.SOURCE_PHONE_SENSOR)
        assertEquals(SettingsManager.SOURCE_PHONE_SENSOR, settingsManager.trackingSource.value)

        settingsManager.setTrackingSource("invalid_source")
        assertEquals(SettingsManager.SOURCE_AUTO, settingsManager.trackingSource.value)

        settingsManager.setStrideLengthMeters(0.1f)
        assertEquals(SettingsManager.MIN_STRIDE_LENGTH_METERS, settingsManager.strideLengthMeters.value, 0.0001f)

        settingsManager.setStrideLengthMeters(5.0f)
        assertEquals(SettingsManager.MAX_STRIDE_LENGTH_METERS, settingsManager.strideLengthMeters.value, 0.0001f)

        settingsManager.setStrideLengthMeters(0.82f)
        assertEquals(0.82f, settingsManager.strideLengthMeters.value, 0.0001f)
        assertTrue(settingsManager.isStrideManual.value)
        assertEquals(SettingsManager.STRIDE_SOURCE_MANUAL, settingsManager.strideSourceLabel.value)

        settingsManager.setCalibratedStride(0.74f, 1.08f, "Auto • Health Connect 30d")
        assertEquals(0.74f, settingsManager.strideLengthMeters.value, 0.0001f)
        assertEquals(1.08f, settingsManager.runStrideLengthMeters.value, 0.0001f)
        assertFalse(settingsManager.isStrideManual.value)
        assertEquals("Auto • Health Connect 30d", settingsManager.strideSourceLabel.value)

        settingsManager.setManualStride(0.79f, 1.12f, "Estimated from height (180 cm)")
        assertEquals(0.79f, settingsManager.strideLengthMeters.value, 0.0001f)
        assertEquals(1.12f, settingsManager.runStrideLengthMeters.value, 0.0001f)
        assertTrue(settingsManager.isStrideManual.value)
        assertEquals("Estimated from height (180 cm)", settingsManager.strideSourceLabel.value)
    }

    @Test
    fun `test github repo normalization`() {
        settingsManager.setGithubRepo("  https://github.com/octocat/shoe-tracker.git/ ")
        assertEquals("octocat/shoe-tracker", settingsManager.getEffectiveGithubRepo())

        settingsManager.setGithubRepo("octocat/shoe-tracker")
        assertEquals("octocat/shoe-tracker", settingsManager.getEffectiveGithubRepo())
    }

    @Test
    fun `test shoe sort order and custom categories`() {
        assertEquals(SettingsManager.DEFAULT_SHOE_CATEGORIES, settingsManager.shoeCategories.value)
        settingsManager.setShoeSortOrder(com.example.shoetracker.data.model.ShoeSorter.SORT_DISTANCE_DESC)
        assertEquals(com.example.shoetracker.data.model.ShoeSorter.SORT_DISTANCE_DESC, settingsManager.shoeSortOrder.value)
        settingsManager.setShoeSortOrder("bogus")
        assertEquals(com.example.shoetracker.data.model.ShoeSorter.SORT_MANUAL, settingsManager.shoeSortOrder.value)

        assertTrue(settingsManager.addShoeCategory("Track"))
        assertFalse(settingsManager.addShoeCategory("track")) // duplicate case-insensitive
        assertTrue(settingsManager.shoeCategories.value.contains("Track"))
        assertTrue(settingsManager.removeShoeCategory("Track"))
        assertFalse(settingsManager.shoeCategories.value.contains("Track"))
    }
}
