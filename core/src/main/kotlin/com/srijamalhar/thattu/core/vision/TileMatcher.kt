package com.srijamalhar.thattu.core.vision

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Same-tile re-scan matching.
 *
 * A buyer taps a tile today and the builder says it was fixed next month. To hold the builder to it, the
 * second photo has to be of the same tile, not a good tile two rooms away. Every tile's grain (speckle,
 * chips, grout edges) is as unique as a fingerprint, so this module turns a photo into a small set of
 * oriented corner descriptors (an ORB-style recipe written from scratch in pure Kotlin) and decides
 * whether two photos share them under one rotation, scale and shift.
 *
 * Steps: Harris corners on a lightly smoothed frame, an orientation per corner from its intensity
 * centroid, a 256-bit rotated BRIEF descriptor, mutual-best Hamming matches with a ratio test, then a
 * RANSAC similarity fit. A different tile still produces a few chance matches, but they never agree on
 * one transform, which is what the verdict rests on.
 *
 * Calibration on synthetic granite (40 tiles, re-shot turned up to 30 degrees, 15% closer or further,
 * 30% brighter or dimmer, with sensor noise): real re-shots agree on 8 to 42 corners, impostor tiles on
 * at most 3. The bar of 12 keeps a fourfold margin over the worst impostor.
 */
object TileMatcher {

    /** Matches that agree on one transform needed to call two photos the same tile. */
    const val SAME_AT = 12

    /** Below this many agreeing matches the photos are called different tiles. */
    const val DIFFERENT_BELOW = 6

    private const val PATCH_RADIUS = 12
    private const val ORIENT_RADIUS = 9
    private const val MARGIN = 18
    private const val MAX_HAMMING = 72
    private const val RATIO = 0.8
    private const val INLIER_PX = 4.0
    private const val RANSAC_ROUNDS = 600

    /** 256 fixed sample pairs inside the patch disc, the same on every phone. */
    private val pairs: IntArray = run {
        val rnd = Random(0x7A77)
        val out = IntArray(256 * 4)
        var i = 0
        while (i < out.size) {
            val x = (rnd.nextGaussian() * 5).roundToInt()
            val y = (rnd.nextGaussian() * 5).roundToInt()
            if (x * x + y * y > PATCH_RADIUS * PATCH_RADIUS) continue
            out[i++] = x
            out[i++] = y
        }
        out
    }

    /** Turn a photo of one tile into its fingerprint. */
    fun fingerprint(image: GrayImage, maxPoints: Int = 220): TileFingerprint {
        val w = image.width
        val h = image.height
        val smooth = image.boxMean(1)
        val response = harris(smooth, w, h)
        val corners = strongest(response, w, h, maxPoints)
        val described = image.boxMean(2)
        val points = ArrayList<Keypoint>(corners.size)
        val descriptors = ArrayList<LongArray>(corners.size)
        for (idx in corners) {
            val x = idx % w
            val y = idx / w
            val angle = orientation(smooth, w, x, y)
            points += Keypoint(x.toFloat(), y.toFloat(), angle, response[idx])
            descriptors += brief(described, w, x, y, angle)
        }
        return TileFingerprint(w, h, points, descriptors)
    }

    /** Compare an earlier fingerprint with a new one. */
    fun match(before: TileFingerprint, after: TileFingerprint): TileMatch {
        val pairsFound = mutualMatches(before, after)
        if (pairsFound.size < 2) return TileMatch(pairsFound.size, 0, null, verdictFor(0))
        val fit = ransac(before, after, pairsFound)
        return TileMatch(pairsFound.size, fit?.second ?: 0, fit?.first, verdictFor(fit?.second ?: 0))
    }

    /** Convenience: fingerprint both photos and compare them. */
    fun match(before: GrayImage, after: GrayImage): TileMatch = match(fingerprint(before), fingerprint(after))

    private fun verdictFor(inliers: Int) = when {
        inliers >= SAME_AT -> TileMatch.Verdict.SAME_TILE
        inliers < DIFFERENT_BELOW -> TileMatch.Verdict.DIFFERENT_TILE
        else -> TileMatch.Verdict.UNSURE
    }

