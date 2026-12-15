package com.srijamalhar.thattu.core.slope

import kotlin.math.sqrt

/** A reading from the gravity or accelerometer sensor, in the phone's own axes (m/s²). */
data class Vec3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun div(k: Double) = Vec3(x / k, y / k, z / k)
    val norm: Double get() = sqrt(x * x + y * y + z * z)

    companion object {
        val ZERO = Vec3(0.0, 0.0, 0.0)

        fun mean(samples: List<Vec3>): Vec3 {
            require(samples.isNotEmpty()) { "need at least one sample" }
            return samples.fold(ZERO) { acc, v -> acc + v } / samples.size.toDouble()
        }
    }
}
