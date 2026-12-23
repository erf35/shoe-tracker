package com.example.shoetracker.data.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.aggregate.AggregationResult
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.example.shoetracker.data.importer.RouteFileParser
import java.time.Instant
import java.time.temporal.ChronoUnit

data class HealthStatsResult(
    val steps: Long,
    val distanceKm: Double,
    val hadAnyPermission: Boolean,
    val errorMessage: String? = null
)

data class HealthWorkoutSession(
    val sessionId: String,
    val title: String,
    val exerciseType: Int,
    val exerciseLabel: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val steps: Long,
    val distanceKm: Double,
    val stepsEstimated: Boolean
)

class HealthConnectManager(private val context: Context) {

    companion object {
        private const val TAG = "HealthConnectManager"
        private const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"
        val STEPS_PERMISSION: String = HealthPermission.getReadPermission(StepsRecord::class)
        val DISTANCE_PERMISSION: String = HealthPermission.getReadPermission(DistanceRecord::class)
        val EXERCISE_PERMISSION: String = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
        val HEIGHT_PERMISSION: String = HealthPermission.getReadPermission(HeightRecord::class)

        private val WALK_RUN_TYPES = setOf(
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING,
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL,
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING
        )

        fun exerciseTypeLabel(type: Int): String = when (type) {
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Walk"
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Run"
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Treadmill Run"
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hike"
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Bike"
            else -> "Workout"
        }
    }

    val requiredPermissions: Set<String> = setOf(STEPS_PERMISSION, DISTANCE_PERMISSION)
    val exercisePermissions: Set<String> = setOf(STEPS_PERMISSION, DISTANCE_PERMISSION, EXERCISE_PERMISSION)

    fun getSdkStatus(): Int {
        return try {
            HealthConnectClient.getSdkStatus(context)
        } catch (e: Exception) {
            Log.e(TAG, "Error checking Health Connect SDK status", e)
            HealthConnectClient.SDK_UNAVAILABLE
        }
    }

    fun isAvailable(): Boolean = getSdkStatus() == HealthConnectClient.SDK_AVAILABLE

    fun isUpdateRequired(): Boolean = getSdkStatus() == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED

