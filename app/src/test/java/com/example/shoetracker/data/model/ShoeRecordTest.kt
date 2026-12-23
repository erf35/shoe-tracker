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
        val shoe = ShoeRecord(
            shoeId = "shoe-123",
            name = "Pegasus 40",
            totalSteps = 5000L,
            lastSyncTimestamp = 1690000000000L
        )

        assertEquals("shoe-123", shoe.shoeId)
        assertEquals("Pegasus 40", shoe.name)
        assertEquals(5000L, shoe.totalSteps)
        assertEquals(0.0, shoe.totalDistance, 0.0001)
        assertFalse(shoe.isActive)
        assertEquals(10000L, shoe.stepGoal)
    }

    @Test
    fun `test gson serialization and deserialization`() {
        val original = ShoeRecord(
            shoeId = "uuid-abc-123",
            name = "Ghost 15",
            totalSteps = 12500L,
            totalDistance = 15.5,
            lastSyncTimestamp = 1700000000000L,
            isActive = true,
            stepGoal = 20000L
        )

        val json = gson.toJson(original)
        assertTrue(json.contains("\"shoe_id\":\"uuid-abc-123\""))
        assertTrue(json.contains("\"total_steps\":12500"))
        assertTrue(json.contains("\"is_active\":true"))

        val deserialized = gson.fromJson(json, ShoeRecord::class.java)
        assertEquals(original.shoeId, deserialized.shoeId)
        assertEquals(original.name, deserialized.name)
        assertEquals(original.totalSteps, deserialized.totalSteps)
        assertEquals(original.totalDistance, deserialized.totalDistance, 0.0001)
        assertEquals(original.isActive, deserialized.isActive)
        assertEquals(original.stepGoal, deserialized.stepGoal)
    }
}
