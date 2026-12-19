package com.srijamalhar.thattu.core.society

import com.srijamalhar.thattu.core.evidence.EvidenceHash
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.TestKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SocietySummaryTest {

    private var n = 0

    private fun rec(kind: TestKind, value: Double, location: String, day: Int = 0): EvidenceRecord {
        n++
        val unit = when (kind) { TestKind.TAP -> "p_hollow"; TestKind.DRAIN -> "mm/m"; else -> "mm" }
        return EvidenceRecord(
            "r$n", Instant.parse("2026-12-01T10:00:00Z").plusSeconds(day * 86_400L), "Bathroom", location, kind,
            Measurement(value, unit), "test", null, 0.9, 0.5, emptyList(), "test", "0.2.0", EvidenceHash.GENESIS,
        )
    }

    /** Same scenario as docs/demo/test/society.test.js. */
    private fun building(): Map<String, List<EvidenceRecord>> = mapOf(
        "A-101" to listOf(rec(TestKind.DRAIN, 4.0, "Shower"), rec(TestKind.TAP, 0.9, "Tile B2")),
        "A-102" to listOf(rec(TestKind.DRAIN, 6.0, "Shower"), rec(TestKind.TAP, 0.1, "Tile B2")),
        "A-201" to listOf(rec(TestKind.DRAIN, -2.0, "Shower"), rec(TestKind.CRACK, 6.5, "Hall wall")),
        "A-202" to listOf(rec(TestKind.DRAIN, 14.0, "Shower"), rec(TestKind.TAP, 0.95, "Tile A1"), rec(TestKind.TAP, 0.05, "Tile A1", day = 40)),
        "A-301" to listOf(rec(TestKind.DRAIN, 12.0, "Shower")),
    )

    @Test
    fun worstFlatsComeFirstAndRepairsDropOut() {
        val s = SocietySummary.of(building(), intact = mapOf("A-102" to false))
        assertEquals(listOf("A-201", "A-101", "A-102", "A-202", "A-301"), s.flats.map { it.flat })
        assertTrue(s.flats.first().needsEngineer)
        assertEquals(0, s.flats.single { it.flat == "A-202" }.defects.size) // tile re-scanned after repair
        assertFalse(s.flats.single { it.flat == "A-102" }.intact)
        assertEquals(4, s.totalDefects) // A-102's defect is not counted: its report failed its checks
    }

    @Test
    fun aDefectInMostFlatsIsABuildingPattern() {
        val s = SocietySummary.of(building())
        assertEquals(1, s.patterns.size)
        val p = s.patterns.single()
        assertEquals(TestKind.DRAIN, p.kind)
        assertEquals(3, p.flatsWithDefect)
        assertEquals(5, p.flatsTested)
        assertEquals(0.6, p.share, 1e-12)
    }

    @Test
    fun aTamperedReportDoesNotCountTowardAPattern() {
        val s = SocietySummary.of(building(), intact = mapOf("A-101" to false))
        assertTrue(s.patterns.isEmpty()) // drains: 2 of 4 trusted flats is not enough
    }

    @Test
    fun twoFlatsAreNotAPattern() {
        val s = SocietySummary.of(building().filterKeys { it in setOf("A-101", "A-102") })
        assertTrue(s.patterns.isEmpty())
    }
}