    private val healthConnectClient: HealthConnectClient? by lazy {
        if (isAvailable()) {
            try {
                HealthConnectClient.getOrCreate(context)
            } catch (e: Exception) {
                Log.e(TAG, "Error initializing HealthConnectClient", e)
                null
            }
        } else null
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

    suspend fun hasAllPermissions(): Boolean = getGrantedPermissions().containsAll(requiredPermissions)
    suspend fun hasStepsPermission(): Boolean = getGrantedPermissions().contains(STEPS_PERMISSION)
    suspend fun hasDistancePermission(): Boolean = getGrantedPermissions().contains(DISTANCE_PERMISSION)
    suspend fun hasExercisePermission(): Boolean = getGrantedPermissions().contains(EXERCISE_PERMISSION)
    suspend fun hasHeightPermission(): Boolean = getGrantedPermissions().contains(HEIGHT_PERMISSION)

    suspend fun readLatestHeightMeters(): Double? {
        val client = healthConnectClient ?: return null
        if (!hasHeightPermission()) return null
        return try {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = HeightRecord::class,
                    timeRangeFilter = TimeRangeFilter.before(Instant.now())
                )
            )
            response.records
                .maxByOrNull { it.time }
                ?.height
                ?.inMeters
                ?.takeIf { it in 0.9..2.5 }
        } catch (e: Exception) {
            Log.e(TAG, "Error reading HeightRecord", e)
            null
        }
    }

    suspend fun readRecentTotalsForCalibration(daysBack: Int = 30): Pair<Long, Double> {
        if (!hasAllPermissions()) return Pair(0L, 0.0)
        val now = Instant.now()
        val start = now.minus(daysBack.toLong().coerceAtLeast(1L), ChronoUnit.DAYS)
        val result = aggregateRange(start, now)
        return Pair(result.steps, result.distanceKm)
    }

    suspend fun hasAnyTrackingPermission(): Boolean {
        val granted = getGrantedPermissions()
        return granted.contains(STEPS_PERMISSION) || granted.contains(DISTANCE_PERMISSION)
    }

    suspend fun aggregateStatsResultSince(timestampMs: Long): HealthStatsResult {
        if (timestampMs <= 0L) {
            return HealthStatsResult(0L, 0.0, hadAnyPermission = false, errorMessage = "Invalid start timestamp")
        }
        val startTime = Instant.ofEpochMilli(timestampMs)
        var endTime = Instant.now()
        if (!startTime.isBefore(endTime)) endTime = startTime.plusMillis(1000)
        return aggregateRange(startTime, endTime)
    }

    suspend fun aggregateStatsSince(timestampMs: Long): Pair<Long, Double> {
        val result = aggregateStatsResultSince(timestampMs)
        return Pair(result.steps, result.distanceKm)
    }

    private suspend fun aggregateRange(startTime: Instant, endTime: Instant): HealthStatsResult {
        val client = healthConnectClient
            ?: return HealthStatsResult(
                0L, 0.0, hadAnyPermission = false,
                errorMessage = if (isUpdateRequired()) "Health Connect update required" else "Health Connect unavailable"
            )
        val granted = getGrantedPermissions()
        val canReadSteps = granted.contains(STEPS_PERMISSION)
        val canReadDistance = granted.contains(DISTANCE_PERMISSION)
        if (!canReadSteps && !canReadDistance) {
            return HealthStatsResult(0L, 0.0, hadAnyPermission = false, errorMessage = "Health Connect permissions missing")
        }

        val safeEnd = if (startTime.isBefore(endTime)) endTime else startTime.plusMillis(1000)
        val metrics = buildSet<AggregateMetric<*>> {
            if (canReadSteps) add(StepsRecord.COUNT_TOTAL)
            if (canReadDistance) add(DistanceRecord.DISTANCE_TOTAL)
        }
        return try {
            val response: AggregationResult = client.aggregate(
                AggregateRequest(metrics = metrics, timeRangeFilter = TimeRangeFilter.between(startTime, safeEnd))
            )
            val steps = if (canReadSteps) response[StepsRecord.COUNT_TOTAL] ?: 0L else 0L
            val distanceKm = if (canReadDistance) response[DistanceRecord.DISTANCE_TOTAL]?.inKilometers ?: 0.0 else 0.0
            HealthStatsResult(steps, distanceKm, hadAnyPermission = true)
        } catch (e: Exception) {
            Log.e(TAG, "Error aggregating Health Connect range", e)
            HealthStatsResult(0L, 0.0, hadAnyPermission = true, errorMessage = e.message)
        }
    }

    suspend fun readRecentWorkouts(
        daysBack: Int = 30,
        includeAllTypes: Boolean = false,
        strideLengthMeters: Float = 0.76f,
        runStrideLengthMeters: Float = 1.05f
    ): Result<List<HealthWorkoutSession>> {
        val client = healthConnectClient
            ?: return Result.failure(
                IllegalStateException(if (isUpdateRequired()) "Health Connect update required." else "Health Connect is unavailable on this device.")
            )
        if (!hasExercisePermission()) {
            return Result.failure(SecurityException("Exercise permission not granted."))
        }

        return try {
            val now = Instant.now()
            val start = now.minus(daysBack.toLong().coerceAtLeast(1L), ChronoUnit.DAYS)
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = ExerciseSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(start, now)
                )
            )
            val sessions = response.records
                .filter { includeAllTypes || it.exerciseType in WALK_RUN_TYPES }
                .sortedByDescending { it.startTime }
                .map { record ->
                    val stats = aggregateRange(record.startTime, record.endTime)
                    val label = exerciseTypeLabel(record.exerciseType)
                    val title = record.title?.takeIf { it.isNotBlank() } ?: label
                    val isRunning = record.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING ||
                        record.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL
                    val activeStride = if (isRunning) runStrideLengthMeters else strideLengthMeters
                    var steps = stats.steps
                    var distKm = stats.distanceKm
                    var estimated = false
                    if (steps == 0L && distKm > 0.0) {
                        steps = RouteFileParser.estimateSteps(distKm, activeStride)
                        estimated = true
                    } else if (distKm == 0.0 && steps > 0L) {
                        distKm = StepTrackingCoordinator.estimateDistanceKm(steps, activeStride)
                    }
                    HealthWorkoutSession(
                        sessionId = record.metadata.id,
                        title = title,
                        exerciseType = record.exerciseType,
                        exerciseLabel = label,
                        startTimeMs = record.startTime.toEpochMilli(),
                        endTimeMs = record.endTime.toEpochMilli(),
                        steps = steps,
                        distanceKm = distKm,
                        stepsEstimated = estimated
                    )
                }
            Result.success(sessions)
        } catch (e: Exception) {
            Log.e(TAG, "Error reading ExerciseSessionRecord list", e)
            Result.failure(e)
        }
    }

    fun createManageHealthConnectIntent(): Intent {
        return if (isAvailable() || isUpdateRequired()) {
            Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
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
