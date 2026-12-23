package com.example.shoetracker.data.model

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShoeRecordTest {

    private val gson = Gson()

    @Test
    fun `test shoe record default values`() {
        val shoe = ShoeRecord(shoeId = "shoe-123", name = "Pegasus 40", totalSteps = 5000L, lastSyncTimestamp = 1690000000000L)
        assertEquals("shoe-123", shoe.shoeId)
        assertEquals("Pegasus 40", shoe.name)
        assertEquals(5000L, shoe.totalSteps)
        assertEquals(0.0, shoe.totalDistance, 0.0001)
        assertFalse(shoe.isActive)
        assertEquals(10000L, shoe.stepGoal)
        assertEquals(ShoeRecord.DEFAULT_CATEGORY, shoe.effectiveCategory())
    }

    @Test
    fun `test gson serialization and legacy json without category`() {
        val original = ShoeRecord("uuid-abc-123", "Ghost 15", 12500L, 15.5, 1700000000000L, true, 20000L, "Running")
        val json = gson.toJson(original)
        assertTrue(json.contains("\"category\":\"Running\""))
        val deserialized = gson.fromJson(json, ShoeRecord::class.java)
        assertEquals("Running", deserialized.effectiveCategory())

        val legacyJson = """{"shoe_id":"old-1","name":"Old Shoe","total_steps":3000,"total_distance":2.4,"last_sync_timestamp":100,"is_active":false,"step_goal":10000}"""
        val legacyShoe = gson.fromJson(legacyJson, ShoeRecord::class.java)
        assertEquals(ShoeRecord.DEFAULT_CATEGORY, legacyShoe.effectiveCategory())
    }

    @Test
    fun `test ShoeSorter filter and all sort orders`() {
        val a = ShoeRecord("1", "Zephyr", 1000L, 1.0, 300L, false, 1000L, "Running") // 100% wear
        val b = ShoeRecord("2", "Alpha", 5000L, 4.0, 100L, false, 10000L, "Walking") // 50% wear
        val c = ShoeRecord("3", "Middle", 3000L, 8.0, 200L, false, 10000L, "Running") // 30% wear
        val all = listOf(a, b, c)

        assertEquals(listOf("1", "3"), ShoeSorter.filterAndSort(all, "Running", ShoeSorter.SORT_MANUAL).map { it.shoeId })
        assertEquals(listOf("2", "3", "1"), ShoeSorter.filterAndSort(all, null, ShoeSorter.SORT_NAME_ASC).map { it.shoeId })
        assertEquals(listOf("2", "3", "1"), ShoeSorter.filterAndSort(all, null, ShoeSorter.SORT_STEPS_DESC).map { it.shoeId })
        assertEquals(listOf("3", "2", "1"), ShoeSorter.filterAndSort(all, null, ShoeSorter.SORT_DISTANCE_DESC).map { it.shoeId })
        assertEquals(listOf("1", "2", "3"), ShoeSorter.filterAndSort(all, null, ShoeSorter.SORT_WEAR_DESC).map { it.shoeId })
        assertEquals(listOf("1", "3", "2"), ShoeSorter.filterAndSort(all, null, ShoeSorter.SORT_RECENT).map { it.shoeId })
    }
}
