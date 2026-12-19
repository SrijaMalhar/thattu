package com.srijamalhar.thattu.core.vision

import kotlin.math.PI
import kotlin.math.sqrt

/**
 * Damage categories by crack width, after BRE Digest 251 (assessment of damage in low-rise buildings).
 * Category 3 and above is a case for a structural engineer.
 */
enum class CrackCategory(val upToMm: Double, val label: String) {
    NEGLIGIBLE(0.1, "Hairline"),
    VERY_SLIGHT(1.0, "Fine"),
    SLIGHT(5.0, "Slight"),
    MODERATE(15.0, "Moderate"),
    SEVERE(25.0, "Severe"),
    VERY_SEVERE(Double.MAX_VALUE, "Very severe");

    val needsEngineer: Boolean get() = ordinal >= MODERATE.ordinal

    companion object {
        fun of(widthMm: Double): CrackCategory = entries.first { widthMm <= it.upToMm }
    }
}

data class CrackMeasurement(
    /** Widest point along the crack, in millimetres. */
    val maxWidthMm: Double,
    /** Crack area divided by its length: the typical width, in millimetres. */
    val meanWidthMm: Double,
    val lengthMm: Double,
    val category: CrackCategory,
    /** 0..1: low when the crack is only a pixel or two wide at this distance, so the camera should move closer. */
    val measurementConfidence: Double,
    val crackPixels: Int,
)

/** How many millimetres one pixel covers, from a reference of known size in the same photo. */
object ScaleReference {
    fun fromLength(pixels: Double, millimetres: Double): Double {
        require(pixels > 0 && millimetres > 0) { "reference must have a positive size" }
        return millimetres / pixels
    }

    /** A round coin or printed disc, from its segmented area in pixels. */
    fun fromDisc(areaPixels: Int, diameterMm: Double): Double = fromLength(2 * sqrt(areaPixels / PI), diameterMm)

    /** A printed square marker, from its segmented area in pixels. */
    fun fromSquare(areaPixels: Int, sideMm: Double): Double = fromLength(sqrt(areaPixels.toDouble()), sideMm)
}

/**
 * Finds the main crack in a wall photo and measures it.
 *
 * Classical pipeline, so it works on any phone without a model: a crack is a thin region darker than
 * its surroundings. The camera vision model planned for the finale can replace [segment]; measurement stays the same.
 */
object CrackMeter {

    /**
     * Pixels at least [contrast] grey levels darker than the mean of their neighbourhood, at several scales.
     *
     * The small window ([radius]) follows uneven lighting closely, which hairlines need. A crack wider than
     * about half a window darkens that window's own mean, so only its edges would pass; each further scale
     * is three times wider and still sees the wall around such a crack, so a wide crack photographed up
     * close stays whole. [scales] windows of radius r, 3r+2, 9r+8, …
     */
    fun segment(image: GrayImage, radius: Int = 15, contrast: Int = 25, minPixels: Int = 40, scales: Int = 3): Mask? {
        require(scales >= 1) { "need at least one scale" }
        val means = generateSequence(radius) { 3 * it + 2 }.take(scales).map { image.boxMean(it) }.toList()
        val dark = Mask(image.width, image.height)
        for (y in 0 until image.height) for (x in 0 until image.width) {
            val i = y * image.width + x
            val v = image[x, y]
            dark[x, y] = means.any { v < it[i] - contrast }
        }
        return dark.components().firstOrNull()?.takeIf { it.count >= minPixels }
    }

