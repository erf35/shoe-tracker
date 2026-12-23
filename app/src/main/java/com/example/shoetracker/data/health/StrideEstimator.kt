package com.example.shoetracker.data.health

import android.content.Context
import androidx.health.connect.client.records.ExerciseSessionRecord
import com.example.shoetracker.data.local.LocalDataManager
import kotlin.math.roundToInt

data class StrideCalibrationResult(
    val walkStrideMeters: Float,
    val runStrideMeters: Float?,
    val sourceLabel: String
)

data class KnownRouteStrideEstimate(
    val strideMeters: Float,
    val pairedOtherStrideMeters: Float,
    val isRunning: Boolean,
    val sourceLabel: String
)

/**
 * Automatically calibrates walking and running stride length using a 4-tier hierarchy:
 * 1. Measured Health Connect walking/running workouts (Distance / Steps)
 * 2. Measured Health Connect 30-day totals (Distance / Steps)
 * 3. Health Connect HeightRecord (anthropometric ratios)
 * 4. Accumulated local shoe ledger totals (Distance / Steps)
 */
class StrideEstimator(private val context: Context) {

    private val healthConnectManager = HealthConnectManager(context)
    private val localDataManager = LocalDataManager(context)

    companion object {
        const val WALK_HEIGHT_FACTOR = 0.414
        const val RUN_HEIGHT_FACTOR = 0.65
        private const val WALK_TO_RUN_RATIO = 1.38f

        fun estimateWalkStrideFromHeight(heightMeters: Double): Float {
            return (heightMeters * WALK_HEIGHT_FACTOR).toFloat().coerceIn(0.45f, 1.20f)
        }

        fun estimateRunStrideFromHeight(heightMeters: Double): Float {
            return (heightMeters * RUN_HEIGHT_FACTOR).toFloat().coerceIn(0.65f, 1.80f)
        }

        fun computeMeasuredStride(
            steps: Long,
            distanceKm: Double,
            minSteps: Long = 200L,
            minDistanceKm: Double = 0.1,
            minStride: Float = 0.45f,
            maxStride: Float = 1.60f
        ): Float? {
            if (steps < minSteps || distanceKm < minDistanceKm) return null
            val stride = ((distanceKm * 1000.0) / steps.toDouble()).toFloat()
            return if (stride in minStride..maxStride) stride else null
        }

        fun computeFromKnownFlatRoute(
            distanceMeters: Double,
            steps: Long,
            isRunning: Boolean,
            routeLabel: String? = null
        ): Result<KnownRouteStrideEstimate> {
            if (distanceMeters < 20.0) {
                return Result.failure(IllegalArgumentException("Distance must be at least 20 meters."))
            }
            if (steps < 20L) {
                return Result.failure(IllegalArgumentException("Steps must be at least 20."))
            }
            val stride = (distanceMeters / steps.toDouble()).toFloat()
            val minStride = if (isRunning) 0.60f else 0.40f
            val maxStride = if (isRunning) 1.90f else 1.35f
            if (stride !in minStride..maxStride) {
                val formatted = String.format(java.util.Locale.US, "%.2f", stride)
                val kind = if (isRunning) "running" else "walking"
                return Result.failure(
                    IllegalArgumentException("Computed $kind stride ($formatted m) looks unrealistic. Check distance units and step count.")
                )
            }
            val paired = if (isRunning) {
                (stride / WALK_TO_RUN_RATIO).coerceIn(0.45f, 1.20f)
            } else {
                (stride * WALK_TO_RUN_RATIO).coerceIn(0.65f, 1.80f)
            }
            val distInt = distanceMeters.roundToInt()
            val cleanLabel = routeLabel?.trim()?.takeIf { it.isNotBlank() }
            val source = if (cleanLabel != null) {
                "Flat route • $cleanLabel (${distInt}m / $steps steps)"
            } else {
                "Flat test (${distInt}m / $steps steps)"
            }
            return Result.success(KnownRouteStrideEstimate(stride, paired, isRunning, source))
        }

        fun selectBestCalibration(
            walkWorkoutTotals: Pair<Long, Double>?,
            runWorkoutTotals: Pair<Long, Double>?,
            overall30dTotals: Pair<Long, Double>?,
            heightMeters: Double?,
            localLedgerTotals: Pair<Long, Double>?
        ): StrideCalibrationResult? {
            val heightWalk = heightMeters?.takeIf { it in 0.9..2.5 }?.let(::estimateWalkStrideFromHeight)
            val heightRun = heightMeters?.takeIf { it in 0.9..2.5 }?.let(::estimateRunStrideFromHeight)

            // Tier 1: Measured Health Connect walk / run workouts
            val measuredWalk = walkWorkoutTotals?.let { computeMeasuredStride(it.first, it.second, minStride = 0.45f, maxStride = 1.20f) }
            val measuredRun = runWorkoutTotals?.let { computeMeasuredStride(it.first, it.second, minStride = 0.65f, maxStride = 1.80f) }
            if (measuredWalk != null || measuredRun != null) {
                val walk = measuredWalk ?: heightWalk ?: ((measuredRun!! / WALK_TO_RUN_RATIO).coerceIn(0.45f, 1.20f))
                val run = measuredRun ?: heightRun ?: ((walk * WALK_TO_RUN_RATIO).coerceIn(0.65f, 1.80f))
                return StrideCalibrationResult(walk, run, "Auto • Health Connect workouts")
            }

            // Tier 2: Measured Health Connect 30-day overall totals
            val overallStride = overall30dTotals?.let { computeMeasuredStride(it.first, it.second, minStride = 0.45f, maxStride = 1.35f) }
            if (overallStride != null) {
                val run = heightRun ?: (overallStride * WALK_TO_RUN_RATIO).coerceIn(0.65f, 1.80f)
                return StrideCalibrationResult(overallStride, run, "Auto • Health Connect 30d")
            }

            // Tier 3: Health Connect HeightRecord
            if (heightMeters != null && heightWalk != null && heightRun != null) {
                val cm = (heightMeters * 100.0).roundToInt()
                return StrideCalibrationResult(heightWalk, heightRun, "Auto • Health Connect height ($cm cm)")
            }

            // Tier 4: Accumulated local shoe ledger
            val localStride = localLedgerTotals?.let { computeMeasuredStride(it.first, it.second, minStride = 0.45f, maxStride = 1.35f) }
            if (localStride != null) {
                val run = (localStride * WALK_TO_RUN_RATIO).coerceIn(0.65f, 1.80f)
                return StrideCalibrationResult(localStride, run, "Auto • Shoe history")
            }

            return null
        }
    }

