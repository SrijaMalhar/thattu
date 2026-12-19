package com.srijamalhar.thattu.core.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.hypot

class PondingTrackerTest {

    private val w = 200
    private val h = 160

    private fun floor(seed: Long = 9, brightness: Int = 0): GrayImage {
        val r = Random(seed)
        val img = GrayImage(w, h)
        for (y in 0 until h) for (x in 0 until w) {
            val grout = if (x % 50 == 0 || y % 50 == 0) -30 else 0
            img[x, y] = 175 + grout + brightness + (r.nextGaussian() * 3).toInt()
        }
        return img
    }

    /** A wet blob of radius [r] at (cx, cy): wet floor reads about 40 levels darker. */
    private fun withWater(base: GrayImage, cx: Double, cy: Double, r: Double): GrayImage {
        val img = GrayImage(w, h, base.pixels.copyOf())
        for (y in 0 until h) for (x in 0 until w) if (hypot(x - cx, y - cy) <= r) img[x, y] = img[x, y] - 40
        return img
    }

    @Test
    fun waterThatFlowsIntoTheDrainIsReported() {
        val dry = floor()
        val tracker = PondingTracker(dry, drainX = 170, drainY = 80)
        var last: PondingState? = null
        for (k in 0..30) {
            val cx = 60.0 + minOf(k, 20) * 5.0 // the water runs right, toward the drain
            last = tracker.update(withWater(floor(seed = 100L + k), cx, 80.0, 14.0))
        }
        val s = last!!
        assertEquals(PondingVerdict.REACHES_DRAIN, s.verdict)
        assertTrue("flow ${s.flowDeg}", s.flowDeg!! in 80.0..100.0)
    }

    @Test
    fun waterThatStopsShortOfTheDrainPonds() {
        val dry = floor()
        val tracker = PondingTracker(dry, drainX = 180, drainY = 140)
        var last: PondingState? = null
        for (k in 0..30) {
            val r = 6.0 + minOf(k, 12) * 2.0 // spreads, then holds
            last = tracker.update(withWater(floor(seed = 200L + k), 70.0, 60.0, r))
        }
        val s = last!!
        assertTrue(s.settled)
        assertEquals(PondingVerdict.PONDS_AWAY, s.verdict)
        assertFalse(s.reachesDrain)
        assertNotNull(s.gapToDrainPx)
        assertEquals(70.0, s.centroidX!!, 2.0)
        assertEquals(60.0, s.centroidY!!, 2.0)
    }

    @Test
    fun spreadingWaterIsNotJudgedYet() {
        val tracker = PondingTracker(floor(), drainX = 190, drainY = 150)
        var last: PondingState? = null
        for (k in 0..8) last = tracker.update(withWater(floor(seed = 300L + k), 60.0, 60.0, 6.0 + k * 3.0))
        assertEquals(PondingVerdict.SPREADING, last!!.verdict)
    }

    @Test
    fun aBrighterFrameIsNotMistakenForWater() {
        val tracker = PondingTracker(floor(), drainX = 100, drainY = 80)
        val s = tracker.update(floor(seed = 400, brightness = -15))
        assertEquals(0.0, s.wetFraction, 0.0)
        assertTrue("confidence ${s.measurementConfidence}", s.measurementConfidence < 0.6)
    }

    @Test
    fun aPuddleThatKeepsItsSizeWhileRunningIsStillFlowing() {
        val tracker = PondingTracker(floor(), drainX = 10, drainY = 150)
        var last: PondingState? = null
        for (k in 0..24) last = tracker.update(withWater(floor(seed = 300L + k), 40.0 + k * 5.0, 60.0, 12.0)) // runs right, away from the drain
        val s = last!!
        assertFalse("settled while still moving", s.settled)
        assertEquals(PondingVerdict.SPREADING, s.verdict)
    }
}
