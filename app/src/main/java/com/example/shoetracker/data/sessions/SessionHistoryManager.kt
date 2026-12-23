package com.example.shoetracker.data.sessions

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class TrackingSession(
    val sessionId: String,
    val shoeId: String,
    val shoeName: String,
    val shoeCategory: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val steps: Long,
    val distanceKm: Double,
    val source: String,
    val notes: String = ""
) {
    val durationMs: Long
        get() = (endTimeMs - startTimeMs).coerceAtLeast(0L)
}

data class SessionSummary(
    val count: Int = 0,
    val totalSteps: Long = 0L,
    val totalDistanceKm: Double = 0.0,
    val totalDurationMs: Long = 0L
)

class SessionHistoryManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    companion object {
        private const val PREFS_NAME = "shoe_tracker_sessions"
        private const val KEY_SESSIONS = "tracking_sessions"
        private const val MAX_SESSIONS = 500

        fun computeSummary(sessions: List<TrackingSession>): SessionSummary {
            if (sessions.isEmpty()) return SessionSummary()
            return SessionSummary(
                count = sessions.size,
                totalSteps = sessions.sumOf { it.steps.coerceAtLeast(0L) },
                totalDistanceKm = sessions.sumOf { it.distanceKm.coerceAtLeast(0.0) },
                totalDurationMs = sessions.sumOf { it.durationMs }
            )
        }
    }

    fun getSessions(): List<TrackingSession> {
        val json = prefs.getString(KEY_SESSIONS, null) ?: return emptyList()
        val type = object : TypeToken<List<TrackingSession>>() {}.type
        return try {
            (gson.fromJson<List<TrackingSession>>(json, type) ?: emptyList())
                .sortedByDescending { it.endTimeMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addSession(session: TrackingSession) {
        addSessions(listOf(session))
    }

    fun addSessions(newSessions: List<TrackingSession>) {
        if (newSessions.isEmpty()) return
        val combined = (newSessions + getSessions())
            .sortedByDescending { it.endTimeMs }
            .take(MAX_SESSIONS)
        saveSessions(combined)
    }

    fun deleteSession(sessionId: String): TrackingSession? {
        val current = getSessions().toMutableList()
        val idx = current.indexOfFirst { it.sessionId == sessionId }
        if (idx == -1) return null
        val removed = current.removeAt(idx)
        saveSessions(current)
        return removed
    }

    fun clearAll() {
        prefs.edit().remove(KEY_SESSIONS).apply()
    }

    private fun saveSessions(sessions: List<TrackingSession>) {
        prefs.edit().putString(KEY_SESSIONS, gson.toJson(sessions)).apply()
    }
}
