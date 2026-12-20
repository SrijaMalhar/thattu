package com.srijamalhar.thattu.core.acoustic

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

enum class TapVerdict { SOLID, UNCERTAIN, HOLLOW, RETAKE }

/**
 * Result for one tap. Two confidences are kept apart on purpose:
 * [measurementConfidence] says whether the phone captured a clean tap at all,
 * [hollowProbability] says how strongly that tap sounds like a tile over a void.
 */
/** The three cues the baseline listens for. */
enum class TapCue { RING_TIME, LOW_BAND, CENTROID }

/**
 * Why a tap got its verdict, one cue at a time: the tap's value, the solid tile's value from
 * calibration, how many spreads apart they are ([z]), and how hard that cue [push]es the verdict.
 * A positive push leans towards hollow, a negative one towards solid. The pushes add up to the
 * score the verdict comes from, so the bars on screen are the decision, not a decoration.
 */
data class TapReason(
    val cue: TapCue,
    val value: Double,
    val reference: Double,
    val z: Double,
    val push: Double,
)

data class TapAssessment(
    val verdict: TapVerdict,
    val hollowProbability: Double,
    val measurementConfidence: Double,
)

/**
 * Calibration taken on a tile the user knows is solid. Each floor type rings differently,
 * so every new floor starts with a few reference taps.
 */
class SolidReference(taps: List<TapFeatures>) {
    init {
        require(taps.size >= MIN_TAPS) { "need at least $MIN_TAPS reference taps, got ${taps.size}" }
    }

    internal val logDecay = Stat.of(taps.map { ln(it.decayMs.coerceAtLeast(0.5)) }, minStd = 0.15)
    internal val lowRatio = Stat.of(taps.map { it.lowBandRatio }, minStd = 0.05)
    internal val logCentroid = Stat.of(taps.map { ln(it.centroidHz.coerceAtLeast(50.0)) }, minStd = 0.08)

    companion object {
        const val MIN_TAPS = 3
    }
}

internal data class Stat(val mean: Double, val std: Double) {
    fun z(x: Double) = (x - mean) / std

    companion object {
        fun of(xs: List<Double>, minStd: Double): Stat {
            val m = xs.average()
            val v = xs.sumOf { (it - m) * (it - m) } / xs.size
            return Stat(m, maxOf(sqrt(v), minStd))
        }
    }
}

/**
 * Explainable baseline scorer: how far a tap drifts from the solid reference towards "longer, lower ring".
 * The trained on-device model replaces the weights here; the interface stays the same.
 */
class HollowScorer(
    private val reference: SolidReference,
    private val hollowAbove: Double = 0.7,
    private val solidBelow: Double = 0.3,
    private val minMeasurementConfidence: Double = 0.4,
) {
    /** Each cue's contribution to the verdict, largest push first. */
    fun explain(tap: TapFeatures): List<TapReason> {
        val zDecay = reference.logDecay.z(ln(tap.decayMs.coerceAtLeast(0.5)))
        val zLow = reference.lowRatio.z(tap.lowBandRatio)
        val zCentroid = reference.logCentroid.z(ln(tap.centroidHz.coerceAtLeast(50.0)))
        return listOf(
            TapReason(TapCue.RING_TIME, tap.decayMs, exp(reference.logDecay.mean), zDecay, W_DECAY * zDecay),
            TapReason(TapCue.LOW_BAND, tap.lowBandRatio, reference.lowRatio.mean, zLow, W_LOW * zLow),
            TapReason(TapCue.CENTROID, tap.centroidHz, exp(reference.logCentroid.mean), zCentroid, -W_CENTROID * zCentroid),
        ).sortedByDescending { kotlin.math.abs(it.push) }
    }

    fun assess(tap: TapFeatures): TapAssessment {
        val evidence = explain(tap).sumOf { it.push }
        val probability = sigmoid(0.8 * (evidence - 3.0))
        val measurement = measurementConfidence(tap)

        val verdict = when {
            measurement < minMeasurementConfidence -> TapVerdict.RETAKE
            probability >= hollowAbove -> TapVerdict.HOLLOW
            probability <= solidBelow -> TapVerdict.SOLID
            else -> TapVerdict.UNCERTAIN
        }
        return TapAssessment(verdict, probability, measurement)
    }

    companion object {
        private const val W_DECAY = 0.9
        private const val W_LOW = 0.7
        private const val W_CENTROID = 0.6

        /** 1.0 for a loud, unclipped tap; falls with background noise and clipping. */
        fun measurementConfidence(tap: TapFeatures): Double {
            val snr = ((tap.snrDb - 10.0) / 20.0).coerceIn(0.0, 1.0)
            val level = if (tap.peak < 0.02) 0.5 else 1.0
            val clip = if (tap.clipped) 0.6 else 1.0
            return (0.2 + 0.8 * snr) * level * clip
        }

        private fun sigmoid(x: Double) = 1.0 / (1.0 + exp(-x))
    }
}
