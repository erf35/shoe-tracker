package com.example.shoetracker.data.importer

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class ImportedActivityRecord(
    val importId: String,
    val sourceKey: String,
    val sourceType: String,
    val title: String,
    val shoeId: String,
    val shoeName: String,
    val stepsAdded: Long,
    val distanceKmAdded: Double,
    val activityTimestampMs: Long,
    val importedAtMs: Long
)

class ImportHistoryManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    companion object {
        private const val PREFS_NAME = "shoe_tracker_imports"
        private const val KEY_HISTORY = "imported_activities"
        private const val MAX_HISTORY_SIZE = 200
    }

    fun getHistory(): List<ImportedActivityRecord> {
        val json = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        val type = object : TypeToken<List<ImportedActivityRecord>>() {}.type
        return try {
            (gson.fromJson<List<ImportedActivityRecord>>(json, type) ?: emptyList())
                .sortedByDescending { it.importedAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun findBySourceKey(sourceKey: String): ImportedActivityRecord? {
        return getHistory().firstOrNull { it.sourceKey == sourceKey }
    }

    fun isAlreadyImported(sourceKey: String): Boolean {
        return findBySourceKey(sourceKey) != null
    }

    fun getImportedSourceKeys(): Set<String> {
        return getHistory().map { it.sourceKey }.toSet()
    }

    fun recordImports(newRecords: List<ImportedActivityRecord>) {
        if (newRecords.isEmpty()) return
        val combined = (newRecords + getHistory())
            .sortedByDescending { it.importedAtMs }
            .take(MAX_HISTORY_SIZE)
        saveHistory(combined)
    }

    fun removeImport(importId: String): ImportedActivityRecord? {
        val current = getHistory().toMutableList()
        val idx = current.indexOfFirst { it.importId == importId }
        if (idx == -1) return null
        val removed = current.removeAt(idx)
        saveHistory(current)
        return removed
    }

    fun clearAll() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    private fun saveHistory(records: List<ImportedActivityRecord>) {
        prefs.edit().putString(KEY_HISTORY, gson.toJson(records)).apply()
    }
}
