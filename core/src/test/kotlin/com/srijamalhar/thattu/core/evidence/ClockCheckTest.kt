package com.srijamalhar.thattu.core.evidence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class ClockCheckTest {

    private val t0 = Instant.parse("2026-12-20T10:00:00Z")

    private fun rec(i: Int, at: Instant) = EvidenceRecord(
        "r$i", at, "Bathroom", "Tile $i", TestKind.TAP, Measurement(0.2, "p_hollow"), "test", null, 0.9, 0.2,
        emptyList(), "test", "0.1.0", EvidenceHash.GENESIS,
    )

    @Test
    fun anHonestInspectionHasNoIssues() {
        val records = (0 until 5).map { rec(it, t0.plusSeconds(it * 60L)) }
        assertTrue(ClockCheck.inspect(records, now = t0.plusSeconds(3_600)).isEmpty())
    }

    @Test
    fun aClockSetBackMidwayIsCaughtAtTheRecordAfterIt() {
        val records = listOf(
            rec(0, t0),
            rec(1, t0.plusSeconds(600)),
            rec(2, t0.minus(Duration.ofDays(40))), // clock wound back to look like an earlier inspection
            rec(3, t0.minus(Duration.ofDays(40)).plusSeconds(60)),
        )
        val issues = ClockCheck.inspect(records, now = t0.plusSeconds(3_600))
        assertEquals(listOf(2, 3), issues.map { it.index })
        assertTrue(issues.all { it.kind == ClockIssueKind.STEPS_BACK })
        assertEquals(Duration.ofDays(40).plusSeconds(600), issues.first().by)
    }

    @Test
    fun smallNetworkTimeCorrectionsAreTolerated() {
        val records = listOf(rec(0, t0), rec(1, t0.minusSeconds(30)), rec(2, t0.plusSeconds(10)))
        assertTrue(ClockCheck.inspect(records, now = t0.plusSeconds(60)).isEmpty())
    }

    @Test
    fun aRecordFromTheFutureIsCaught() {
        val records = listOf(rec(0, t0), rec(1, t0.plus(Duration.ofDays(30))))
        val issues = ClockCheck.inspect(records, now = t0.plusSeconds(3_600))
        assertEquals(1, issues.size)
        assertEquals(ClockIssueKind.IN_THE_FUTURE, issues.single().kind)
        assertEquals(1, issues.single().index)
    }
}
