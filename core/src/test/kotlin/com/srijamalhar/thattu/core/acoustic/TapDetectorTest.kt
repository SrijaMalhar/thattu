package com.srijamalhar.thattu.core.acoustic

import com.srijamalhar.thattu.core.acoustic.SyntheticTaps.RATE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TapDetectorTest {

    private val positionsMs = listOf(300, 900, 1500)

    private fun threeTaps() = SyntheticTaps.recording(
        totalMs = 2000,
        taps = listOf(
            positionsMs[0] to SyntheticTaps.solid(),
            positionsMs[1] to SyntheticTaps.hollow(lengthMs = 120),
            positionsMs[2] to SyntheticTaps.solid(amp = 0.2),
        ),
    )

    @Test
    fun findsEveryTapNearItsStart() {
        val onsets = TapDetector(RATE).detect(threeTaps())
        assertEquals(3, onsets.size)
        for ((i, ms) in positionsMs.withIndex()) {
            val expected = RATE * ms / 1000L
            assertTrue("onset $i off by ${onsets[i] - expected}", abs(onsets[i] - expected) <= RATE / 1000 * 2)
        }
    }

    @Test
    fun longRingIsCountedOnce() {
        val audio = SyntheticTaps.recording(1000, listOf(200 to SyntheticTaps.hollow(lengthMs = 300)))
        assertEquals(1, TapDetector(RATE).detect(audio).size)
    }

    @Test
    fun quietRoomHasNoTaps() {
        assertEquals(0, TapDetector(RATE).detect(SyntheticTaps.noise(RATE * 2)).size)
    }

    @Test
    fun chunkedStreamMatchesWholeBuffer() {
        val audio = threeTaps()
        val whole = TapDetector(RATE).detect(audio)
        val streaming = TapDetector(RATE)
        val chunked = audio.toList().chunked(1024).flatMap { streaming.process(it.toFloatArray()) }
        assertEquals(whole, chunked)
    }
}
