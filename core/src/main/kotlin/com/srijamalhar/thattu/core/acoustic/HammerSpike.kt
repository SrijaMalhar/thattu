package com.srijamalhar.thattu.core.acoustic

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * The Haptic Hammer spike (spec item E1): can the phone's own vibration motor replace a human coin tap?
 *
 * Lay the phone face-down on a tile, fire identical pulses, and record the response with the same
 * feature extractor the tap test uses. Do it on a tile known to be solid and one known to be hollow.
 * The idea ships only if the two groups separate clearly: Cohen's d above 1 on ring time or centroid.
 * Otherwise the honest result is "not separable on this phone", and the spike says so.
 */
object HammerSpike {
    const val MIN_PULSES = 5
    const val CLEAR_D = 1.0

    enum class Outcome { NEED_MORE, SEPARABLE, NOT_SEPARABLE }

    data class CueSeparation(val cue: TapCue, val d: Double)

    data class Result(val solid: Int, val hollow: Int, val cues: List<CueSeparation>, val outcome: Outcome) {
        val best: CueSeparation? get() = cues.maxByOrNull { abs(it.d) }
    }

    /** Cohen's d with a pooled standard deviation. 0 when either group has no spread to compare. */
    fun cohensD(a: List<Double>, b: List<Double>): Double {
        if (a.size < 2 || b.size < 2) return 0.0
        val ma = a.average()
        val mb = b.average()
        val va = a.sumOf { (it - ma) * (it - ma) } / (a.size - 1)
        val vb = b.sumOf { (it - mb) * (it - mb) } / (b.size - 1)
        val pooled = sqrt(((a.size - 1) * va + (b.size - 1) * vb) / (a.size + b.size - 2))
        return if (pooled == 0.0) 0.0 else (mb - ma) / pooled
    }

    /**
     * Compares pulses recorded on the solid and the hollow tile. Ring time and centroid are compared on a
     * log scale, as the scorer does. Only those two decide the outcome, as the spec's gate says; the
     * low-band share is reported for context.
     */
    fun evaluate(solid: List<TapFeatures>, hollow: List<TapFeatures>): Result {
        val cues = listOf(
            CueSeparation(TapCue.RING_TIME, cohensD(solid.map { ln(it.decayMs.coerceAtLeast(0.5)) }, hollow.map { ln(it.decayMs.coerceAtLeast(0.5)) })),
            CueSeparation(TapCue.CENTROID, cohensD(solid.map { ln(it.centroidHz.coerceAtLeast(50.0)) }, hollow.map { ln(it.centroidHz.coerceAtLeast(50.0)) })),
            CueSeparation(TapCue.LOW_BAND, cohensD(solid.map { it.lowBandRatio }, hollow.map { it.lowBandRatio })),
        )
        val outcome = when {
            solid.size < MIN_PULSES || hollow.size < MIN_PULSES -> Outcome.NEED_MORE
            cues.filter { it.cue != TapCue.LOW_BAND }.any { abs(it.d) > CLEAR_D } -> Outcome.SEPARABLE
            else -> Outcome.NOT_SEPARABLE
        }
        return Result(solid.size, hollow.size, cues, outcome)
    }
}
