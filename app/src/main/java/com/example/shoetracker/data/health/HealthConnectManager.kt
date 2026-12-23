package com.example.shoetracker.data.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant

data class HealthStatsResult(
    val steps: Long,
    val distanceKm: Double,
    val hadAnyPermission: Boolean,
    val errorMessage: String? = null
)

class HealthConnectManager(private val context: Context) {

    companion object {
        private const val TAG = "HealthConnectManager"
        private const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"
        val STEPS_PERMISSION: String = HealthPermission.getReadPermission(StepsRecord::class)
        val DISTANCE_PERMISSION: String = HealthPermission.getReadPermission(DistanceRecord::class)
    }

    val requiredPermissions: Set<String> = setOf(STEPS_PERMISSION, DISTANCE_PERMISSION)

    fun getSdkStatus(): Int {
        return try {
            HealthConnectClient.getSdkStatus(context)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking Health Connect SDK status", e)
            HealthConnectClient.SDK_UNAVAILABLE
        }
    }

    fun isAvailable(): Boolean {
        return getSdkStatus() == HealthConnectClient.SDK_AVAILABLE
    }

    fun isUpdateRequired(): Boolean {
        return getSdkStatus() == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED
    }

    private val healthConnectClient: HealthConnectClient? by lazy {
        if (isAvailable()) {
            try {
                HealthConnectClient.getOrCreate(context)
            } catch (e: Exception) {
                Log.e(TAG, "Error initializing HealthConnectClient", e)
                null
            }
        } else {
            null
        }
    }

    suspend fun getGrantedPermissions(): Set<String> {
        val client = healthConnectClient ?: return emptySet()
        return try {
            client.permissionController.getGrantedPermissions()
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching granted Health Connect permissions", e)
            emptySet()
        }
    }

    suspend fun hasAllPermissions(): Boolean {
        return getGrantedPermissions().containsAll(requiredPermissions)
    }

    suspend fun hasStepsPermission(): Boolean {
        return getGrantedPermissions().contains(STEPS_PERMISSION)
    }

    suspend fun hasDistancePermission(): Boolean {
        return getGrantedPermissions().contains(DISTANCE_PERMISSION)
    }

    suspend fun hasAnyTrackingPermission(): Boolean {
        val granted = getGrantedPermissions()
        return granted.contains(STEPS_PERMISSION) || granted.contains(DISTANCE_PERMISSION)
    }

    /**
     * Queries Health Connect for whichever metrics the user has granted permission to read.
     * Partial grants (e.g. steps without distance) still return steps instead of dropping both.
     */
    suspend fun aggregateStatsResultSince(timestampMs: Long): HealthStatsResult {
        if (timestampMs <= 0L) {
            return HealthStatsResult(0L, 0.0, hadAnyPermission = false, errorMessage = "Invalid start timestamp")
        }

        val client = healthConnectClient
            ?: return HealthStatsResult(
                0L,
                0.0,
                hadAnyPermission = false,
                errorMessage = if (isUpdateRequired()) "Health Connect update required" else "Health Connect unavailable"
            )

        val granted = getGrantedPermissions()
        val canReadSteps = granted.contains(STEPS_PERMISSION)
        val canReadDistance = granted.contains(DISTANCE_PERMISSION)
        if (!canReadSteps && !canReadDistance) {
            Log.w(TAG, "No Health Connect tracking permissions granted")
            return HealthStatsResult(
                0L,
                0.0,
                hadAnyPermission = false,
                errorMessage = "Health Connect permissions missing"
            )
        }

        val startTime = Instant.ofEpochMilli(timestampMs)
        var endTime = Instant.now()
        if (!startTime.isBefore(endTime)) {
            endTime = startTime.plusMillis(1000)
        }

        val metrics = buildSet<androidx.health.connect.client.aggregate.AggregateMetric<*>> {
            if (canReadSteps) add(StepsRecord.COUNT_TOTAL)
            if (canReadDistance) add(DistanceRecord.DISTANCE_TOTAL)
        }

        return try {
            val response: AggregationResult = client.aggregate(
                AggregateRequest(
                    metrics = metrics,
                    timeRangeFilter = TimeRangeFilter.between(startTime, endTime)
                )
            )
            val steps = if (canReadSteps) response[StepsRecord.COUNT_TOTAL] ?: 0L else 0L
            val distanceKm = if (canReadDistance) response[DistanceRecord.DISTANCE_TOTAL]?.inKilometers ?: 0.0 else 0.0
            Log.d(TAG, "Aggregated HC stats [$startTime -> $endTime]: steps=$steps, distKm=$distanceKm")
            HealthStatsResult(steps, distanceKm, hadAnyPermission = true)
        } catch (e: Exception) {
            Log.e(TAG, "Error aggregating stats from Health Connect", e)
            HealthStatsResult(0L, 0.0, hadAnyPermission = true, errorMessage = e.message)
        }
    }

    suspend fun aggregateStatsSince(timestampMs: Long): Pair<Long, Double> {
        val result = aggregateStatsResultSince(timestampMs)
        return Pair(result.steps, result.distanceKm)
    }

    fun createManageHealthConnectIntent(): Intent {
        return if (isAvailable() || isUpdateRequired()) {
            Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            val uri = Uri.parse("market://details?id=$HEALTH_CONNECT_PACKAGE&url=healthconnect%3A%2F%2Fonboarding")
            Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.android.vending")
                putExtra("overlay", true)
                putExtra("callerId", context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}
