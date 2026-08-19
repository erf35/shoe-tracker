package com.example.shoetracker.ui

import android.app.Application
import android.content.Intent
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.shoetracker.data.auth.AuthManager
import com.example.shoetracker.data.drive.DriveManager
import com.example.shoetracker.data.health.HealthConnectManager
import com.example.shoetracker.data.local.LocalDataManager
import com.example.shoetracker.data.local.SettingsManager
import com.example.shoetracker.data.model.ShoeRecord
import com.example.shoetracker.widget.ShoeWidget
import com.example.shoetracker.data.notification.TrackingNotificationManager
import com.google.api.client.googleapis.extensions.android.gms.auth.UserRecoverableAuthIOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class UiState {
    object Idle : UiState()
    object Loading : UiState()
    data class AuthRequired(val intent: Intent?) : UiState()
    data class Success(val message: String) : UiState()
    data class Error(val error: String) : UiState()
    data class ShoeStateChanged(val shoe: ShoeRecord, val stepsAdded: Long, val distanceAdded: Double, val isStarted: Boolean) : UiState()
}

class ShoeViewModel(application: Application) : AndroidViewModel(application) {
    
    private val _uiState = MutableStateFlow<UiState>(UiState.Idle)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _shoes = MutableStateFlow<List<ShoeRecord>>(emptyList())
    val shoes: StateFlow<List<ShoeRecord>> = _shoes.asStateFlow()

    private val _signedInEmail = MutableStateFlow<String?>(null)
    val signedInEmail: StateFlow<String?> = _signedInEmail.asStateFlow()

    private val authManager = AuthManager(application)
    val healthConnectManager = HealthConnectManager(application)
    private var driveManager: DriveManager? = null
    private val localDataManager = LocalDataManager(application)
    val settingsManager = SettingsManager(application)
    private val trackingNotificationManager = TrackingNotificationManager(application)

    var pendingShoeName: String? = null

    private val _pendingPairingShoe = MutableStateFlow<ShoeRecord?>(null)
    val pendingPairingShoe: StateFlow<ShoeRecord?> = _pendingPairingShoe.asStateFlow()

