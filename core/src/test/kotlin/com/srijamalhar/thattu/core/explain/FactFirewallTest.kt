package com.srijamalhar.thattu.core.explain

import com.srijamalhar.thattu.core.evidence.EvidenceChain
import com.srijamalhar.thattu.core.evidence.EvidenceHash
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.TestKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.random.Random

class FactFirewallTest {

    private val chain = EvidenceChain(emptyList()).apply {
        fun add(id: String, day: String, room: String, kind: TestKind, value: Double, unit: String, defect: Double) {
            append(
                EvidenceRecord(
                    id = id, capturedAt = Instant.parse("${day}T10:00:00Z"), room = room, location = "Tile B2", kind = kind,
                    measurement = Measurement(value, unit), method = "test", calibration = null,
                    measurementConfidence = 0.9, defectConfidence = defect, mediaSha256 = emptyList(),
                    device = "test", appVersion = "test", previousHash = head,
                ),
            )
        }
        add("r1", "2026-12-18", "Bathroom", TestKind.TAP, 0.93, "p_hollow", 0.93)
        add("r2", "2026-12-18", "Bathroom", TestKind.DRAIN, -0.42, "deg", 0.8)
        add("r3", "2026-12-19", "Bedroom", TestKind.CRACK, 1.6, "mm", 0.75)
    }
    private val records = chain.records
    private val head = chain.head

    /** A faithful explanation, in the shape Tikki would write it. */
    private val faithful =
        "On 2026-12-18 the bathroom tile B2 sounded hollow (93% likely) and the floor falls -0.42 degrees away from the drain. " +
            "On 2026-12-19 a 1.6 mm crack was measured in the bedroom. 3 findings, 3 of them defects. " +
            "Under RERA Section 14(3) the builder must fix them within 30 days. Evidence head ${head.take(16)}."

    @Test
    fun aFaithfulExplanationPassesAndEveryClaimHasASource() {
        val r = FactFirewall.check(faithful, records)
        assertTrue("unsupported: ${r.unsupported}", r.accepted)
        val crack = r.claims.first { it.text == "1.6" }
        assertEquals("r3", crack.source?.recordId)
        assertEquals(FactFirewall.Source.Kind.HASH, r.claims.first { it.text == head.take(16) }.source?.kind)
    }

    @Test
    fun anInventedNumberIsRejected() {
        val r = FactFirewall.check(faithful.replace("1.6 mm", "0.6 mm"), records)
        assertFalse(r.accepted)
        assertEquals(listOf("0.6"), r.unsupported)
    }

    @Test
    fun aShiftedDateOrAForgedHashIsRejected() {
        assertEquals(listOf("2026-12-17"), FactFirewall.check(faithful.replace("2026-12-18", "2026-12-17"), records).unsupported)
        val forged = head.take(15) + (if (head[15] == 'a') 'b' else 'a')
        assertFalse(FactFirewall.check(faithful.replace(head.take(16), forged), records).accepted)
    }

    @Test
    fun translatedDigitsAreCheckedToo() {
        // ೧.೬ is 1.6 in Kannada digits; ೦.೬ (0.6) is a changed fact.
        assertTrue(FactFirewall.check("ಬಿರುಕು ೧.೬ mm", records).accepted)
        assertEquals(listOf("0.6"), FactFirewall.check("ಬಿರುಕು ೦.೬ mm", records).unsupported)
        assertTrue(FactFirewall.check("दरार १.६ mm, ९३%", records).accepted)
    }

    @Test
    fun fuzzEveryInjectedWrongFactIsCaught() {
        // 1,000 random single-fact corruptions of a faithful text: a number, a date or a hash character.
        val allowed = FactFirewall.allowed(records).keys
        val rnd = Random(20261220)
        var caught = 0
        val trials = 1000
        repeat(trials) {
            val corrupted = when (rnd.nextInt(3)) {
                0 -> {
                    val target = listOf("1.6", "0.42", "93").random(rnd)
                    var wrong: String
                    do {
                        wrong = FactFirewall.canonical("%.${rnd.nextInt(0, 3)}f".format(rnd.nextDouble(0.0, 200.0)))
                    } while (wrong in allowed || wrong == target)
                    faithful.replaceFirst(target, wrong)
                }
                1 -> {
                    val day = rnd.nextInt(1, 29).toString().padStart(2, '0')
                    val wrong = "2026-11-$day"
                    faithful.replaceFirst("2026-12-18", wrong)
                }
                else -> {
                    val i = rnd.nextInt(16)
                    val c = head[i]
                    val other = "0123456789abcdef".filter { it != c }.random(rnd)
                    faithful.replace(head.take(16), head.take(16).replaceRange(i, i + 1, other.toString()))
                }
            }
            if (!FactFirewall.check(corrupted, records).accepted) caught++
        }
        assertEquals("every corrupted text must be rejected", trials, caught)
    }

    @Test
    fun statuteAndCountsAreAllowedButOnlyThose() {
        assertTrue(FactFirewall.check("Section 14(3), 30 days, 5 years, 2016 Act", records).accepted)
        assertFalse(FactFirewall.check("Section 18 gives you 45 days", records).accepted)
        assertEquals(EvidenceHash.GENESIS.length, 64)
    }
}
