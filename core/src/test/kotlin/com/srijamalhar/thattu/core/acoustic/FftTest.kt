package com.srijamalhar.thattu.core.acoustic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot

class FftTest {

    @Test
    fun pureToneLandsInItsBin() {
        val n = 256
        val bin = 19
        val re = DoubleArray(n) { cos(2 * PI * bin * it / n) }
        val im = DoubleArray(n)
        Fft.transform(re, im)
        val mags = DoubleArray(n / 2) { hypot(re[it], im[it]) }
        val peak = mags.indices.maxByOrNull { mags[it] }
        assertEquals(bin, peak)
        assertEquals(n / 2.0, mags[bin], 1e-9)
    }

    @Test
    fun energyIsPreserved() {
        val n = 512
        val signal = DoubleArray(n) { (it * 7919 % 101) / 50.0 - 1.0 }
        val timeEnergy = signal.sumOf { it * it }
        val re = signal.copyOf()
        val im = DoubleArray(n)
        Fft.transform(re, im)
        val freqEnergy = re.indices.sumOf { re[it] * re[it] + im[it] * im[it] } / n
        assertEquals(timeEnergy, freqEnergy, 1e-6)
    }

    @Test
    fun powerOfTwoHelpers() {
        assertTrue(Fft.isPowerOfTwo(1024))
        assertEquals(false, Fft.isPowerOfTwo(1000))
        assertEquals(1024, Fft.nextPowerOfTwo(1000))
        assertEquals(1, Fft.nextPowerOfTwo(1))
    }
}
