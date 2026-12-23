package com.example.shoetracker.data.local

import com.example.shoetracker.data.model.ShoeRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LocalDataManagerTest {

    private lateinit var localDataManager: LocalDataManager

    @Before
    fun setup() {
        val mockContext = FakeSharedPreferences.createMockContext()
        localDataManager = LocalDataManager(mockContext)
        localDataManager.clearAllLocalData()
    }

    @Test
    fun `getShoesLedger returns empty list by default`() {
        val shoes = localDataManager.getShoesLedger()
        assertTrue(shoes.isEmpty())
    }

    @Test
    fun `saveShoesLedger persists shoe list`() {
        val testShoes = listOf(
            ShoeRecord(shoeId = "1", name = "Runner 1", totalSteps = 1000L, lastSyncTimestamp = 100L),
            ShoeRecord(shoeId = "2", name = "Runner 2", totalSteps = 2000L, lastSyncTimestamp = 200L, isActive = true)
        )

        localDataManager.saveShoesLedger(testShoes)
        val loaded = localDataManager.getShoesLedger()

        assertEquals(2, loaded.size)
        assertEquals("Runner 1", loaded[0].name)
        assertEquals("Runner 2", loaded[1].name)
        assertTrue(loaded[1].isActive)
    }

    @Test
    fun `unsynced changes flag works correctly`() {
        assertFalse(localDataManager.hasUnsyncedChanges())

        localDataManager.setUnsyncedChanges(true)
        assertTrue(localDataManager.hasUnsyncedChanges())

        localDataManager.setUnsyncedChanges(false)
        assertFalse(localDataManager.hasUnsyncedChanges())
    }

    @Test
    fun `clearAllLocalData wipes all stored records and flags`() {
        val testShoes = listOf(
            ShoeRecord(shoeId = "1", name = "Runner 1", totalSteps = 1000L, lastSyncTimestamp = 100L)
        )
        localDataManager.saveShoesLedger(testShoes)
        localDataManager.setUnsyncedChanges(true)

        localDataManager.clearAllLocalData()

        assertTrue(localDataManager.getShoesLedger().isEmpty())
        assertFalse(localDataManager.hasUnsyncedChanges())
    }
}