    private fun updateWidget() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                ShoeWidget().updateAll(getApplication())
            } catch (e: Exception) {
                // Ignore widget refresh error in background
            }
        }
    }

    private fun updateTrackingNotification() {
        val activeShoe = _shoes.value.firstOrNull { it.isActive }
        trackingNotificationManager.updateNotification(
            activeShoe,
            settingsManager.showActiveShoeNotification.value
        )
    }

    fun startNfcPairing(shoe: ShoeRecord) {
        _pendingPairingShoe.value = shoe
    }

    fun cancelNfcPairing() {
        _pendingPairingShoe.value = null
    }

    fun refreshFromLocalLedger() {
        val localShoes = localDataManager.getShoesLedger()
        if (localShoes != _shoes.value) {
            _shoes.value = localShoes
            updateTrackingNotification()
        }
    }

    fun initializeAuth() {
        _shoes.value = localDataManager.getShoesLedger()
        updateTrackingNotification()
        _signedInEmail.value = authManager.getSignedInEmail()
        _uiState.value = UiState.Loading
        val task = authManager.getSilentSignInTask()
        task.addOnSuccessListener { googleSignInAccount ->
            val account = googleSignInAccount.account
            if (account != null) {
                driveManager = DriveManager(getApplication(), account)
                _signedInEmail.value = authManager.getSignedInEmail()
                _uiState.value = UiState.Idle
                loadShoes()
            } else {
                _uiState.value = UiState.AuthRequired(authManager.getSignInIntent())
            }
        }.addOnFailureListener {
            _uiState.value = UiState.AuthRequired(authManager.getSignInIntent())
        }
    }

    fun handleSignInResult(intent: Intent) {
        val account = authManager.getSignedInAccount(intent)
        if (account != null) {
            driveManager = DriveManager(getApplication(), account)
            _signedInEmail.value = authManager.getSignedInEmail()
            _uiState.value = UiState.Idle
            loadShoes()
        } else {
            _uiState.value = UiState.Error("Sign in failed or cancelled.")
        }
    }

    fun toggleShoeState(shoeId: String) {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            
            try {
                val ledger = _shoes.value.toMutableList()
                val shoeIndex = ledger.indexOfFirst { it.shoeId == shoeId }
                
                if (shoeIndex == -1) {
                    _uiState.value = UiState.Error("Shoe not found in ledger")
                    return@launch
                }
                
                val targetShoe = ledger[shoeIndex]
                val now = System.currentTimeMillis()

                if (targetShoe.isActive) {
                    // Stop tracking target shoe
                    val (stepsSinceLastSync, distanceSinceLastSync) = healthConnectManager.aggregateStatsSince(targetShoe.lastSyncTimestamp)
                    val updatedShoe = targetShoe.copy(
                        totalSteps = targetShoe.totalSteps + stepsSinceLastSync,
                        totalDistance = targetShoe.totalDistance + distanceSinceLastSync,
                        isActive = false,
                        lastSyncTimestamp = now
                    )
                    ledger[shoeIndex] = updatedShoe
                    _uiState.value = UiState.ShoeStateChanged(updatedShoe, stepsSinceLastSync, distanceSinceLastSync, false)
                } else {
                    // Starting target shoe: stop any currently active shoe first to prevent overlapping steps
                    val activeIndex = ledger.indexOfFirst { it.isActive }
                    if (activeIndex != -1 && activeIndex != shoeIndex) {
                        val activeShoe = ledger[activeIndex]
                        val (activeSteps, activeDistance) = healthConnectManager.aggregateStatsSince(activeShoe.lastSyncTimestamp)
                        ledger[activeIndex] = activeShoe.copy(
                            totalSteps = activeShoe.totalSteps + activeSteps,
                            totalDistance = activeShoe.totalDistance + activeDistance,
                            isActive = false,
                            lastSyncTimestamp = now
                        )
                    }

                    val updatedShoe = targetShoe.copy(
                        isActive = true,
                        lastSyncTimestamp = now
                    )
                    ledger[shoeIndex] = updatedShoe
                    _uiState.value = UiState.ShoeStateChanged(updatedShoe, 0L, 0.0, true)
                }
                
                localDataManager.saveShoesLedger(ledger)
                localDataManager.setUnsyncedChanges(true)
                _shoes.value = ledger
                updateWidget()
                updateTrackingNotification()

                val dManager = driveManager
                if (dManager != null) {
                    try {
                        dManager.updateShoesLedger(ledger)
                        localDataManager.setUnsyncedChanges(false)
                    } catch (e: UserRecoverableAuthIOException) {
                        _uiState.value = UiState.AuthRequired(e.intent)
                    } catch (e: Exception) {
                        // Ignore offline errors
                    }
                }
            } catch (e: Exception) {
                _uiState.value = UiState.Error("Toggle failed: ${e.message}")
            }
        }
    }

    fun loadShoes() {
        viewModelScope.launch {
            _shoes.value = localDataManager.getShoesLedger()
            updateTrackingNotification()
            
            val dManager = driveManager ?: return@launch
            try {
                if (localDataManager.hasUnsyncedChanges()) {
                    dManager.updateShoesLedger(_shoes.value)
                    localDataManager.setUnsyncedChanges(false)
                } else {
                    val driveShoes = dManager.getShoesLedger()
                    // Re-check after the network call in case local changes were made while we were fetching
                    if (localDataManager.hasUnsyncedChanges()) {
                        dManager.updateShoesLedger(_shoes.value)
                        localDataManager.setUnsyncedChanges(false)
                    } else {
                        if (driveShoes.isNotEmpty() || _shoes.value.isEmpty()) {
                            localDataManager.saveShoesLedger(driveShoes)
                            _shoes.value = driveShoes
                            updateWidget()
                            updateTrackingNotification()
                        }
                    }
                }
            } catch (e: UserRecoverableAuthIOException) {
                _uiState.value = UiState.AuthRequired(e.intent)
            } catch (e: Exception) {
                // Ignore offline errors
            }
        }
    }

    fun saveNewShoe(newId: String, name: String) {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            try {
                val ledger = _shoes.value.toMutableList()
                val newShoe = ShoeRecord(
                    shoeId = newId,
                    name = name,
                    totalSteps = 0L,
                    totalDistance = 0.0,
                    lastSyncTimestamp = System.currentTimeMillis(),
                    isActive = false,
                    stepGoal = settingsManager.defaultStepGoal.value
                )
                ledger.add(newShoe)
                
                localDataManager.saveShoesLedger(ledger)
                localDataManager.setUnsyncedChanges(true)
                _shoes.value = ledger
                updateWidget()
                updateTrackingNotification()
                _uiState.value = UiState.Success("Shoe added locally")

                val dManager = driveManager
                if (dManager != null) {
                    try {
                        dManager.updateShoesLedger(ledger)
                        localDataManager.setUnsyncedChanges(false)
                        _uiState.value = UiState.Success("Shoe added successfully")
                    } catch (e: UserRecoverableAuthIOException) {
                        _uiState.value = UiState.AuthRequired(e.intent)
                    } catch (e: Exception) {
                        // ignore
                    }
                }
            } catch (e: Exception) {
                _uiState.value = UiState.Error("Add failed: ${e.message}")
            }
        }
    }

    fun updateShoe(shoeId: String, newName: String, newSteps: Long, newDistance: Double, newStepGoal: Long = 10000L) {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            try {
                val ledger = _shoes.value.toMutableList()
                val shoeIndex = ledger.indexOfFirst { it.shoeId == shoeId }
                if (shoeIndex != -1) {
                    val updatedShoe = ledger[shoeIndex].copy(
                        name = newName, 
                        totalSteps = newSteps, 
                        totalDistance = newDistance,
                        stepGoal = newStepGoal
                    )
                    ledger[shoeIndex] = updatedShoe
                    
                    localDataManager.saveShoesLedger(ledger)
                    localDataManager.setUnsyncedChanges(true)
                    _shoes.value = ledger
                    updateWidget()
                    updateTrackingNotification()
                    _uiState.value = UiState.Success("Shoe updated locally")

                    val dManager = driveManager
                    if (dManager != null) {
                        try {
                            dManager.updateShoesLedger(ledger)
                            localDataManager.setUnsyncedChanges(false)
                            _uiState.value = UiState.Success("Shoe updated successfully")
                        } catch (e: UserRecoverableAuthIOException) {
                            _uiState.value = UiState.AuthRequired(e.intent)
                        } catch (e: Exception) {
                            // ignore
                        }
                    }
                } else {
                    _uiState.value = UiState.Error("Shoe not found")
                }
            } catch (e: Exception) {
                _uiState.value = UiState.Error("Update failed: ${e.message}")
            }
        }
    }

    fun deleteShoe(shoeId: String) {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            try {
                val ledger = _shoes.value.toMutableList()
                val removed = ledger.removeAll { it.shoeId == shoeId }
                if (removed) {
                    localDataManager.saveShoesLedger(ledger)
                    localDataManager.setUnsyncedChanges(true)
                    _shoes.value = ledger
                    updateWidget()
                    updateTrackingNotification()
                    _uiState.value = UiState.Success("Shoe deleted locally")

                    val dManager = driveManager
                    if (dManager != null) {
                        try {
                            dManager.updateShoesLedger(ledger)
                            localDataManager.setUnsyncedChanges(false)
                            _uiState.value = UiState.Success("Shoe deleted successfully")
                        } catch (e: UserRecoverableAuthIOException) {
                            _uiState.value = UiState.AuthRequired(e.intent)
                        } catch (e: Exception) {
                            // ignore
                        }
                    }
                } else {
                    _uiState.value = UiState.Error("Shoe not found")
                }
            } catch (e: Exception) {
                _uiState.value = UiState.Error("Delete failed: ${e.message}")
            }
        }
    }

    fun signOutAccount() {
        authManager.signOut {
            _signedInEmail.value = null
            driveManager = null
            _uiState.value = UiState.Idle
        }
    }

    fun triggerSignIn() {
        _uiState.value = UiState.AuthRequired(authManager.getSignInIntent())
    }

    fun wipeAllData() {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            try {
                localDataManager.clearAllLocalData()
                val dManager = driveManager
                if (dManager != null) {
                    try {
                        dManager.clearShoesLedger()
                    } catch (e: Exception) {
                        // ignore Drive deletion errors if offline
                    }
                }
                _shoes.value = emptyList()
                updateWidget()
                trackingNotificationManager.cancelNotification()
                _uiState.value = UiState.Success("All data wiped successfully")
            } catch (e: Exception) {
                _uiState.value = UiState.Error("Wipe failed: ${e.message}")
            }
        }
    }

    fun setShowActiveShoeNotification(enabled: Boolean) {
        settingsManager.setShowActiveShoeNotification(enabled)
        updateTrackingNotification()
    }

    fun setDefaultStepGoal(goal: Long) {
        settingsManager.setDefaultStepGoal(goal)
    }

    fun setEnableStepTracking(enabled: Boolean) {
        settingsManager.setEnableStepTracking(enabled)
    }

    fun moveShoeLocal(fromIndex: Int, toIndex: Int) {
        val ledger = _shoes.value.toMutableList()
        if (fromIndex < 0 || fromIndex >= ledger.size || toIndex < 0 || toIndex >= ledger.size) return
        
        val item = ledger.removeAt(fromIndex)
        ledger.add(toIndex, item)
        _shoes.value = ledger
    }

    fun syncLedger() {
        viewModelScope.launch {
            try {
                val ledger = _shoes.value
                localDataManager.saveShoesLedger(ledger)
                localDataManager.setUnsyncedChanges(true)
                updateWidget()
                
                val dManager = driveManager
                if (dManager != null) {
                    try {
                        dManager.updateShoesLedger(ledger)
                        localDataManager.setUnsyncedChanges(false)
                    } catch (e: Exception) {
                        // ignore
                    }
                }
            } catch (e: Exception) {
                // ignore
            }
        }
    }

    fun exportDataToCsv(context: android.content.Context, uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val ledger = _shoes.value
                val unit = settingsManager.distanceUnit.value
                val unitLabel = if (unit == SettingsManager.UNIT_MI) "mi" else "km"
                val csvHeader = "Shoe ID,Name,Total Steps,Total Distance ($unitLabel),Last Sync Timestamp,Is Active,Step Goal\n"
                val csvContent = StringBuilder(csvHeader)
                for (shoe in ledger) {
                    val nameEscaped = shoe.name.replace("\"", "\"\"")
                    val distance = settingsManager.convertDistance(shoe.totalDistance)
                    csvContent.append("${shoe.shoeId},\"$nameEscaped\",${shoe.totalSteps},$distance,${shoe.lastSyncTimestamp},${shoe.isActive},${shoe.stepGoal}\n")
                }
                context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.write(csvContent.toString().toByteArray(Charsets.UTF_8))
                }
                _uiState.value = UiState.Success("Exported to CSV successfully")
            } catch (e: Exception) {
                _uiState.value = UiState.Error("Failed to export: ${e.message}")
            }
        }
    }

    fun clearState() {
        _uiState.value = UiState.Idle
    }
}
