package com.srijamalhar.thattu.core.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs
import kotlin.math.hypot

class CrackMeterTest {

    /** Light wall with mild noise and a dark crack drawn as a thick line from (x0,y0) to (x1,y1). */
    private fun wall(w: Int = 320, h: Int = 240, crack: (GrayImage) -> Unit = {}): GrayImage {
        val r = Random(5)
        val img = GrayImage(w, h)
        for (y in 0 until h) for (x in 0 until w) img[x, y] = 190 + (r.nextGaussian() * 4).toInt() + x / 40
        crack(img)
        return img
    }

    private fun line(img: GrayImage, x0: Double, y0: Double, x1: Double, y1: Double, width: Double) {
        val len = hypot(x1 - x0, y1 - y0)
        for (y in 0 until img.height) for (x in 0 until img.width) {
            val t = (((x - x0) * (x1 - x0) + (y - y0) * (y1 - y0)) / (len * len)).coerceIn(0.0, 1.0)
            val d = hypot(x - (x0 + t * (x1 - x0)), y - (y0 + t * (y1 - y0)))
            if (d <= width / 2) img[x, y] = 70
        }
    }

    @Test
    fun measuresWidthAndLengthOfAStraightCrack() {
        val img = wall { line(it, 40.0, 120.0, 280.0, 120.0, 7.0) }
        val crack = CrackMeter.segment(img)!!
        val m = CrackMeter.measure(crack, mmPerPixel = 0.1)
        assertEquals(0.7, m.meanWidthMm, 0.12)
        assertEquals(0.7, m.maxWidthMm, 0.15)
        assertEquals(24.0, m.lengthMm, 1.5)
        assertEquals(CrackCategory.VERY_SLIGHT, m.category)
    }

    @Test
    fun diagonalCrackLengthUsesRootTwoSteps() {
        val img = wall { line(it, 40.0, 30.0, 220.0, 210.0, 5.0) }
        val m = CrackMeter.measure(CrackMeter.segment(img)!!, mmPerPixel = 1.0)
        val truth = hypot(180.0, 180.0)
        assertTrue("length ${m.lengthMm} vs $truth", abs(m.lengthMm - truth) / truth < 0.06)
    }

    @Test
    fun wideCrackIsACaseForAnEngineer() {
        val img = wall { line(it, 30.0, 60.0, 290.0, 180.0, 12.0) }
        val m = CrackMeter.measure(CrackMeter.segment(img)!!, mmPerPixel = 0.6)
        assertTrue("max ${m.maxWidthMm}", m.maxWidthMm in 6.0..8.5)
        assertEquals(CrackCategory.MODERATE, m.category)
        assertTrue(m.category.needsEngineer)
    }

    @Test
    fun hairlineAtLowResolutionHasLowConfidence() {
        val img = wall { line(it, 40.0, 100.0, 280.0, 140.0, 2.0) }
        val m = CrackMeter.measure(CrackMeter.segment(img)!!, mmPerPixel = 0.05)
        assertTrue("confidence ${m.measurementConfidence}", m.measurementConfidence <= 0.35)
    }

    @Test
    fun cleanWallHasNoCrack() {
        assertNull(CrackMeter.segment(wall()))
    }

    @Test
    fun scaleFromAReferenceDisc() {
        // A 23 mm disc spanning 100 px across covers π·50² pixels.
        assertEquals(0.23, ScaleReference.fromDisc((Math.PI * 50 * 50).toInt(), 23.0), 0.001)
        assertEquals(0.2, ScaleReference.fromSquare(10_000, 20.0), 1e-9)
    }

    @Test
    fun categoriesFollowTheWidthBands() {
        assertEquals(CrackCategory.NEGLIGIBLE, CrackCategory.of(0.05))
        assertEquals(CrackCategory.SLIGHT, CrackCategory.of(3.0))
        assertEquals(CrackCategory.SEVERE, CrackCategory.of(20.0))
        assertEquals(CrackCategory.VERY_SEVERE, CrackCategory.of(30.0))
    }
}
