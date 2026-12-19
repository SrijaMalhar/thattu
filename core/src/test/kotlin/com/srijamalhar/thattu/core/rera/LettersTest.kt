package com.srijamalhar.thattu.core.rera

import com.srijamalhar.thattu.core.evidence.EvidenceHash
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.TestKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class LettersTest {

    private fun rec(kind: TestKind, value: Double, location: String) = EvidenceRecord(
        "id-$location", Instant.parse("2026-12-20T10:00:00Z"), "Bathroom", location, kind,
        Measurement(value, when (kind) { TestKind.TAP -> "p_hollow"; TestKind.CRACK -> "mm"; TestKind.PONDING -> "ponds"; else -> "mm/m" }), "test", null, 0.9, 0.5,
        emptyList(), "test", "0.1.0", EvidenceHash.GENESIS,
    )

    private val records = listOf(
        rec(TestKind.TAP, 0.95, "Tile B3"),
        rec(TestKind.TAP, 0.10, "Tile A1"),
        rec(TestKind.DRAIN, 4.2, "Floor by the drain"),
        rec(TestKind.DRAIN, -3.0, "Shower area"),
        rec(TestKind.DRAIN, 15.0, "Balcony"),
    )
    private val claim = DefectClaim(LocalDate.of(2025, 3, 1), LocalDate.of(2026, 12, 20))

    @Test
    fun onlyRealDefectsAreListed() {
        val d = ReraLetters.defects(records)
        assertEquals(3, d.size)
        assertTrue(d[0].contains("Tile B3") && d[0].contains("95%"))
        assertTrue(d[1].contains("too flat") && d[1].contains("4.2"))
        assertTrue(d[2].contains("wrong way") && d[2].contains("3.0"))
    }

    @Test
    fun cracksAndPondingAreListed() {
        val d = ReraLetters.defects(
            listOf(rec(TestKind.CRACK, 1.4, "Wall by window"), rec(TestKind.CRACK, 0.05, "Hairline"), rec(TestKind.PONDING, 1.0, "Balcony floor"), rec(TestKind.PONDING, 0.0, "Bath floor")),
        )
        assertEquals(2, d.size)
        assertTrue(d[0].contains("1.4 mm") && d[0].contains("slight"))
        assertTrue(d[1].startsWith("Water pools"))
    }

    @Test
    fun noticeCarriesDatesAndPlaceholders() {
        val n = ReraLetters.notice(FlatDetails(flat = "B-402"), claim, records, "a".repeat(64))
        assertTrue(n.contains("Flat: B-402"))
        assertTrue(n.contains("[Promoter / builder name]"))
        assertTrue(n.contains("by 2027-01-19"))
        assertTrue(n.contains("1. Hollow-sounding tile"))
    }

    @Test
    fun complaintMentionsTheFailedRescan() {
        val c = ReraLetters.complaint(FlatDetails(), claim.withRescan(RescanResult.NOT_FIXED, LocalDate.of(2027, 1, 20)), records, "b".repeat(64))
        assertTrue(c.contains("A re-scan on 2027-01-20 found the defects still present."))
        assertTrue(c.contains("not legal advice"))
    }

    @Test
    fun emptyEvidenceSaysSo() {
        val n = ReraLetters.notice(FlatDetails(), claim, emptyList(), EvidenceHash.GENESIS)
        assertTrue(n.contains("[No defects recorded yet.]"))
        assertFalse(n.lines().any { it.startsWith("1. ") })
    }

    @Test
    fun kannadaNoticeListsTheSameDefectsWithTheSameNumbers() {
        val all = records + listOf(rec(TestKind.CRACK, 6.2, "Wall by window"), rec(TestKind.PONDING, 1.0, "Balcony floor"))
        val en = ReraLetters.defects(all)
        val kn = ReraLetters.defects(all, LetterLanguage.KANNADA)
        assertEquals(en.size, kn.size)
        assertTrue(kn[0].startsWith("ಟೊಳ್ಳು") && kn[0].contains("95%") && kn[0].contains("Tile B3"))
        assertTrue(kn[1].contains("4.2"))
        assertTrue(kn[2].contains("3.0") && kn[2].contains("ತಪ್ಪು"))
        assertTrue(kn[3].startsWith("ಬಿರುಕು") && kn[3].contains("6.2") && kn[3].contains("ಮಧ್ಯಮ"))
        assertTrue(kn[4].contains("Balcony floor"))
    }

    @Test
    fun kannadaNoticeCarriesDatesHeadAndKannadaPlaceholders() {
        val n = ReraLetters.notice(FlatDetails(flat = "B-402"), claim, records, "a".repeat(64), LetterLanguage.KANNADA)
        assertTrue(n.contains("ಫ್ಲ್ಯಾಟ್: B-402"))
        assertTrue(n.contains("[ಪ್ರವರ್ತಕ / ಬಿಲ್ಡರ್ ಹೆಸರು]"))
        assertTrue(n.contains("14(3)"))
        assertTrue(n.contains("2027-01-19 ರೊಳಗೆ"))
        assertTrue(n.contains("a".repeat(32)) && !n.contains("a".repeat(33)))
        assertTrue(n.contains("1. ಟೊಳ್ಳು"))
        assertFalse(n.contains("Notice of defects"))
    }
}
