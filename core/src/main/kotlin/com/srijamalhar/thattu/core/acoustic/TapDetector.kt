package com.srijamalhar.thattu.core.acoustic

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Finds tap onsets in a stream of mono audio (samples in -1..1).
 *
 * Audio is split into short hops. A hop whose RMS rises [thresholdDb] above the running noise floor
 * starts a tap; the following [refractoryMs] are ignored so a tile's ring is not counted twice.
 * The noise floor adapts only while no tap is sounding.
 */
class TapDetector(
    private val sampleRate: Int,
    hopMs: Double = 2.0,
    private val thresholdDb: Double = 18.0,
    private val minRms: Double = 0.005,
    refractoryMs: Double = 150.0,
) {
    private val hop = (sampleRate * hopMs / 1000.0).toInt().coerceAtLeast(1)
    private val refractory = (sampleRate * refractoryMs / 1000.0).toLong()
    private val ratio = 10.0.pow(thresholdDb / 20.0)

    private val frame = FloatArray(hop)
    private var filled = 0
    private var frameStart = 0L
    private var noise = -1.0
    private var lastOnset = Long.MIN_VALUE / 2

    /** Current noise-floor estimate (RMS), or a negative value before the first hop. */
    val noiseFloor: Double get() = noise

    /** Feeds the next chunk; returns absolute sample indices of taps that start inside it. */
    fun process(chunk: FloatArray): List<Long> {
        val onsets = ArrayList<Long>(2)
        for (x in chunk) {
            frame[filled++] = x
            if (filled == hop) {
                analyseFrame()?.let { onsets += it }
                frameStart += hop
                filled = 0
            }
        }
        return onsets
    }

    /** Detects taps in a whole recording. Resets the detector first. */
    fun detect(samples: FloatArray): List<Long> {
        reset()
        return process(samples)
    }

    fun reset() {
        filled = 0
        frameStart = 0L
        noise = -1.0
        lastOnset = Long.MIN_VALUE / 2
    }

    private fun analyseFrame(): Long? {
        var sum = 0.0
        for (v in frame) sum += v.toDouble() * v
        val rms = sqrt(sum / hop)

        if (noise < 0) {
            noise = rms.coerceAtLeast(1e-6)
            return null
        }
        val threshold = maxOf(minRms, noise * ratio)
        if (rms > threshold) {
            if (frameStart - lastOnset < refractory) return null
            val onset = frameStart + firstSampleAbove(threshold)
            lastOnset = onset
            return onset
        }
        if (frameStart - lastOnset > refractory) {
            noise = if (rms < noise) 0.5 * noise + 0.5 * rms else 0.97 * noise + 0.03 * rms
            noise = noise.coerceAtLeast(1e-6)
        }
        return null
    }

    private fun firstSampleAbove(threshold: Double): Int {
        for (i in 0 until hop) if (abs(frame[i]) >= threshold) return i
        return 0
    }
}
