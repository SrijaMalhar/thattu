package com.srijamalhar.thattu.core.acoustic

import com.srijamalhar.thattu.core.acoustic.SyntheticTaps.RATE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HammerSpikeTest {

    private fun features(tap: FloatArray, seed: Long): TapFeatures {
        val pre = RATE / 100
        val window = SyntheticTaps.noise(pre + tap.size, 0.002, seed)
        for (i in tap.indices) window[pre + i] += tap[i]
        return TapFeatureExtractor.extract(window, RATE, pre)
    }

    @Test
    fun cohensDMatchesAHandWorkedExample() {
        // means 2 and 4, both sample SDs 1, so d = 2.
        assertEquals(2.0, HammerSpike.cohensD(listOf(1.0, 2.0, 3.0), listOf(3.0, 4.0, 5.0)), 1e-12)
        assertEquals(0.0, HammerSpike.cohensD(listOf(1.0), listOf(2.0, 3.0)), 0.0)
        assertEquals(0.0, HammerSpike.cohensD(listOf(1.0, 1.0), listOf(1.0, 1.0)), 0.0)
    }

    @Test
    fun clearlyDifferentTilesAreSeparable() {
        val solid = (0 until 8).map { features(SyntheticTaps.solid(amp = 0.4 + it * 0.02), 100L + it) }
        val hollow = (0 until 8).map { features(SyntheticTaps.hollow(amp = 0.4 + it * 0.02), 200L + it) }
        val r = HammerSpike.evaluate(solid, hollow)
        assertEquals(HammerSpike.Outcome.SEPARABLE, r.outcome)
        assertTrue("hollow should ring longer: ${r.cues}", r.cues.first { it.cue == TapCue.RING_TIME }.d > 1.0)
    }

    @Test
    fun theSameTileTwiceIsNotSeparable() {
        // One series of pulses on one tile, split alternately into two groups.
        val all = (0 until 16).map { features(SyntheticTaps.solid(amp = 0.3 + (it / 2) * 0.03), 300L + it) }
        val a = all.filterIndexed { i, _ -> i % 2 == 0 }
        val b = all.filterIndexed { i, _ -> i % 2 == 1 }
        assertEquals(HammerSpike.Outcome.NOT_SEPARABLE, HammerSpike.evaluate(a, b).outcome)
    }

    @Test
    fun tooFewPulsesAsksForMore() {
        val one = listOf(features(SyntheticTaps.solid(), 1))
        assertEquals(HammerSpike.Outcome.NEED_MORE, HammerSpike.evaluate(one, one).outcome)
    }
}
