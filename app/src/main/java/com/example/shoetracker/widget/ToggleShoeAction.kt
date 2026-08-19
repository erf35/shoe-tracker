package com.example.shoetracker.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import com.example.shoetracker.data.health.HealthConnectManager
import com.example.shoetracker.data.local.LocalDataManager

class ToggleShoeAction : ActionCallback {
    
    companion object {
        val shoeIdKey = ActionParameters.Key<String>("shoeId")
        val isStartingKey = ActionParameters.Key<Boolean>("isStarting")
    }

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val shoeId = parameters[shoeIdKey] ?: return
        val isStarting = parameters[isStartingKey] ?: return
        
        val localDataManager = LocalDataManager(context)
        val ledger = localDataManager.getShoesLedger().toMutableList()
        val index = ledger.indexOfFirst { it.shoeId == shoeId }
        
        if (index == -1) return
        
        val healthConnectManager = HealthConnectManager(context)
        val now = System.currentTimeMillis()
        
        if (isStarting) {
            // Stop any other currently active shoe first to prevent overlapping steps
            val activeIndex = ledger.indexOfFirst { it.isActive }
            if (activeIndex != -1 && activeIndex != index) {
                val activeShoe = ledger[activeIndex]
                var activeSteps = 0L
                var activeDistance = 0.0
                try {
                    val stats = healthConnectManager.aggregateStatsSince(activeShoe.lastSyncTimestamp)
                    activeSteps = stats.first
                    activeDistance = stats.second
                } catch (e: Exception) {
                    // Ignore background read error
                }
                ledger[activeIndex] = activeShoe.copy(
                    totalSteps = activeShoe.totalSteps + activeSteps,
                    totalDistance = activeShoe.totalDistance + activeDistance,
                    isActive = false,
                    lastSyncTimestamp = now
                )
            }

            // Start tracking requested shoe
            ledger[index] = ledger[index].copy(
                isActive = true,
                lastSyncTimestamp = now
            )
        } else {
            // Stop tracking requested shoe
            val shoe = ledger[index]
            var stepsSinceLastSync = 0L
            var distanceSinceLastSync = 0.0
            try {
                val stats = healthConnectManager.aggregateStatsSince(shoe.lastSyncTimestamp)
                stepsSinceLastSync = stats.first
                distanceSinceLastSync = stats.second
            } catch (e: Exception) {
                // Ignore background read error
            }
            ledger[index] = shoe.copy(
                totalSteps = shoe.totalSteps + stepsSinceLastSync,
                totalDistance = shoe.totalDistance + distanceSinceLastSync,
                isActive = false,
                lastSyncTimestamp = now
            )
        }
        
        localDataManager.saveShoesLedger(ledger)
        localDataManager.setUnsyncedChanges(true)
        
        // Refresh the widget
        ShoeWidget().updateAll(context)
    }
}
