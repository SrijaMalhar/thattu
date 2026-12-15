package com.srijamalhar.thattu.core.slope

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

class SlopeEstimatorTest {

    private val g = 9.80665

    /** Gravity reading for a floor that falls [deg] towards [bearingDeg] in the phone's frame. */
    private fun tilted(deg: Double, bearingDeg: Double): Vec3 {
        val t = Math.toRadians(deg)
        val b = Math.toRadians(bearingDeg)
        return Vec3(-g * sin(t) * sin(b), -g * sin(t) * cos(b), g * cos(t))
    }

    private fun samples(v: Vec3, n: Int = 50, jitter: Double = 0.0, seed: Long = 3): List<Vec3> {
        val r = Random(seed)
        return List(n) { Vec3(v.x + r.nextGaussian() * jitter, v.y + r.nextGaussian() * jitter, v.z) }
    }

    @Test
    fun levelFloorReadsZero() {
        val s = SlopeEstimator.fromGravity(samples(Vec3(0.0, 0.0, g)))
        assertEquals(0.0, s.tiltDeg, 1e-9)
        assertEquals(0.0, s.fallMmPerM, 1e-9)
    }

    @Test
    fun oneDegreeTowardTopEdge() {
        val s = SlopeEstimator.fromGravity(samples(tilted(1.0, 0.0)))
        assertEquals(1.0, s.tiltDeg, 1e-6)
        assertEquals(tan(Math.toRadians(1.0)) * 1000, s.fallMmPerM, 1e-6)
        assertEquals(0.0, s.downhillDeg, 1e-6)
    }

    @Test
    fun downhillDirectionFollowsTheFall() {
        assertEquals(90.0, SlopeEstimator.fromGravity(samples(tilted(0.8, 90.0))).downhillDeg, 1e-6)
        assertEquals(225.0, SlopeEstimator.fromGravity(samples(tilted(0.8, 225.0))).downhillDeg, 1e-6)
    }

    @Test
    fun reversalCancelsSensorOffset() {
        val truth = tilted(0.5, 0.0)
        val bias = Vec3(0.05, -0.03, 0.0)
        val first = samples(truth + bias)
        val turned = samples(Vec3(-truth.x, -truth.y, truth.z) + bias)
        val naive = SlopeEstimator.fromGravity(first)
        val corrected = SlopeEstimator.fromReversal(first, turned)
        assertEquals(0.5, corrected.tiltDeg, 1e-6)
        assertTrue("naive reading should be off", kotlin.math.abs(naive.tiltDeg - 0.5) > 0.1)
    }

    @Test
    fun fallTowardBearingUsesTheGradient() {
        val s = SlopeEstimator.fromGravity(samples(tilted(1.0, 0.0)))
        assertEquals(s.fallMmPerM, s.fallToward(0.0), 1e-9)
        assertEquals(-s.fallMmPerM, s.fallToward(180.0), 1e-9)
        assertEquals(0.0, s.fallToward(90.0), 1e-9)
    }

    @Test
    fun shakyPhoneIsLessStable() {
        val steady = SlopeEstimator.fromGravity(samples(tilted(1.0, 0.0)))
        val shaky = SlopeEstimator.fromGravity(samples(tilted(1.0, 0.0), jitter = 0.08))
        assertTrue("steady ${steady.stability} shaky ${shaky.stability}", steady.stability > shaky.stability + 0.3)
    }
}
