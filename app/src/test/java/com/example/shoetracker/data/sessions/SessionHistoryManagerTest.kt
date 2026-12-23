package com.example.shoetracker.data.sessions

import com.example.shoetracker.data.local.FakeSharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SessionHistoryManagerTest {

    private lateinit var manager: SessionHistoryManager

    @Before
    fun setup() {
        manager = SessionHistoryManager(FakeSharedPreferences.createMockContext())
        manager.clearAll()
    }

    private fun sample(id: String, start: Long, end: Long, steps: Long, distKm: Double) = TrackingSession(
        sessionId = id,
        shoeId = "shoe-1",
        shoeName = "Pegasus",
        shoeCategory = "Running",
        startTimeMs = start,
        endTimeMs = end,
        steps = steps,
        distanceKm = distKm,
        source = "Health Connect"
    )

    @Test
    fun `sessions are sorted newest first and summary aggregates correctly`() {
        manager.addSession(sample("s1", 0L, 600_000L, 1200L, 1.0))
        manager.addSession(sample("s2", 1_000_000L, 2_800_000L, 3800L, 3.5))

        val list = manager.getSessions()
        assertEquals(2, list.size)
        assertEquals("s2", list[0].sessionId)

        val summary = SessionHistoryManager.computeSummary(list)
        assertEquals(2, summary.count)
        assertEquals(5000L, summary.totalSteps)
        assertEquals(4.5, summary.totalDistanceKm, 0.0001)
        assertEquals(2_400_000L, summary.totalDurationMs)
    }

    @Test
    fun `deleteSession and clearAll work as expected`() {
        manager.addSessions(listOf(sample("s1", 0L, 1000L, 100L, 0.1), sample("s2", 0L, 2000L, 200L, 0.2)))
        assertNotNull(manager.deleteSession("s1"))
        assertEquals(1, manager.getSessions().size)
        manager.clearAll()
        assertTrue(manager.getSessions().isEmpty())
    }
}
