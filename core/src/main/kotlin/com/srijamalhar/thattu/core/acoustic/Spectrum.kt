package com.srijamalhar.thattu.core.acoustic

import kotlin.math.PI
import kotlin.math.cos

/** One-sided power spectrum of a short audio window. */
class Spectrum(val power: DoubleArray, val binHz: Double) {

    val size: Int get() = power.size

    fun frequencyOf(bin: Int): Double = bin * binHz

    /** Sum of power between [loHz] and [hiHz], inclusive of the bins that fall inside. */
    fun bandPower(loHz: Double, hiHz: Double): Double {
        var sum = 0.0
        for (bin in binRange(loHz, hiHz)) sum += power[bin]
        return sum
    }

    /** Power-weighted mean frequency in the band, or 0 when the band is silent. */
    fun centroidHz(loHz: Double = 0.0, hiHz: Double = Double.MAX_VALUE): Double {
        var weighted = 0.0
        var total = 0.0
        for (bin in binRange(loHz, hiHz)) {
            weighted += power[bin] * frequencyOf(bin)
            total += power[bin]
        }
        return if (total > 0.0) weighted / total else 0.0
    }

    /** Frequency of the strongest bin in the band. */
    fun peakHz(loHz: Double = 0.0, hiHz: Double = Double.MAX_VALUE): Double {
        var best = -1
        for (bin in binRange(loHz, hiHz)) if (best < 0 || power[bin] > power[best]) best = bin
        return if (best < 0) 0.0 else frequencyOf(best)
    }

    private fun binRange(loHz: Double, hiHz: Double): IntRange {
        val lo = kotlin.math.ceil(loHz / binHz).toInt().coerceAtLeast(0)
        val hi = kotlin.math.floor(hiHz.coerceAtMost(frequencyOf(size - 1)) / binHz).toInt()
        return lo..hi.coerceAtMost(size - 1)
    }

    companion object {
        /** Hann-windows [samples], zero-pads to a power of two and returns the one-sided power spectrum. */
        fun of(samples: FloatArray, sampleRate: Int, fftSize: Int = Fft.nextPowerOfTwo(samples.size)): Spectrum {
            require(samples.isNotEmpty()) { "samples must not be empty" }
            require(Fft.isPowerOfTwo(fftSize) && fftSize >= samples.size) { "fftSize must be a power of two >= samples" }
            val re = DoubleArray(fftSize)
            val im = DoubleArray(fftSize)
            val n = samples.size
            for (i in 0 until n) {
                val w = if (n == 1) 1.0 else 0.5 - 0.5 * cos(2.0 * PI * i / (n - 1))
                re[i] = samples[i] * w
            }
            Fft.transform(re, im)
            val half = fftSize / 2 + 1
            val power = DoubleArray(half) { re[it] * re[it] + im[it] * im[it] }
            return Spectrum(power, sampleRate.toDouble() / fftSize)
        }
    }
}
