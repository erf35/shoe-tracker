package com.example.shoetracker.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.shoetracker.data.model.ShoeRecord
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class LocalDataManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("shoe_tracker_local", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val LEDGER_KEY = "shoes_ledger"
    private val UNSYNCED_KEY = "unsynced_changes"

    fun getShoesLedger(): List<ShoeRecord> {
        val json = prefs.getString(LEDGER_KEY, null) ?: return emptyList()
        val type = object : TypeToken<List<ShoeRecord>>() {}.type
        return try {
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun saveShoesLedger(shoes: List<ShoeRecord>) {
        val json = gson.toJson(shoes)
        prefs.edit().putString(LEDGER_KEY, json).apply()
    }

    fun hasUnsyncedChanges(): Boolean {
        return prefs.getBoolean(UNSYNCED_KEY, false)
    }

    fun setUnsyncedChanges(value: Boolean) {
        prefs.edit().putBoolean(UNSYNCED_KEY, value).apply()
    }

    fun clearAllLocalData() {
        prefs.edit().clear().apply()
    }
}
