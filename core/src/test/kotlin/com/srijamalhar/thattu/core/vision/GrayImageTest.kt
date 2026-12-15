package com.srijamalhar.thattu.core.vision

import org.junit.Assert.assertEquals
import org.junit.Test

class GrayImageTest {

    /** 3×2 image with distinct values: row 0 = 1 2 3, row 1 = 4 5 6. */
    private val img = GrayImage(3, 2, byteArrayOf(1, 2, 3, 4, 5, 6))

    @Test
    fun quarterTurnClockwise() {
        val r = img.rotated(90)
        assertEquals(2, r.width)
        assertEquals(3, r.height)
        // Turned clockwise: the old left column (1, 4) becomes the top row, read right to left.
        assertEquals(listOf(4, 1, 5, 2, 6, 3), r.pixels.map { it.toInt() })
    }

    @Test
    fun halfAndThreeQuarterTurns() {
        assertEquals(listOf(6, 5, 4, 3, 2, 1), img.rotated(180).pixels.map { it.toInt() })
        assertEquals(listOf(3, 6, 2, 5, 1, 4), img.rotated(270).pixels.map { it.toInt() })
        assertEquals(img.pixels.toList(), img.rotated(360).pixels.toList())
    }

    @Test
    fun boxMeanOfAFlatImageIsFlat() {
        val flat = GrayImage(10, 10, ByteArray(100) { 50 })
        assertEquals(50.0, flat.boxMean(3).max().toDouble(), 1e-4)
        assertEquals(50.0, flat.boxMean(3).min().toDouble(), 1e-4)
    }
}
