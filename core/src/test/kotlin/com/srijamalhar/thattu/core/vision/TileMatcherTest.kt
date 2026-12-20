package com.srijamalhar.thattu.core.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

class TileMatcherTest {

    /** A granite-like tile: speckles, chips and veins of different greys, unique per seed. */
    private fun tile(seed: Int, size: Int = 200): GrayImage {
        val rnd = Random(seed)
        val img = GrayImage(size, size)
        val base = 110 + rnd.nextInt(40)
        for (i in img.pixels.indices) img.pixels[i] = (base + rnd.nextInt(-6, 7)).toByte()
        repeat(70) {
            val cx = rnd.nextInt(size)
            val cy = rnd.nextInt(size)
            val r = 2 + rnd.nextInt(9)
            val v = rnd.nextInt(20, 236)
            if (rnd.nextBoolean()) {
                for (y in cy - r..cy + r) for (x in cx - r..cx + r) {
                    if (img.inside(x, y) && (x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r) img[x, y] = v
                }
            } else {
                val rw = r + rnd.nextInt(8)
                for (y in cy - r / 2..cy + r / 2) for (x in cx - rw..cx + rw) if (img.inside(x, y)) img[x, y] = v
            }
        }
        return img
    }

    /**
     * The same tile photographed again: turned, closer or further, shifted, brighter or dimmer, with sensor
     * noise. Sampled through the inverse transform with bilinear interpolation, like a real re-shot.
     */
    private fun reshoot(src: GrayImage, degrees: Double, scale: Double, dx: Double, dy: Double, gain: Double, noise: Int, seed: Int): GrayImage {
        val rnd = Random(seed)
        val out = GrayImage(src.width, src.height)
        val a = Math.toRadians(degrees)
        val c = cos(a) / scale
        val s = sin(a) / scale
        val cx = src.width / 2.0
        val cy = src.height / 2.0
        for (y in 0 until out.height) for (x in 0 until out.width) {
            val ux = x - cx - dx
            val uy = y - cy - dy
            val sx = c * ux + s * uy + cx
            val sy = -s * ux + c * uy + cy
            val v = if (sx < 0 || sy < 0 || sx >= src.width - 1 || sy >= src.height - 1) 128.0 else {
                val x0 = floor(sx).toInt()
                val y0 = floor(sy).toInt()
                val fx = sx - x0
                val fy = sy - y0
                (src[x0, y0] * (1 - fx) + src[x0 + 1, y0] * fx) * (1 - fy) + (src[x0, y0 + 1] * (1 - fx) + src[x0 + 1, y0 + 1] * fx) * fy
            }
            out[x, y] = (v * gain + rnd.nextInt(-noise, noise + 1)).toInt()
        }
        return out
    }

    @Test
    fun aTileMatchesItself() {
        val t = tile(1)
        val m = TileMatcher.match(t, t)
        assertEquals(TileMatch.Verdict.SAME_TILE, m.verdict)
        val tr = m.transform!!
        assertEquals(1.0, tr.scale, 0.01)
        assertEquals(0.0, tr.angle, 0.01)
    }

    @Test
    fun nineOfTenReshotsOfTheSameTileAreRecognised() {
        val rnd = Random(2026)
        var recognised = 0
        for (k in 0 until 10) {
            val t = tile(100 + k)
            val again = reshoot(
                t,
                degrees = rnd.nextDouble(-25.0, 25.0),
                scale = rnd.nextDouble(0.9, 1.1),
                dx = rnd.nextDouble(-12.0, 12.0),
                dy = rnd.nextDouble(-12.0, 12.0),
                gain = rnd.nextDouble(0.8, 1.2),
                noise = 6,
                seed = k,
            )
            if (TileMatcher.match(t, again).verdict == TileMatch.Verdict.SAME_TILE) recognised++
        }
        assertTrue("recognised only $recognised of 10 re-shots", recognised >= 9)
    }

    @Test
    fun aDifferentTileIsNeverPassedOffAsTheSameOne() {
        for (k in 0 until 10) {
            val before = tile(300 + k)
            val swapped = reshoot(tile(400 + k), 8.0, 1.0, 3.0, -2.0, 1.0, 4, k)
            val m = TileMatcher.match(before, swapped)
            assertTrue("tile pair $k came out ${m.verdict} with ${m.agreeingMatches} agreeing", m.verdict != TileMatch.Verdict.SAME_TILE)
        }
    }

    @Test
    fun theFittedTransformRecoversHowThePhoneMoved() {
        val t = tile(7)
        val again = reshoot(t, degrees = 15.0, scale = 1.05, dx = 0.0, dy = 0.0, gain = 1.0, noise = 2, seed = 1)
        val m = TileMatcher.match(t, again)
        assertEquals(TileMatch.Verdict.SAME_TILE, m.verdict)
        assertEquals(1.05, m.transform!!.scale, 0.03)
        assertEquals(Math.toRadians(15.0), m.transform!!.angle, Math.toRadians(2.0))
    }

    @Test
    fun aFingerprintSurvivesBeingStoredAsText() {
        val t = tile(9)
        val fp = TileMatcher.fingerprint(t)
        val back = TileFingerprint.decode(fp.encode())
        assertEquals(fp.points.size, back.points.size)
        for (i in fp.descriptors.indices) assertEquals(0, TileMatcher.hamming(fp.descriptors[i], back.descriptors[i]))
        val again = reshoot(t, 10.0, 1.0, 4.0, 4.0, 1.1, 4, 3)
        assertEquals(TileMatch.Verdict.SAME_TILE, TileMatcher.match(back, TileMatcher.fingerprint(again)).verdict)
    }

    @Test
    fun aBlankWallGivesNoFingerprintAndNoFalseMatch() {
        val blank = GrayImage(120, 120, ByteArray(120 * 120) { 90 })
        assertTrue(TileMatcher.fingerprint(blank).points.isEmpty())
        assertEquals(TileMatch.Verdict.DIFFERENT_TILE, TileMatcher.match(blank, tile(5)).verdict)
    }
}
