package com.example.shoetracker.data.importer

import com.example.shoetracker.data.local.FakeSharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ImportHistoryManagerTest {

    private lateinit var manager: ImportHistoryManager

    @Before
    fun setup() {
        manager = ImportHistoryManager(FakeSharedPreferences.createMockContext())
        manager.clearAll()
    }

    private fun record(id: String, key: String, importedAt: Long) = ImportedActivityRecord(
        importId = id,
        sourceKey = key,
        sourceType = "GPX",
        title = "Run $id",
        shoeId = "shoe-1",
        shoeName = "Pegasus",
        stepsAdded = 5000L,
        distanceKmAdded = 4.5,
        activityTimestampMs = 1000L,
        importedAtMs = importedAt
    )

    @Test
    fun `records are sorted newest first and duplicate lookup works`() {
        manager.recordImports(listOf(record("1", "file:aaa", 100L), record("2", "hc:sess-2", 300L)))

        val history = manager.getHistory()
        assertEquals(2, history.size)
        assertEquals("2", history[0].importId)
        assertTrue(manager.isAlreadyImported("file:aaa"))
        assertFalse(manager.isAlreadyImported("file:bbb"))
        assertNotNull(manager.findBySourceKey("hc:sess-2"))
    }

    @Test
    fun `removeImport returns removed entry and clearAll empties storage`() {
        manager.recordImports(listOf(record("1", "file:aaa", 100L), record("2", "file:bbb", 200L)))

        val removed = manager.removeImport("1")
        assertNotNull(removed)
        assertEquals("1", removed!!.importId)
        assertNull(manager.findBySourceKey("file:aaa"))
        assertEquals(1, manager.getHistory().size)

        manager.clearAll()
        assertTrue(manager.getHistory().isEmpty())
    }
}
