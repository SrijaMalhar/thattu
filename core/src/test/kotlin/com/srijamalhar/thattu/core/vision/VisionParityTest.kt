package com.srijamalhar.thattu.core.vision

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.hypot

/**
 * Fixed scenes with no random numbers, so the web demo (docs/demo/vision.js) can rebuild them pixel for
 * pixel and check that it measures exactly what the app measures. Keep the formulas in step with parityWall
 * and parityFloor there.
 */
class VisionParityTest {

    private fun wall(w: Int, h: Int, x0: Double, y0: Double, x1: Double, y1: Double, width: Double): GrayImage {
        val img = GrayImage(w, h)
        val len = hypot(x1 - x0, y1 - y0)
        for (y in 0 until h) for (x in 0 until w) {
            var v = 190 + (x * 7 + y * 13) % 9 - 4 + x / 40
            val t = (((x - x0) * (x1 - x0) + (y - y0) * (y1 - y0)) / (len * len)).coerceIn(0.0, 1.0)
            if (hypot(x - (x0 + t * (x1 - x0)), y - (y0 + t * (y1 - y0))) <= width / 2) v = 70
            img[x, y] = v
        }
        return img
    }

    private fun floor(w: Int, h: Int, frame: Int, cx: Double, cy: Double, r: Double): GrayImage {
        val img = GrayImage(w, h)
        for (y in 0 until h) for (x in 0 until w) {
            var v = 175 + (if (x % 50 == 0 || y % 50 == 0) -30 else 0) + (x * 5 + y * 3 + frame * 11) % 7 - 3
            if (r > 0 && hypot(x - cx, y - cy) <= r) v -= 40
            img[x, y] = v
        }
        return img
    }

    @Test
    fun crackMeasurementMatchesTheWebDemo() {
        val crack = CrackMeter.segment(wall(160, 120, 20.0, 60.0, 140.0, 75.0, 5.0))!!
        val m = CrackMeter.measure(crack, mmPerPixel = 0.25)
        assertEquals(636, m.crackPixels)
        assertEquals(1.2800571565843264, m.maxWidthMm, 1e-12)
        assertEquals(1.2800571565843264, m.meanWidthMm, 1e-12)
        assertEquals(32.33335801548343, m.lengthMm, 1e-12)
        assertEquals(1.0, m.measurementConfidence, 0.0)
        assertEquals(CrackCategory.SLIGHT, m.category)
    }

    @Test
    fun pondingMatchesTheWebDemo() {
        val run = PondingTracker(floor(200, 160, 0, 0.0, 0.0, 0.0), drainX = 170, drainY = 80)
        val runs = (1..20).map { k -> run.update(floor(200, 160, k, 60.0 + minOf(k, 16) * 6.0, 80.0, 14.0)) }
        assertEquals(0.01915625, runs[0].wetFraction, 1e-12)
        assertEquals(PondingVerdict.SPREADING, runs[12].verdict)
        assertEquals(18.0, runs[12].gapToDrainPx!!, 1e-12)
        assertEquals(PondingVerdict.REACHES_DRAIN, runs[13].verdict)
        assertEquals(90.0, runs.last().flowDeg!!, 1e-12)

        val pool = PondingTracker(floor(200, 160, 0, 0.0, 0.0, 0.0), drainX = 170, drainY = 130)
        val pools = (1..24).map { k -> pool.update(floor(200, 160, k, 60.0, 50.0, 6.0 + minOf(k, 8) * 2.0)) }
        assertEquals(0.88, pools[0].measurementConfidence, 1e-12)
        assertEquals(19, pools.indexOfFirst { it.settled } + 1)
        assertEquals(PondingVerdict.PONDS_AWAY, pools.last().verdict)
        assertEquals(0.04740625, pools.last().wetFraction, 1e-12)
        assertEquals(114.20157617125956, pools.last().gapToDrainPx!!, 1e-12)
    }
}
