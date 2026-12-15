package com.srijamalhar.thattu.core.acoustic

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** In-place iterative radix-2 FFT, small enough to run per tap on the phone without a native library. */
object Fft {

    /** Transforms [re] and [im] in place. Both must share the same power-of-two length. */
    fun transform(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        require(n == im.size) { "re and im must have the same length" }
        require(isPowerOfTwo(n)) { "length must be a power of two, was $n" }

        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val half = len / 2
            val angle = -2.0 * PI / len
            val stepRe = cos(angle)
            val stepIm = sin(angle)
            var start = 0
            while (start < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until half) {
                    val a = start + k
                    val b = a + half
                    val tRe = re[b] * wRe - im[b] * wIm
                    val tIm = re[b] * wIm + im[b] * wRe
                    re[b] = re[a] - tRe
                    im[b] = im[a] - tIm
                    re[a] += tRe
                    im[a] += tIm
                    val nextRe = wRe * stepRe - wIm * stepIm
                    wIm = wRe * stepIm + wIm * stepRe
                    wRe = nextRe
                }
                start += len
            }
            len = len shl 1
        }
    }

    fun isPowerOfTwo(n: Int): Boolean = n > 0 && n and (n - 1) == 0

    fun nextPowerOfTwo(n: Int): Int {
        require(n > 0) { "n must be positive" }
        var p = 1
        while (p < n) p = p shl 1
        return p
    }
}
