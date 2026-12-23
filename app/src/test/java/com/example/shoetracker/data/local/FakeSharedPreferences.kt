package com.example.shoetracker.data.local

import android.content.Context
import android.content.SharedPreferences
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock

class FakeSharedPreferences : SharedPreferences {
    private val values = mutableMapOf<String, Any?>()

    override fun getString(key: String?, defValue: String?): String? {
        return (values[key] as? String) ?: defValue
    }

    override fun getBoolean(key: String?, defValue: Boolean): Boolean {
        return (values[key] as? Boolean) ?: defValue
    }

    override fun getLong(key: String?, defValue: Long): Long {
        return (values[key] as? Long) ?: defValue
    }

    override fun getInt(key: String?, defValue: Int): Int {
        return (values[key] as? Int) ?: defValue
    }

    override fun getFloat(key: String?, defValue: Float): Float {
        return (values[key] as? Float) ?: defValue
    }

    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? {
        @Suppress("UNCHECKED_CAST")
        return (values[key] as? MutableSet<String>) ?: defValues
    }

    override fun contains(key: String?): Boolean = values.containsKey(key)

    override fun getAll(): MutableMap<String, *> = values

    override fun edit(): SharedPreferences.Editor = Editor()

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    inner class Editor : SharedPreferences.Editor {
        override fun putString(key: String?, value: String?): SharedPreferences.Editor {
            if (key != null) values[key] = value
            return this
        }

        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor {
            if (key != null) values[key] = value
            return this
        }

        override fun putLong(key: String?, value: Long): SharedPreferences.Editor {
            if (key != null) values[key] = value
            return this
        }

        override fun putInt(key: String?, value: Int): SharedPreferences.Editor {
            if (key != null) values[key] = value
            return this
        }

        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor {
            if (key != null) values[key] = value
            return this
        }

        override fun putStringSet(key: String?, valuesSet: MutableSet<String>?): SharedPreferences.Editor {
            if (key != null) values[key] = valuesSet
            return this
        }

        override fun remove(key: String?): SharedPreferences.Editor {
            values.remove(key)
            return this
        }

        override fun clear(): SharedPreferences.Editor {
            values.clear()
            return this
        }

        override fun apply() {}
        override fun commit(): Boolean = true
    }

    companion object {
        fun createMockContext(): Context {
            val context = mock(Context::class.java)
            val fakePrefs = FakeSharedPreferences()
            `when`(context.getSharedPreferences(anyString(), anyInt())).thenReturn(fakePrefs)
            return context
        }
    }
}