    suspend fun calibrate(): StrideCalibrationResult? {
        var walkWorkoutTotals: Pair<Long, Double>? = null
        var runWorkoutTotals: Pair<Long, Double>? = null

        if (healthConnectManager.hasExercisePermission() && healthConnectManager.hasAllPermissions()) {
            val sessions = healthConnectManager.readRecentWorkouts(daysBack = 90, includeAllTypes = false).getOrNull()
            if (!sessions.isNullOrEmpty()) {
                val measured = sessions.filter { !it.stepsEstimated && it.steps > 0L && it.distanceKm > 0.0 }
                val walks = measured.filter {
                    it.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_WALKING ||
                        it.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_HIKING
                }
                val runs = measured.filter {
                    it.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING ||
                        it.exerciseType == ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL
                }
                if (walks.isNotEmpty()) {
                    walkWorkoutTotals = Pair(walks.sumOf { it.steps }, walks.sumOf { it.distanceKm })
                }
                if (runs.isNotEmpty()) {
                    runWorkoutTotals = Pair(runs.sumOf { it.steps }, runs.sumOf { it.distanceKm })
                }
            }
        }

        val overall30d = if (healthConnectManager.hasAllPermissions()) {
            healthConnectManager.readRecentTotalsForCalibration(daysBack = 30)
        } else null

        val heightMeters = healthConnectManager.readLatestHeightMeters()

        val shoes = localDataManager.getShoesLedger()
        val localTotals = if (shoes.isNotEmpty()) {
            Pair(shoes.sumOf { it.totalSteps }, shoes.sumOf { it.totalDistance })
        } else null

        return selectBestCalibration(
            walkWorkoutTotals = walkWorkoutTotals,
            runWorkoutTotals = runWorkoutTotals,
            overall30dTotals = overall30d,
            heightMeters = heightMeters,
            localLedgerTotals = localTotals
        )
    }
}