    fun measure(crack: Mask, mmPerPixel: Double): CrackMeasurement {
        require(mmPerPixel > 0) { "mmPerPixel must be positive" }
        val distance = chamferDistance(crack)
        val skeleton = thin(crack)
        val skeletonLengthPx = pathLength(skeleton)

        var maxLocal = 0.0
        for (i in skeleton.bits.indices) if (skeleton.bits[i]) maxLocal = maxOf(maxLocal, 2.0 * distance[i] - 1.0)
        val area = crack.count.toDouble()
        // Thinning trims about half a width off each end, so the true length is the centre line plus
        // one mean width, and area = mean × length. Solving m² + L·m − A = 0 keeps a wide, short crack
        // from reading wider than it is (area over the trimmed line alone overstates it).
        val meanPx = if (skeletonLengthPx > 0 || area > 0) {
            (-skeletonLengthPx + sqrt(skeletonLengthPx * skeletonLengthPx + 4 * area)) / 2
        } else 0.0
        val maxPx = maxOf(maxLocal, meanPx)
        val lengthPx = skeletonLengthPx + meanPx

        val maxMm = maxPx * mmPerPixel
        return CrackMeasurement(
            maxWidthMm = maxMm,
            meanWidthMm = meanPx * mmPerPixel,
            lengthMm = lengthPx * mmPerPixel,
            category = CrackCategory.of(maxMm),
            measurementConfidence = ((maxPx - 1.0) / 4.0).coerceIn(0.1, 1.0),
            crackPixels = crack.count,
        )
    }

    /** Distance from each crack pixel to the nearest background pixel (3-4 chamfer, in pixel units). */
    internal fun chamferDistance(mask: Mask): DoubleArray {
        val w = mask.width
        val h = mask.height
        val big = Int.MAX_VALUE / 4
        val d = IntArray(w * h) { if (mask.bits[it]) big else 0 }
        fun at(x: Int, y: Int) = if (x in 0 until w && y in 0 until h) d[y * w + x] else 0
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (d[i] == 0) continue
            d[i] = minOf(d[i], at(x - 1, y) + 3, at(x, y - 1) + 3, at(x - 1, y - 1) + 4, at(x + 1, y - 1) + 4)
        }
        for (y in h - 1 downTo 0) for (x in w - 1 downTo 0) {
            val i = y * w + x
            if (d[i] == 0) continue
            d[i] = minOf(d[i], at(x + 1, y) + 3, at(x, y + 1) + 3, at(x + 1, y + 1) + 4, at(x - 1, y + 1) + 4)
        }
        return DoubleArray(w * h) { d[it] / 3.0 }
    }

    /** Zhang–Suen thinning down to a one-pixel centre line. */
    internal fun thin(mask: Mask): Mask {
        val w = mask.width
        val h = mask.height
        val m = mask.bits.copyOf()
        fun p(x: Int, y: Int) = if (x in 0 until w && y in 0 until h && m[y * w + x]) 1 else 0
        var changed = true
        while (changed) {
            changed = false
            for (pass in 0..1) {
                val remove = ArrayList<Int>()
                for (y in 0 until h) for (x in 0 until w) {
                    if (!m[y * w + x]) continue
                    val n = intArrayOf(p(x, y - 1), p(x + 1, y - 1), p(x + 1, y), p(x + 1, y + 1), p(x, y + 1), p(x - 1, y + 1), p(x - 1, y), p(x - 1, y - 1))
                    val b = n.sum()
                    if (b < 2 || b > 6) continue
                    var a = 0
                    for (k in 0 until 8) if (n[k] == 0 && n[(k + 1) % 8] == 1) a++
                    if (a != 1) continue
                    val ok = if (pass == 0) n[0] * n[2] * n[4] == 0 && n[2] * n[4] * n[6] == 0
                    else n[0] * n[2] * n[6] == 0 && n[0] * n[4] * n[6] == 0
                    if (ok) remove += y * w + x
                }
                if (remove.isNotEmpty()) changed = true
                for (i in remove) m[i] = false
            }
        }
        return Mask(w, h, m)
    }

    /** Length of a one-pixel line: 1 per straight step, √2 per diagonal step, each link counted once. */
    internal fun pathLength(skeleton: Mask): Double {
        var length = 0.0
        val w = skeleton.width
        for (i in skeleton.bits.indices) {
            if (!skeleton.bits[i]) continue
            val x = i % w
            val y = i / w
            if (skeleton[x + 1, y]) length += 1.0
            if (skeleton[x, y + 1]) length += 1.0
            if (skeleton[x + 1, y + 1] && !skeleton[x + 1, y] && !skeleton[x, y + 1]) length += sqrt(2.0)
            if (skeleton[x - 1, y + 1] && !skeleton[x - 1, y] && !skeleton[x, y + 1]) length += sqrt(2.0)
        }
        return length
    }
}
