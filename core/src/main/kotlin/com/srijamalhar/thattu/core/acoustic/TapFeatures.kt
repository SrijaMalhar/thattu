package com.srijamalhar.thattu.core.acoustic

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Acoustic fingerprint of one tap.
 *
 * A tile bonded to its bed gives a short, bright click. A tile over a void rings lower and longer,
 * like a small drum, so hollow taps show a lower centroid, more low-band energy and a slower decay.
 */
data class TapFeatures(
    /** Largest absolute sample, 0..1. */
    val peak: Double,
    /** Power-weighted mean frequency between 100 Hz and 8 kHz. */
    val centroidHz: Double,
    /** Frequency of the strongest bin between 100 Hz and 8 kHz. */
    val peakHz: Double,
    /** Share of 100 Hz–8 kHz power that sits below 1 kHz. */
    val lowBandRatio: Double,
    /** Milliseconds for the envelope to fall 20 dB below its peak. */
    val decayMs: Double,
    /** Tap loudness over the background just before it, in dB. */
    val snrDb: Double,
    /** True when any sample hit full scale, which distorts the spectrum. */
    val clipped: Boolean,
)

object TapFeatureExtractor {

    private const val BAND_LO = 100.0
    private const val BAND_SPLIT = 1000.0
    private const val BAND_HI = 8000.0
    private const val SPECTRUM_MS = 50
    private const val ENVELOPE_HOP_MS = 1.0
    private const val DECAY_RATIO = 0.1 // -20 dB in amplitude

    /**
     * @param window audio around one tap.
     * @param onsetIndex where the tap starts inside [window]; samples before it are background.
     */
    fun extract(window: FloatArray, sampleRate: Int, onsetIndex: Int = 0): TapFeatures {
        require(onsetIndex in window.indices) { "onsetIndex must fall inside the window" }
        val tap = window.copyOfRange(onsetIndex, window.size)

        var peak = 0.0
        var clipped = false
        for (v in tap) {
            val a = abs(v.toDouble())
            if (a > peak) peak = a
            if (a >= 0.999) clipped = true
        }

        val spectrumLen = minOf(tap.size, sampleRate * SPECTRUM_MS / 1000)
        val spectrum = Spectrum.of(tap.copyOf(spectrumLen), sampleRate)
        val bandTotal = spectrum.bandPower(BAND_LO, BAND_HI)
        val low = spectrum.bandPower(BAND_LO, BAND_SPLIT)

        val envelope = envelope(tap, sampleRate)
        val decayMs = decayMs(envelope)
        val tapLevel = envelope.maxOrNull() ?: 0.0
        val background = if (onsetIndex > 0) rms(window, 0, onsetIndex) else 0.0
        val snrDb = if (background > 0 && tapLevel > 0) 20 * log10(tapLevel / background) else 60.0

        return TapFeatures(
            peak = peak,
            centroidHz = spectrum.centroidHz(BAND_LO, BAND_HI),
            peakHz = spectrum.peakHz(BAND_LO, BAND_HI),
            lowBandRatio = if (bandTotal > 0) low / bandTotal else 0.0,
            decayMs = decayMs,
            snrDb = snrDb,
            clipped = clipped,
        )
    }

    private fun envelope(tap: FloatArray, sampleRate: Int): DoubleArray {
        val hop = (sampleRate * ENVELOPE_HOP_MS / 1000).toInt().coerceAtLeast(1)
        val frames = tap.size / hop
        return DoubleArray(frames) { rms(tap, it * hop, it * hop + hop) }
    }

    private fun decayMs(envelope: DoubleArray): Double {
        if (envelope.isEmpty()) return 0.0
        var peakIdx = 0
        for (i in envelope.indices) if (envelope[i] > envelope[peakIdx]) peakIdx = i
        val floor = envelope[peakIdx] * DECAY_RATIO
        for (i in peakIdx + 1 until envelope.size) {
            if (envelope[i] < floor) return (i - peakIdx) * ENVELOPE_HOP_MS
        }
        return (envelope.size - peakIdx) * ENVELOPE_HOP_MS
    }

    private fun rms(x: FloatArray, from: Int, to: Int): Double {
        if (to <= from) return 0.0
        var s = 0.0
        for (i in from until to) s += x[i].toDouble() * x[i]
        return sqrt(s / (to - from))
    }
}
