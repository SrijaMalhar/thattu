package com.srijamalhar.thattu.core.dataset

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * 16-bit PCM mono WAV, the format the data-collection protocol asks for and ml/thattu_ml/dataset.py reads.
 * Samples are scaled by 32767, the same factor the Python loader divides by, so a tap survives the round trip.
 */
object WavFile {

    private const val HEADER = 44
    private const val FULL_SCALE = 32767

    fun encode(samples: FloatArray, sampleRate: Int): ByteArray {
        require(sampleRate > 0) { "sample rate must be positive" }
        val data = samples.size * 2
        val b = ByteBuffer.allocate(HEADER + data).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray(Charsets.US_ASCII)).putInt(36 + data).put("WAVE".toByteArray(Charsets.US_ASCII))
        b.put("fmt ".toByteArray(Charsets.US_ASCII)).putInt(16)
            .putShort(1) // PCM
            .putShort(1) // mono
            .putInt(sampleRate)
            .putInt(sampleRate * 2) // bytes per second
            .putShort(2) // bytes per frame
            .putShort(16) // bits per sample
        b.put("data".toByteArray(Charsets.US_ASCII)).putInt(data)
        for (s in samples) b.putShort((s.coerceIn(-1f, 1f) * FULL_SCALE).roundToInt().toShort())
        return b.array()
    }

    /** Reads back what [encode] writes: samples in -1..1 and the sample rate. */
    fun decode(bytes: ByteArray): Pair<FloatArray, Int> {
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(bytes.size >= HEADER && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE") { "not a WAV file" }
        require(b.getShort(20).toInt() == 1 && b.getShort(22).toInt() == 1 && b.getShort(34).toInt() == 16) { "only 16-bit PCM mono is supported" }
        val rate = b.getInt(24)
        val n = b.getInt(40) / 2
        return FloatArray(n) { b.getShort(HEADER + it * 2).toFloat() / FULL_SCALE } to rate
    }
}