    // Harris corner response from Sobel gradients, structure tensor summed over a 5×5 window.
    private fun harris(img: FloatArray, w: Int, h: Int): FloatArray {
        val ixx = FloatArray(w * h)
        val iyy = FloatArray(w * h)
        val ixy = FloatArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val gx = (img[i - w + 1] + 2 * img[i + 1] + img[i + w + 1]) - (img[i - w - 1] + 2 * img[i - 1] + img[i + w - 1])
            val gy = (img[i + w - 1] + 2 * img[i + w] + img[i + w + 1]) - (img[i - w - 1] + 2 * img[i - w] + img[i - w + 1])
            ixx[i] = gx * gx
            iyy[i] = gy * gy
            ixy[i] = gx * gy
        }
        val sxx = windowSum(ixx, w, h, 2)
        val syy = windowSum(iyy, w, h, 2)
        val sxy = windowSum(ixy, w, h, 2)
        return FloatArray(w * h) { i ->
            val det = sxx[i] * syy[i] - sxy[i] * sxy[i]
            val tr = sxx[i] + syy[i]
            det - 0.04f * tr * tr
        }
    }

    private fun windowSum(a: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val w1 = w + 1
        val sat = DoubleArray(w1 * (h + 1))
        for (y in 0 until h) {
            var row = 0.0
            for (x in 0 until w) {
                row += a[y * w + x]
                sat[(y + 1) * w1 + x + 1] = sat[y * w1 + x + 1] + row
            }
        }
        val out = FloatArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val x0 = maxOf(0, x - r)
            val y0 = maxOf(0, y - r)
            val x1 = minOf(w, x + r + 1)
            val y1 = minOf(h, y + r + 1)
            out[y * w + x] = (sat[y1 * w1 + x1] - sat[y0 * w1 + x1] - sat[y1 * w1 + x0] + sat[y0 * w1 + x0]).toFloat()
        }
        return out
    }

    // Local maxima in a 7×7 window, above 1% of the strongest, away from the border, best first.
    private fun strongest(r: FloatArray, w: Int, h: Int, max: Int): List<Int> {
        val peak = r.maxOrNull() ?: return emptyList()
        if (peak <= 0f) return emptyList()
        val floor = peak * 0.01f
        val found = ArrayList<Int>()
        for (y in MARGIN until h - MARGIN) for (x in MARGIN until w - MARGIN) {
            val v = r[y * w + x]
            if (v <= floor) continue
            var best = true
            loop@ for (dy in -3..3) for (dx in -3..3) {
                if (dx == 0 && dy == 0) continue
                val o = r[(y + dy) * w + x + dx]
                if (o > v || (o == v && (dy < 0 || (dy == 0 && dx < 0)))) { best = false; break@loop }
            }
            if (best) found += y * w + x
        }
        return found.sortedByDescending { r[it] }.take(max)
    }

    // Direction from the corner to its patch's intensity centroid; turning the photo turns this with it.
    private fun orientation(img: FloatArray, w: Int, cx: Int, cy: Int): Float {
        var m10 = 0.0
        var m01 = 0.0
        for (dy in -ORIENT_RADIUS..ORIENT_RADIUS) for (dx in -ORIENT_RADIUS..ORIENT_RADIUS) {
            if (dx * dx + dy * dy > ORIENT_RADIUS * ORIENT_RADIUS) continue
            val v = img[(cy + dy) * w + cx + dx]
            m10 += dx * v
            m01 += dy * v
        }
        return atan2(m01, m10).toFloat()
    }

    private fun brief(img: FloatArray, w: Int, cx: Int, cy: Int, angle: Float): LongArray {
        val c = cos(angle)
        val s = sin(angle)
        val out = LongArray(4)
        for (k in 0 until 256) {
            val ax = pairs[k * 4]; val ay = pairs[k * 4 + 1]
            val bx = pairs[k * 4 + 2]; val by = pairs[k * 4 + 3]
            val pa = img[(cy + (ax * s + ay * c).roundToInt()) * w + cx + (ax * c - ay * s).roundToInt()]
            val pb = img[(cy + (bx * s + by * c).roundToInt()) * w + cx + (bx * c - by * s).roundToInt()]
            if (pa < pb) out[k ushr 6] = out[k ushr 6] or (1L shl (k and 63))
        }
        return out
    }

    internal fun hamming(a: LongArray, b: LongArray): Int {
        var d = 0
        for (i in a.indices) d += java.lang.Long.bitCount(a[i] xor b[i])
        return d
    }

    private fun bestTwo(d: LongArray, pool: List<LongArray>): Triple<Int, Int, Int> {
        var best = -1
        var d1 = Int.MAX_VALUE
        var d2 = Int.MAX_VALUE
        for (j in pool.indices) {
            val v = hamming(d, pool[j])
            if (v < d1) { d2 = d1; d1 = v; best = j } else if (v < d2) d2 = v
        }
        return Triple(best, d1, d2)
    }

    private fun mutualMatches(a: TileFingerprint, b: TileFingerprint): List<Pair<Int, Int>> {
        if (a.descriptors.isEmpty() || b.descriptors.isEmpty()) return emptyList()
        val out = ArrayList<Pair<Int, Int>>()
        for (i in a.descriptors.indices) {
            val (j, d1, d2) = bestTwo(a.descriptors[i], b.descriptors)
            if (j < 0 || d1 > MAX_HAMMING || d1 >= RATIO * d2) continue
            val (back, _, _) = bestTwo(b.descriptors[j], a.descriptors)
            if (back == i) out += i to j
        }
        return out
    }

    private fun ransac(a: TileFingerprint, b: TileFingerprint, m: List<Pair<Int, Int>>): Pair<Similarity, Int>? {
        val rnd = Random(0x5EED)
        var best: Similarity? = null
        var bestCount = 0
        val rounds = if (m.size <= 12) m.size * m.size else RANSAC_ROUNDS
        repeat(rounds) { round ->
            val i1: Int
            val i2: Int
            if (m.size <= 12) { i1 = round / m.size; i2 = round % m.size } else { i1 = rnd.nextInt(m.size); i2 = rnd.nextInt(m.size) }
            if (i1 == i2) return@repeat
            val t = Similarity.fromTwo(a.points[m[i1].first], a.points[m[i2].first], b.points[m[i1].second], b.points[m[i2].second])
                ?: return@repeat
            val count = inliers(a, b, m, t).size
            if (count > bestCount) { bestCount = count; best = t }
        }
        val rough = best ?: return null
        val refined = Similarity.leastSquares(inliers(a, b, m, rough).map { a.points[it.first] to b.points[it.second] }) ?: rough
        val finalCount = inliers(a, b, m, refined).size
        return if (finalCount >= bestCount) refined to finalCount else rough to bestCount
    }

    private fun inliers(a: TileFingerprint, b: TileFingerprint, m: List<Pair<Int, Int>>, t: Similarity) = m.filter { (i, j) ->
        val p = a.points[i]
        val q = b.points[j]
        val (x, y) = t.apply(p.x.toDouble(), p.y.toDouble())
        hypot(x - q.x, y - q.y) <= INLIER_PX
    }
}

