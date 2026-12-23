package com.example.shoetracker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.shoetracker.data.sessions.SessionHistoryManager
import com.example.shoetracker.data.sessions.TrackingSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SessionsViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionHistoryManager = SessionHistoryManager(application)

    private val _sessions = MutableStateFlow<List<TrackingSession>>(emptyList())
    val sessions: StateFlow<List<TrackingSession>> = _sessions.asStateFlow()

    private val _selectedShoeId = MutableStateFlow<String?>(null)
    val selectedShoeId: StateFlow<String?> = _selectedShoeId.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String?>(null)
    val selectedCategory: StateFlow<String?> = _selectedCategory.asStateFlow()

    fun refresh() {
        _sessions.value = sessionHistoryManager.getSessions()
    }

    fun setShoeFilter(shoeId: String?) {
        _selectedShoeId.value = shoeId
    }

    fun setCategoryFilter(category: String?) {
        _selectedCategory.value = category
    }
}
