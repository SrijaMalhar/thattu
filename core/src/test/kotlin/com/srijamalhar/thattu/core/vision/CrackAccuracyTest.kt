package com.srijamalhar.thattu.core.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * How far the measured width is from the truth, across the widths and angles a phone sees.
 *
 * Each crack is rendered the way a camera records it: every pixel takes the share of the crack that
 * falls inside it (4×4 supersampling, so edges are partly dark), optionally softened by a 3×3 lens
 * blur, plus sensor noise. The truth is the drawn width, so the error is exact.
 */
class CrackAccuracyTest {

    private fun render(widthPx: Double, angleDeg: Double, blur: Boolean, seed: Long = 1): GrayImage {
        val w = 360
        val h = 360
        val a = Math.toRadians(angleDeg)
        val cx = w / 2.0
        val cy = h / 2.0
        val halfLength = 130.0
        val cover = DoubleArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var inside = 0
            for (sy in 0 until 4) for (sx in 0 until 4) {
                val px = x + (sx + 0.5) / 4 - cx
                val py = y + (sy + 0.5) / 4 - cy
                val along = px * cos(a) + py * sin(a)
                val across = -px * sin(a) + py * cos(a)
                if (abs(across) <= widthPx / 2 && abs(along) <= halfLength) inside++
            }
            cover[y * w + x] = inside / 16.0
        }
        val sharp = DoubleArray(w * h) { 190 - 120 * cover[it] }
        val seen = if (!blur) sharp else DoubleArray(w * h) { i ->
            val x = i % w
            val y = i / w
            var sum = 0.0
            var weight = 0.0
            for (dy in -1..1) for (dx in -1..1) {
                val k = if (dx == 0 && dy == 0) 4.0 else if (dx == 0 || dy == 0) 2.0 else 1.0
                sum += k * sharp[(y + dy).coerceIn(0, h - 1) * w + (x + dx).coerceIn(0, w - 1)]
                weight += k
            }
            sum / weight
        }
        val noise = Random(seed)
        val img = GrayImage(w, h)
        for (i in 0 until w * h) img[i % w, i / w] = (seen[i] + noise.nextGaussian() * 4).roundToInt()
        return img
    }

    private fun maxWidthPx(widthPx: Double, angleDeg: Double, blur: Boolean): Double {
        val crack = CrackMeter.segment(render(widthPx, angleDeg, blur))
        assertNotNull("no crack found at $widthPx px, $angleDeg°, blur=$blur", crack)
        return CrackMeter.measure(crack!!, mmPerPixel = 1.0).maxWidthMm
    }

    @Test
    fun widestPointIsWithinOneAndAHalfPixelsOrTenPercent() {
        val worst = ArrayList<String>()
        for (blur in listOf(false, true)) for (width in listOf(3.0, 4.0, 6.0, 8.0, 12.0, 16.0, 24.0, 32.0, 40.0)) {
            for (angle in listOf(0.0, 20.0, 45.0, 70.0)) {
                val measured = maxWidthPx(width, angle, blur)
                val allowed = maxOf(1.5, 0.1 * width)
                if (abs(measured - width) > allowed) worst += "$width px at $angle° (blur=$blur): $measured"
            }
        }
        assertTrue("outside tolerance: $worst", worst.isEmpty())
    }

    @Test
    fun hairlinesAreNeverReadNarrowerThanTheyAre() {
        // Under 3 px the camera can't resolve the width; reading wide is the safe direction to be wrong.
        for (blur in listOf(false, true)) for (width in listOf(1.5, 2.0)) for (angle in listOf(0.0, 20.0, 45.0, 70.0)) {
            val measured = maxWidthPx(width, angle, blur)
            assertTrue("$width px at $angle° read as $measured", measured >= width - 0.5)
        }
    }

    @Test
    fun aVeryWideCrackFillingTheFrameIsStillWhole() {
        // 100 px wide: wider than the second window too, so the third scale has to catch it.
        val measured = maxWidthPx(100.0, 10.0, blur = true)
        assertEquals(100.0, measured, 10.0)
    }

    @Test
    fun aWideCrackHeldCloseIsMeasuredWhole() {
        // A 5 mm crack at 0.2 mm per pixel is 25 px wide, almost the whole small window. It used to
        // segment as two edges and read as about 3 mm, one damage category too low.
        val crack = CrackMeter.segment(render(25.0, 30.0, blur = true))!!
        val m = CrackMeter.measure(crack, mmPerPixel = 0.2)
        assertEquals(5.0, m.maxWidthMm, 0.5)
        // Length is only approximate here: the centre line of a crack this wide for its length grows
        // short side branches at the ends, so it reads long. Width is what the category depends on.
        assertTrue("length ${m.lengthMm}", m.lengthMm >= 50.0)
    }
}