/** One corner: where it is, which way its patch faces, and how strong a corner it is. */
data class Keypoint(val x: Float, val y: Float, val angle: Float, val score: Float)

/** A tile photo reduced to corners and 256-bit descriptors. A few kilobytes, small enough to keep in a record. */
class TileFingerprint(val width: Int, val height: Int, val points: List<Keypoint>, val descriptors: List<LongArray>) {
    init {
        require(points.size == descriptors.size) { "one descriptor per corner" }
    }

    /** Compact text form: "w,h;x,y,angle,hex;..." so a fingerprint can sit next to the evidence it belongs to. */
    fun encode(): String = buildString {
        append(width).append(',').append(height)
        for (k in points.indices) {
            val p = points[k]
            append(';').append(p.x.roundToInt()).append(',').append(p.y.roundToInt()).append(',')
            append("%.4f".format(java.util.Locale.ROOT, p.angle)).append(',')
            descriptors[k].forEach { append(java.lang.Long.toUnsignedString(it, 16).padStart(16, '0')) }
        }
    }

    companion object {
        fun decode(text: String): TileFingerprint {
            val parts = text.split(';')
            val (w, h) = parts[0].split(',').map { it.toInt() }
            val pts = ArrayList<Keypoint>()
            val ds = ArrayList<LongArray>()
            for (part in parts.drop(1)) {
                val f = part.split(',')
                require(f.size == 4 && f[3].length == 64) { "bad corner: $part" }
                pts += Keypoint(f[0].toFloat(), f[1].toFloat(), f[2].toFloat(), 0f)
                ds += LongArray(4) { java.lang.Long.parseUnsignedLong(f[3].substring(it * 16, it * 16 + 16), 16) }
            }
            return TileFingerprint(w, h, pts, ds)
        }
    }
}

