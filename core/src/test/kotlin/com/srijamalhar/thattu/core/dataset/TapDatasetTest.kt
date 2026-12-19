package com.srijamalhar.thattu.core.dataset

import com.srijamalhar.thattu.core.acoustic.TapDetector
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

class TapDatasetTest {

    companion object {
        /**
         * Two clicks in quiet background, 1.5 s at 48 kHz. Fixed formula, no random numbers, so
         * ml/tests/test_wav_fixture.py can check the Python loader against the same file.
         */
        fun fixtureAudio(): FloatArray {
            val rate = 48_000
            return FloatArray(rate * 3 / 2) { i ->
                var v = 0.002 * sin(2 * PI * 50 * i / rate)
                for (at in intArrayOf(rate * 3 / 10, rate)) {
                    val t = (i - at).toDouble() / rate
                    if (t >= 0) v += 0.6 * exp(-t / 0.004) * sin(2 * PI * 3000 * t)
                }
                v.toFloat()
            }
        }
    }

    @Test
    fun wavRoundTripKeepsEverySampleWithinOneStep() {
        val audio = fixtureAudio()
        val (back, rate) = WavFile.decode(WavFile.encode(audio, 48_000))
        assertEquals(48_000, rate)
        assertEquals(audio.size, back.size)
        for (i in audio.indices) assertTrue("sample $i", abs(audio[i] - back[i]) <= 1f / 32767)
        assertEquals(2, TapDetector(48_000).detect(back).size)
    }

    @Test
    fun wavHeaderIsStandardAndClipsOutOfRangeSamples() {
        val bytes = WavFile.encode(floatArrayOf(0f, 2f, -2f), 48_000)
        assertEquals(44 + 6, bytes.size)
        assertEquals("RIFF", String(bytes, 0, 4))
        assertEquals("data", String(bytes, 36, 4))
        assertArrayEquals(floatArrayOf(0f, 1f, -1f), WavFile.decode(bytes).first, 0f)
    }

    @Test
    fun theCommittedFixtureIsWhatTheEncoderWrites() {
        val expected = javaClass.getResource("/parity/taps.wav")!!.readBytes()
        assertArrayEquals(expected, WavFile.encode(fixtureAudio(), 48_000))
    }

    @Test
    fun recordingsAreNamedByTheProtocolAndParseBack() {
        val r = RecordingInfo(TapLabel.HOLLOW, "Vitrified", "Master Bath", "B3", LocalDate.of(2026, 12, 19), 7)
        assertEquals("hollow/vitrified_master-bath_b3_2026-12-19.wav", r.path)
        assertEquals(r.copy(floor = "vitrified", room = "master-bath", tile = "b3", taps = 0), RecordingInfo.parse(r.path))
        assertEquals("unnamed", RecordingInfo.slug(" _ "))
        assertNull(RecordingInfo.parse("other/x_y_z_2026-12-19.wav"))
        assertNull(RecordingInfo.parse("solid/notes.txt"))
    }

    @Test
    fun progressFollowsTheProtocolMinimum() {
        fun recs(label: TapLabel, n: Int, floor: String) = List(n) { RecordingInfo(label, floor, "hall", "t$it", LocalDate.of(2026, 12, 19), 6) }
        val partial = DatasetProgress.of(recs(TapLabel.SOLID, 25, "vitrified") + recs(TapLabel.HOLLOW, 4, "Vitrified"))
        assertFalse(partial.ready)
        assertEquals(setOf("vitrified"), partial.floorTypes)
        assertEquals("Record on 2 more floor type(s).", partial.next)

        val floors = recs(TapLabel.SOLID, 10, "vitrified") + recs(TapLabel.SOLID, 10, "ceramic") + recs(TapLabel.HOLLOW, 12, "granite")
        assertEquals("Record 8 more hollow tile(s).", DatasetProgress.of(floors).next)

        val done = floors + recs(TapLabel.HOLLOW, 8, "ceramic")
        assertTrue(DatasetProgress.of(done).ready)
        assertNull(DatasetProgress.of(done).next)
    }
}
