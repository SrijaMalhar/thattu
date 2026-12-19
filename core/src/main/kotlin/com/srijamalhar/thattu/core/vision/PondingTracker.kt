package com.srijamalhar.thattu.core.vision

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

enum class PondingVerdict { SPREADING, REACHES_DRAIN, PONDS_AWAY }

data class PondingState(
    val frames: Int,
    val wetFraction: Double,
    /** Centre of the wet area in image pixels, or null before any water is seen. */
    val centroidX: Double?,
    val centroidY: Double?,
    val reachesDrain: Boolean,
    /** Closest wet pixel to the drain, in pixels. */
    val gapToDrainPx: Double?,
    /** Direction the water travelled since it first appeared, degrees clockwise from image-up. */
    val flowDeg: Double?,
    val settled: Boolean,
    val verdict: PondingVerdict,
    /** 0..1: falls when the camera moved, because then "darker than the dry floor" stops meaning "wet". */
    val measurementConfidence: Double,
)

/**
 * The ponding test: pour a mug of water and watch where it goes.
 *
 * Wet tiles look darker than dry ones, so each frame is compared with a frame of the dry floor taken before
 * the pour. The wet area is tracked until it stops growing; then it either touches the drain or sits in a pool.
 */
class PondingTracker(
    private val dry: GrayImage,
    private val drainX: Int,
    private val drainY: Int,
    private val drainRadiusPx: Double = 12.0,
    private val darkening: Int = 18,
    private val minWetPixels: Int = 60,
    private val settleFrames: Int = 12,
    private val settleTolerance: Double = 0.02,
    private val settleMovePx: Double = 3.0,
) {
    private val areas = ArrayList<Int>()
    private val centroids = ArrayList<Pair<Double, Double>?>()
    private var firstCentroid: Pair<Double, Double>? = null
    private var lastWet: Mask? = null

    val wetMask: Mask? get() = lastWet

    fun update(frame: GrayImage): PondingState {
        require(frame.width == dry.width && frame.height == dry.height) { "frames must match the dry reference" }

        // A moving camera brightens or darkens everything; the median shift shows it.
        val shifts = IntArray(512)
        val wet = Mask(frame.width, frame.height)
        for (y in 0 until frame.height) for (x in 0 until frame.width) {
            val delta = dry[x, y] - frame[x, y]
            shifts[delta + 256]++
        }
        val median = medianShift(shifts, frame.width * frame.height)
        for (y in 0 until frame.height) for (x in 0 until frame.width) {
            wet[x, y] = dry[x, y] - frame[x, y] - median >= darkening
        }
        val region = wet.components().filter { it.count >= minWetPixels }
        val water = Mask(frame.width, frame.height).also { m -> region.forEach { r -> r.bits.forEachIndexed { i, b -> if (b) m.bits[i] = true } } }
        lastWet = water
        areas += water.count

        var sx = 0.0
        var sy = 0.0
        var gap = Double.MAX_VALUE
        for (i in water.bits.indices) {
            if (!water.bits[i]) continue
            val x = i % frame.width
            val y = i / frame.width
            sx += x
            sy += y
            gap = minOf(gap, hypot((x - drainX).toDouble(), (y - drainY).toDouble()))
        }
        val n = water.count
        val centroid = if (n > 0) sx / n to sy / n else null
        centroids += centroid
        if (firstCentroid == null && centroid != null) firstCentroid = centroid
        val flow = if (centroid != null && firstCentroid != null) {
            val dx = centroid.first - firstCentroid!!.first
            val dy = centroid.second - firstCentroid!!.second
            if (hypot(dx, dy) < 2.0) null else (Math.toDegrees(atan2(dx, -dy)) + 360.0) % 360.0
        } else {
            null
        }
        val reaches = n > 0 && gap <= drainRadiusPx
        val settled = isSettled()
        val verdict = when {
            reaches -> PondingVerdict.REACHES_DRAIN
            settled && n > 0 -> PondingVerdict.PONDS_AWAY
            else -> PondingVerdict.SPREADING
        }
        return PondingState(
            frames = areas.size,
            wetFraction = n.toDouble() / (frame.width * frame.height),
            centroidX = centroid?.first,
            centroidY = centroid?.second,
            reachesDrain = reaches,
            gapToDrainPx = if (n > 0) gap else null,
            flowDeg = flow,
            settled = settled,
            verdict = verdict,
            measurementConfidence = (1.0 - abs(median) / 25.0).coerceIn(0.1, 1.0),
        )
    }

    /**
     * The wet area has held within [settleTolerance] for the last [settleFrames] frames and its centre has
     * stayed within [settleMovePx]. A puddle that keeps its size while it runs across the floor is still flowing.
     */
    private fun isSettled(): Boolean {
        if (areas.size < settleFrames || areas.last() < minWetPixels) return false
        val recent = areas.takeLast(settleFrames)
        val hi = recent.max()
        val lo = recent.min()
        if ((hi - lo).toDouble() / hi > settleTolerance) return false
        val last = centroids.last() ?: return false
        return centroids.takeLast(settleFrames).all { c -> c != null && hypot(c.first - last.first, c.second - last.second) <= settleMovePx }
    }

    private fun medianShift(histogram: IntArray, total: Int): Int {
        var seen = 0
        for (i in histogram.indices) {
            seen += histogram[i]
            if (seen * 2 >= total) return i - 256
        }
        return 0
    }
}