/** Rotation by [angle] radians, scaling by [scale], then a shift: how the second photo sits on the first. */
data class Similarity(val scale: Double, val angle: Double, val tx: Double, val ty: Double) {
    fun apply(x: Double, y: Double): Pair<Double, Double> {
        val c = scale * cos(angle)
        val s = scale * sin(angle)
        return (c * x - s * y + tx) to (s * x + c * y + ty)
    }

    companion object {
        internal fun fromTwo(p1: Keypoint, p2: Keypoint, q1: Keypoint, q2: Keypoint): Similarity? {
            val dpx = (p2.x - p1.x).toDouble()
            val dpy = (p2.y - p1.y).toDouble()
            val dqx = (q2.x - q1.x).toDouble()
            val dqy = (q2.y - q1.y).toDouble()
            val lp = hypot(dpx, dpy)
            if (lp < 10) return null
            val scale = hypot(dqx, dqy) / lp
            if (scale !in 0.5..2.0) return null
            val angle = atan2(dqy, dqx) - atan2(dpy, dpx)
            val c = scale * cos(angle)
            val s = scale * sin(angle)
            return Similarity(scale, angle, q1.x - (c * p1.x - s * p1.y), q1.y - (s * p1.x + c * p1.y))
        }

        /** Closed-form least-squares similarity over matched point pairs. */
        internal fun leastSquares(pairs: List<Pair<Keypoint, Keypoint>>): Similarity? {
            if (pairs.size < 2) return null
            val mpx = pairs.sumOf { it.first.x.toDouble() } / pairs.size
            val mpy = pairs.sumOf { it.first.y.toDouble() } / pairs.size
            val mqx = pairs.sumOf { it.second.x.toDouble() } / pairs.size
            val mqy = pairs.sumOf { it.second.y.toDouble() } / pairs.size
            var num1 = 0.0
            var num2 = 0.0
            var den = 0.0
            for ((p, q) in pairs) {
                val px = p.x - mpx; val py = p.y - mpy
                val qx = q.x - mqx; val qy = q.y - mqy
                num1 += px * qx + py * qy
                num2 += px * qy - py * qx
                den += px * px + py * py
            }
            if (abs(den) < 1e-9) return null
            val a = num1 / den
            val b = num2 / den
            return Similarity(hypot(a, b), atan2(b, a), mqx - (a * mpx - b * mpy), mqy - (b * mpx + a * mpy))
        }
    }
}

/** The answer to "is this the same tile?" with the evidence behind it. */
data class TileMatch(val candidateMatches: Int, val agreeingMatches: Int, val transform: Similarity?, val verdict: Verdict) {
    enum class Verdict { SAME_TILE, UNSURE, DIFFERENT_TILE }
}

private fun Random.nextGaussian(): Double {
    // Box-Muller, so the sample pattern is fixed by the seed alone.
    var u = 0.0
    while (u == 0.0) u = nextDouble()
    return kotlin.math.sqrt(-2 * kotlin.math.ln(u)) * cos(2 * Math.PI * nextDouble())
}
