package com.srijamalhar.thattu.core.acoustic

import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Deterministic stand-ins for real tap recordings, used only by tests. */
object SyntheticTaps {
    const val RATE = 48_000

    /** A short, bright click: what a well-bonded tile sounds like. */
    fun solid(amp: Double = 0.5, lengthMs: Int = 80): FloatArray =
        ring(amp, lengthMs, listOf(2800.0 to 1.0, 4600.0 to 0.6), tauMs = 2.5)

    /** A lower, longer drum-like ring: a tile over a void. */
    fun hollow(amp: Double = 0.5, lengthMs: Int = 80): FloatArray =
        ring(amp, lengthMs, listOf(650.0 to 1.0, 1300.0 to 0.5, 3000.0 to 0.15), tauMs = 16.0)

    fun ring(amp: Double, lengthMs: Int, modes: List<Pair<Double, Double>>, tauMs: Double): FloatArray {
        val n = RATE * lengthMs / 1000
        val tau = tauMs / 1000.0
        return FloatArray(n) { i ->
            val t = i.toDouble() / RATE
            var v = 0.0
            for ((hz, w) in modes) v += w * sin(2 * PI * hz * t)
            (amp * v / modes.sumOf { it.second } * exp(-t / tau)).toFloat()
        }
    }

    fun noise(n: Int, level: Double = 0.002, seed: Long = 7): FloatArray {
        val r = Random(seed)
        return FloatArray(n) { (r.nextGaussian() * level).toFloat() }
    }

    /** Places [taps] at the given millisecond offsets on top of background noise. */
    fun recording(totalMs: Int, taps: List<Pair<Int, FloatArray>>, noiseLevel: Double = 0.002): FloatArray {
        val out = noise(RATE * totalMs / 1000, noiseLevel)
        for ((atMs, tap) in taps) {
            val start = RATE * atMs / 1000
            for (i in tap.indices) if (start + i < out.size) out[start + i] += tap[i]
        }
        return out
    }
}
