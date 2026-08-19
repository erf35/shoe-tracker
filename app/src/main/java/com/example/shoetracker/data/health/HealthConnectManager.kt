package com.example.shoetracker.data.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant

class HealthConnectManager(private val context: Context) {
    
    fun isAvailable(): Boolean {
        return HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    }

    private val healthConnectClient: HealthConnectClient? by lazy {
        if (isAvailable()) {
            try {
                HealthConnectClient.getOrCreate(context)
            } catch (e: Exception) {
                Log.e("HealthConnectManager", "Error initializing HealthConnectClient", e)
                null
            }
        } else {
            null
        }
    }

    val requiredPermissions = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class)
    )

    suspend fun hasAllPermissions(): Boolean {
        val client = healthConnectClient ?: return false
        return try {
            val granted = client.permissionController.getGrantedPermissions()
            granted.containsAll(requiredPermissions)
        } catch (e: Exception) {
            Log.e("HealthConnectManager", "Error checking permissions", e)
            false
        }
    }

    suspend fun aggregateStatsSince(timestampMs: Long): Pair<Long, Double> {
        if (timestampMs <= 0L) {
            return Pair(0L, 0.0)
        }

        val client = healthConnectClient ?: return Pair(0L, 0.0)
        if (!hasAllPermissions()) {
            return Pair(0L, 0.0)
        }

        val startTime = Instant.ofEpochMilli(timestampMs)
        val endTime = Instant.now()
        
        if (!startTime.isBefore(endTime)) {
            return Pair(0L, 0.0)
        }

        try {
            val response = client.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL, DistanceRecord.DISTANCE_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime)
                )
            )
            val steps = response[StepsRecord.COUNT_TOTAL] ?: 0L
            val distance = response[DistanceRecord.DISTANCE_TOTAL]?.inKilometers ?: 0.0
            return Pair(steps, distance)
        } catch (e: Exception) {
            Log.e("HealthConnectManager", "Error aggregating stats", e)
        }
        return Pair(0L, 0.0)
    }
}
