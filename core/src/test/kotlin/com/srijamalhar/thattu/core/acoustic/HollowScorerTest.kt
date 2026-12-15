package com.srijamalhar.thattu.core.acoustic

import com.srijamalhar.thattu.core.acoustic.SyntheticTaps.RATE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HollowScorerTest {

    private fun features(tap: FloatArray, noise: Double = 0.002, seed: Long = 1): TapFeatures {
        val pre = RATE / 100
        val window = SyntheticTaps.noise(pre + tap.size, noise, seed)
        for (i in tap.indices) window[pre + i] += tap[i]
        return TapFeatureExtractor.extract(window, RATE, pre)
    }

    private val reference = SolidReference(
        listOf(0.45, 0.5, 0.55, 0.6).mapIndexed { i, a -> features(SyntheticTaps.solid(amp = a), seed = i.toLong()) },
    )
    private val scorer = HollowScorer(reference)

    @Test
    fun solidTapScoresSolid() {
        val a = scorer.assess(features(SyntheticTaps.solid(amp = 0.4), seed = 42))
        assertEquals(TapVerdict.SOLID, a.verdict)
        assertTrue("p=${a.hollowProbability}", a.hollowProbability < 0.3)
    }

    @Test
    fun hollowTapScoresHollow() {
        val a = scorer.assess(features(SyntheticTaps.hollow(amp = 0.4), seed = 43))
        assertEquals(TapVerdict.HOLLOW, a.verdict)
        assertTrue("p=${a.hollowProbability}", a.hollowProbability > 0.9)
    }

    @Test
    fun tapLostInNoiseAsksForRetake() {
        val a = scorer.assess(features(SyntheticTaps.hollow(amp = 0.01), noise = 0.01, seed = 44))
        assertEquals(TapVerdict.RETAKE, a.verdict)
    }

    @Test
    fun cleanTapHasHighMeasurementConfidence() {
        val a = scorer.assess(features(SyntheticTaps.hollow(amp = 0.4), seed = 45))
        assertTrue("m=${a.measurementConfidence}", a.measurementConfidence > 0.9)
    }

    @Test(expected = IllegalArgumentException::class)
    fun referenceNeedsEnoughTaps() {
        SolidReference(listOf(features(SyntheticTaps.solid())))
    }
}
