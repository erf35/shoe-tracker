package com.example.shoetracker.data.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrideEstimatorTest {

    @Test
    fun `height formulas estimate reasonable walk and run strides`() {
        assertEquals(0.7452f, StrideEstimator.estimateWalkStrideFromHeight(1.80), 0.001f)
        assertEquals(1.17f, StrideEstimator.estimateRunStrideFromHeight(1.80), 0.001f)
        // Clamping extremes
        assertEquals(0.45f, StrideEstimator.estimateWalkStrideFromHeight(0.50), 0.001f)
        assertEquals(1.80f, StrideEstimator.estimateRunStrideFromHeight(3.20), 0.001f)
    }

    @Test
    fun `computeMeasuredStride validates thresholds and biomechanical bounds`() {
        assertEquals(0.80f, StrideEstimator.computeMeasuredStride(1000L, 0.80)!!, 0.001f)
        assertNull(StrideEstimator.computeMeasuredStride(100L, 0.08)) // too few steps
        assertNull(StrideEstimator.computeMeasuredStride(500L, 0.05)) // too short distance
        assertNull(StrideEstimator.computeMeasuredStride(1000L, 3.0)) // implausible > max
        assertNull(StrideEstimator.computeMeasuredStride(1000L, 0.1)) // implausible < min
    }

    @Test
    fun `selectBestCalibration follows 4-tier priority order`() {
        // Tier 1: Health Connect workouts beat everything else
        val tier1 = StrideEstimator.selectBestCalibration(
            walkWorkoutTotals = Pair(2000L, 1.56), // 0.78m
            runWorkoutTotals = Pair(5000L, 5.50), // 1.10m
            overall30dTotals = Pair(10000L, 7.0),
            heightMeters = 1.75,
            localLedgerTotals = Pair(5000L, 4.0)
        )
        assertNotNull(tier1)
        assertEquals(0.78f, tier1!!.walkStrideMeters, 0.001f)
        assertEquals(1.10f, tier1.runStrideMeters!!, 0.001f)
        assertTrue(tier1.sourceLabel.contains("workouts"))

        // Tier 2: Health Connect 30d overall totals
        val tier2 = StrideEstimator.selectBestCalibration(
            walkWorkoutTotals = null,
            runWorkoutTotals = null,
            overall30dTotals = Pair(10000L, 7.5), // 0.75m
            heightMeters = 1.85,
            localLedgerTotals = Pair(5000L, 4.0)
        )
        assertNotNull(tier2)
        assertEquals(0.75f, tier2!!.walkStrideMeters, 0.001f)
        assertTrue(tier2.sourceLabel.contains("30d"))

        // Tier 3: Health Connect height
        val tier3 = StrideEstimator.selectBestCalibration(
            walkWorkoutTotals = null,
            runWorkoutTotals = null,
            overall30dTotals = null,
            heightMeters = 1.80,
            localLedgerTotals = Pair(5000L, 4.0)
        )
        assertNotNull(tier3)
        assertEquals(0.7452f, tier3!!.walkStrideMeters, 0.001f)
        assertTrue(tier3.sourceLabel.contains("180 cm"))

        // Tier 4: Local shoe ledger fallback
        val tier4 = StrideEstimator.selectBestCalibration(
            walkWorkoutTotals = null,
            runWorkoutTotals = null,
            overall30dTotals = null,
            heightMeters = null,
            localLedgerTotals = Pair(5000L, 4.0) // 0.80m
        )
        assertNotNull(tier4)
        assertEquals(0.80f, tier4!!.walkStrideMeters, 0.001f)
        assertTrue(tier4.sourceLabel.contains("Shoe history"))

        // Nothing available
        assertNull(StrideEstimator.selectBestCalibration(null, null, null, null, null))
    }

    @Test
    fun `computeFromKnownFlatRoute computes walk and run strides and rejects invalid inputs`() {
        val walk = StrideEstimator.computeFromKnownFlatRoute(
            distanceMeters = 400.0,
            steps = 500L,
            isRunning = false,
            routeLabel = "Park Loop"
        ).getOrThrow()
        assertEquals(0.80f, walk.strideMeters, 0.001f)
        assertEquals(1.104f, walk.pairedOtherStrideMeters, 0.01f)
        assertTrue(walk.sourceLabel.contains("Park Loop"))
        assertTrue(walk.sourceLabel.contains("400m"))

        val run = StrideEstimator.computeFromKnownFlatRoute(
            distanceMeters = 1000.0,
            steps = 900L,
            isRunning = true
        ).getOrThrow()
        assertEquals(1.111f, run.strideMeters, 0.002f)
        assertTrue(run.sourceLabel.contains("Flat test"))

        // Reject too short, too few steps, and implausible ratios
        assertTrue(StrideEstimator.computeFromKnownFlatRoute(10.0, 20L, false).isFailure)
        assertTrue(StrideEstimator.computeFromKnownFlatRoute(400.0, 10L, false).isFailure)
        assertTrue(StrideEstimator.computeFromKnownFlatRoute(1000.0, 100L, false).isFailure)
    }
}
