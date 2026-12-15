package com.srijamalhar.thattu.core.slope

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Slope of the surface under a phone lying screen-up.
 *
 * Directions are in the phone's frame: 0° points to the top edge, 90° to the right edge.
 */
data class SlopeReading(
    /** Angle of the surface from level, in degrees. */
    val tiltDeg: Double,
    /** Fall along the steepest direction, in millimetres per metre. */
    val fallMmPerM: Double,
    /** Direction water would run, in degrees clockwise from the phone's top edge. */
    val downhillDeg: Double,
    /** 0..1: how steady the phone was while sampling. */
    val stability: Double,
) {
    /** Fall in millimetres per metre along [bearingDeg]; positive means that way is downhill. */
    fun fallToward(bearingDeg: Double): Double =
        fallMmPerM * kotlin.math.cos(Math.toRadians(downhillDeg - bearingDeg))
}

object SlopeEstimator {

    private const val G = 9.80665

    /**
     * Slope from gravity-sensor samples taken while the phone rests on the floor.
     * Android reports the reaction to gravity, so a level phone reads (0, 0, +g).
     */
    fun fromGravity(samples: List<Vec3>): SlopeReading = reading(Vec3.mean(samples), stability(samples))

    /**
     * Slope from two readings at the same spot, the second with the phone turned 180° flat on the floor.
     * Turning flips the true tilt but not the sensor's own offset, so the difference cancels the offset.
     */
    fun fromReversal(first: List<Vec3>, turned: List<Vec3>): SlopeReading {
        val a = Vec3.mean(first)
        val b = Vec3.mean(turned)
        val corrected = Vec3((a.x - b.x) / 2.0, (a.y - b.y) / 2.0, (a.z + b.z) / 2.0)
        return reading(corrected, minOf(stability(first), stability(turned)))
    }

    private fun reading(r: Vec3, stability: Double): SlopeReading {
        val inPlane = sqrt(r.x * r.x + r.y * r.y)
        val tilt = Math.toDegrees(atan2(inPlane, r.z))
        val fall = if (r.z > 0) inPlane / r.z * 1000.0 else Double.POSITIVE_INFINITY
        val downhill = if (inPlane == 0.0) 0.0 else (Math.toDegrees(atan2(-r.x, -r.y)) + 360.0) % 360.0
        return SlopeReading(tilt, fall, downhill, stability)
    }

    /** Falls from 1 towards 0 as the samples wobble or the phone is being moved. */
    private fun stability(samples: List<Vec3>): Double {
        if (samples.size < 2) return 0.5
        val mean = Vec3.mean(samples)
        val spread = sqrt(samples.sumOf { (it - mean).let { d -> d.x * d.x + d.y * d.y } } / samples.size)
        val spreadDeg = Math.toDegrees(spread / G)
        val moving = abs(mean.norm - G) > 0.3
        val steady = (1.0 - spreadDeg / 0.5).coerceIn(0.0, 1.0)
        return if (moving) steady * 0.3 else steady
    }
}
