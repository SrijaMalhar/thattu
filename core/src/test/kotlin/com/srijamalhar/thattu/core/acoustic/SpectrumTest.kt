package com.srijamalhar.thattu.core.acoustic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SpectrumTest {

    private val rate = 48_000

    private fun tone(hz: Double, n: Int = 2048, amp: Double = 0.5) =
        FloatArray(n) { (amp * sin(2 * PI * hz * it / rate)).toFloat() }

    @Test
    fun peakFindsTheTone() {
        val s = Spectrum.of(tone(1000.0), rate)
        assertEquals(1000.0, s.peakHz(), s.binHz)
    }

    @Test
    fun centroidOfTwoEqualTonesSitsBetweenThem() {
        val a = tone(800.0)
        val b = tone(3200.0)
        val mix = FloatArray(a.size) { a[it] + b[it] }
        val c = Spectrum.of(mix, rate).centroidHz(100.0, 8000.0)
        assertEquals(2000.0, c, 60.0)
    }

    @Test
    fun bandPowerSplitsLowAndHigh() {
        val s = Spectrum.of(tone(600.0), rate)
        val low = s.bandPower(100.0, 1000.0)
        val high = s.bandPower(1000.0, 8000.0)
        assertTrue("low band should dominate", low > 100 * high)
    }
}
