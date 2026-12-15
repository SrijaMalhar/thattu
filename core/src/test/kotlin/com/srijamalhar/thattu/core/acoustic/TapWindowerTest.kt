package com.srijamalhar.thattu.core.acoustic

import com.srijamalhar.thattu.core.acoustic.SyntheticTaps.RATE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TapWindowerTest {

    private val audio = SyntheticTaps.recording(
        2000,
        listOf(300 to SyntheticTaps.solid(), 1100 to SyntheticTaps.hollow()),
    )

    private fun windows(chunk: Int): List<TapWindow> {
        val w = TapWindower(RATE)
        return audio.toList().chunked(chunk).flatMap { w.process(it.toFloatArray()) }
    }

    @Test
    fun cutsOneWindowPerTap() {
        val ws = windows(1024)
        assertEquals(2, ws.size)
        for (w in ws) {
            assertEquals(RATE / 100, w.onsetIndex)
            assertEquals(RATE / 100 + RATE * 80 / 1000, w.samples.size)
        }
    }

    @Test
    fun windowsMatchTheSourceAudio() {
        val w = windows(997).first()
        val start = (w.absoluteOnset - w.onsetIndex).toInt()
        for (i in w.samples.indices) assertEquals(audio[start + i].toDouble(), w.samples[i].toDouble(), 0.0)
    }

    @Test
    fun windowsScoreLikeTheirTaps() {
        val (solid, hollow) = windows(512).map { TapFeatureExtractor.extract(it.samples, RATE, it.onsetIndex) }
        assertTrue(hollow.decayMs > 3 * solid.decayMs)
    }
}
