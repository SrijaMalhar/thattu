package com.srijamalhar.thattu.core.vision

/** 8-bit grayscale image, row-major. Camera frames arrive as luminance planes, so this is the shared format. */
class GrayImage(val width: Int, val height: Int, val pixels: ByteArray = ByteArray(width * height)) {
    init {
        require(width > 0 && height > 0) { "image must not be empty" }
        require(pixels.size == width * height) { "pixel count must be width × height" }
    }

    operator fun get(x: Int, y: Int): Int = pixels[y * width + x].toInt() and 0xFF

    operator fun set(x: Int, y: Int, v: Int) {
        pixels[y * width + x] = v.coerceIn(0, 255).toByte()
    }

    fun inside(x: Int, y: Int) = x in 0 until width && y in 0 until height

    /** The image turned clockwise by 0, 90, 180 or 270 degrees, as camera frames report their rotation. */
    fun rotated(degrees: Int): GrayImage {
        val turns = ((degrees % 360) + 360) % 360 / 90
        if (turns == 0) return GrayImage(width, height, pixels.copyOf())
        val w = if (turns % 2 == 1) height else width
        val h = if (turns % 2 == 1) width else height
        val out = GrayImage(w, h)
        for (y in 0 until height) for (x in 0 until width) {
            val (nx, ny) = when (turns) {
                1 -> height - 1 - y to x
                2 -> width - 1 - x to height - 1 - y
                else -> y to width - 1 - x
            }
            out.pixels[ny * w + nx] = pixels[y * width + x]
        }
        return out
    }

    /** Mean of each pixel's (2r+1)² neighbourhood, from a summed-area table: O(1) per pixel. */
    fun boxMean(radius: Int): FloatArray {
        val w1 = width + 1
        val sat = LongArray(w1 * (height + 1))
        for (y in 0 until height) {
            var row = 0L
            for (x in 0 until width) {
                row += this[x, y]
                sat[(y + 1) * w1 + x + 1] = sat[y * w1 + x + 1] + row
            }
        }
        val out = FloatArray(width * height)
        for (y in 0 until height) {
            val y0 = maxOf(0, y - radius)
            val y1 = minOf(height, y + radius + 1)
            for (x in 0 until width) {
                val x0 = maxOf(0, x - radius)
                val x1 = minOf(width, x + radius + 1)
                val sum = sat[y1 * w1 + x1] - sat[y0 * w1 + x1] - sat[y1 * w1 + x0] + sat[y0 * w1 + x0]
                out[y * width + x] = sum.toFloat() / ((x1 - x0) * (y1 - y0))
            }
        }
        return out
    }
}

/** A boolean mask over an image, with 8-connected component labelling. */
class Mask(val width: Int, val height: Int, val bits: BooleanArray = BooleanArray(width * height)) {
    operator fun get(x: Int, y: Int) = x in 0 until width && y in 0 until height && bits[y * width + x]

    operator fun set(x: Int, y: Int, v: Boolean) {
        bits[y * width + x] = v
    }

    val count: Int get() = bits.count { it }

    /** Connected regions, largest first. */
    fun components(): List<Mask> {
        val seen = BooleanArray(bits.size)
        val regions = ArrayList<Mask>()
        val stack = IntArray(bits.size)
        for (start in bits.indices) {
            if (!bits[start] || seen[start]) continue
            val region = Mask(width, height)
            var top = 0
            stack[top++] = start
            seen[start] = true
            while (top > 0) {
                val i = stack[--top]
                region.bits[i] = true
                val x = i % width
                val y = i / width
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = x + dx
                    val ny = y + dy
                    if (nx !in 0 until width || ny !in 0 until height) continue
                    val j = ny * width + nx
                    if (bits[j] && !seen[j]) {
                        seen[j] = true
                        stack[top++] = j
                    }
                }
            }
            regions += region
        }
        return regions.sortedByDescending { it.count }
    }
}
