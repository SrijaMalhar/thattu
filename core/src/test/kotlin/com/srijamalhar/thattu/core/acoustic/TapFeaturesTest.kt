package com.srijamalhar.thattu.core.acoustic

import com.srijamalhar.thattu.core.acoustic.SyntheticTaps.RATE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TapFeaturesTest {

    private fun features(tap: FloatArray, preMs: Int = 10): TapFeatures {
        val pre = RATE * preMs / 1000
        val window = SyntheticTaps.noise(pre + tap.size)
        for (i in tap.indices) window[pre + i] += tap[i]
        return TapFeatureExtractor.extract(window, RATE, pre)
    }

    @Test
    fun hollowTapRingsLowerAndLonger() {
        val solid = features(SyntheticTaps.solid())
        val hollow = features(SyntheticTaps.hollow())
        assertTrue("centroid ${hollow.centroidHz} vs ${solid.centroidHz}", hollow.centroidHz < solid.centroidHz)
        assertTrue("low ratio ${hollow.lowBandRatio} vs ${solid.lowBandRatio}", hollow.lowBandRatio > solid.lowBandRatio)
        assertTrue("decay ${hollow.decayMs} vs ${solid.decayMs}", hollow.decayMs > 3 * solid.decayMs)
    }

    @Test
    fun peakFrequencyMatchesStrongestMode() {
        assertEquals(650.0, features(SyntheticTaps.hollow()).peakHz, 40.0)
        assertEquals(2800.0, features(SyntheticTaps.solid()).peakHz, 40.0)
    }

    @Test
    fun loudTapOverQuietRoomHasHighSnr() {
        val f = features(SyntheticTaps.solid(amp = 0.5))
        assertTrue("snr ${f.snrDb}", f.snrDb > 30)
        assertFalse(f.clipped)
    }

    @Test
    fun fullScaleTapIsFlaggedAsClipped() {
        val tap = SyntheticTaps.solid(amp = 0.5).map { (it * 4f).coerceIn(-1f, 1f) }.toFloatArray()
        assertTrue(features(tap).clipped)
    }
}
