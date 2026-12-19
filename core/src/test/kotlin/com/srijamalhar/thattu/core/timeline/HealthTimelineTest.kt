package com.srijamalhar.thattu.core.timeline

import com.srijamalhar.thattu.core.evidence.EvidenceHash
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.TestKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class HealthTimelineTest {

    private var n = 0

    private fun rec(day: Int, kind: TestKind, location: String, value: Double, room: String = "Bathroom"): EvidenceRecord {
        n++
        val unit = when (kind) { TestKind.TAP -> "p_hollow"; TestKind.DRAIN -> "mm/m"; else -> "mm" }
        return EvidenceRecord(
            "r$n", Instant.parse("2026-12-01T10:00:00Z").plusSeconds(day * 86_400L), room, location, kind,
            Measurement(value, unit), "test", null, 0.9, 0.5, emptyList(), "test", "0.1.0", EvidenceHash.GENESIS,
        )
    }

    private fun changeOf(spots: List<SpotHistory>, location: String) = spots.single { it.location == location }.change

    @Test
    fun repairsGrowthAndNewDefectsAreTold() {
        val records = listOf(
            rec(0, TestKind.TAP, "Tile B3", 0.95), rec(35, TestKind.TAP, "Tile B3", 0.10),        // repaired
            rec(0, TestKind.TAP, "Tile A1", 0.92), rec(35, TestKind.TAP, "Tile A1", 0.90),        // still hollow
            rec(0, TestKind.TAP, "Tile C2", 0.05), rec(35, TestKind.TAP, "Tile C2", 0.88),        // new
            rec(0, TestKind.CRACK, "Wall by window", 0.6), rec(60, TestKind.CRACK, "Wall by window", 1.1), // grew
            rec(0, TestKind.CRACK, "Door frame", 0.5), rec(60, TestKind.CRACK, "Door frame", 0.6),          // within noise
            rec(0, TestKind.DRAIN, "Floor by the drain", 4.0), rec(35, TestKind.DRAIN, "Floor by the drain", 14.0),
            rec(0, TestKind.TAP, "Tile A2", 0.05),
        )
        val spots = HealthTimeline.spots(records)
        assertEquals(Change.FIXED, changeOf(spots, "Tile B3"))
        assertEquals(Change.STILL_DEFECTIVE, changeOf(spots, "Tile A1"))
        assertEquals(Change.NEW_DEFECT, changeOf(spots, "Tile C2"))
        assertEquals(Change.WORSENED, changeOf(spots, "Wall by window"))
        assertEquals(Change.STILL_DEFECTIVE, changeOf(spots, "Door frame"))
        assertEquals(Change.FIXED, changeOf(spots, "Floor by the drain"))
        assertEquals(Change.OK, changeOf(spots, "Tile A2"))
        assertEquals(Change.OK, spots.last().change)
    }

    @Test
    fun readingsAreKeptOldestFirst() {
        val spots = HealthTimeline.spots(listOf(rec(10, TestKind.TAP, "Tile B1", 0.2), rec(2, TestKind.TAP, "Tile B1", 0.9)))
        assertEquals(listOf(0.9, 0.2), spots.single().readings.map { it.measurement!!.value })
        assertEquals(Change.FIXED, spots.single().change)
    }

    @Test
    fun tenancySeparatesOldDamageFromNew() {
        val moveIn = listOf(rec(0, TestKind.TAP, "Tile B3", 0.9), rec(0, TestKind.CRACK, "Hall wall", 0.4, room = "Hall"))
        val moveOut = listOf(
            rec(300, TestKind.TAP, "Tile B3", 0.93),
            rec(300, TestKind.CRACK, "Hall wall", 0.5, room = "Hall"),
            rec(300, TestKind.TAP, "Tile A1", 0.85),
            rec(300, TestKind.TAP, "Tile C1", 0.1),
        )
        val findings = HealthTimeline.tenancy(moveIn, moveOut).associateBy { it.location }
        assertEquals(3, findings.size)
        assertEquals(TenancyStatus.PRE_EXISTING, findings.getValue("Tile B3").status)
        assertEquals(TenancyStatus.PRE_EXISTING, findings.getValue("Hall wall").status)
        assertEquals(TenancyStatus.NEW_DURING_TENANCY, findings.getValue("Tile A1").status)
    }

    @Test
    fun aCrackThatWidenedDuringTheTenancyIsChargeable() {
        val moveIn = listOf(rec(0, TestKind.CRACK, "Hall wall", 0.4, room = "Hall"), rec(0, TestKind.CRACK, "Door frame", 0.5))
        val moveOut = listOf(rec(300, TestKind.CRACK, "Hall wall", 1.2, room = "Hall"), rec(300, TestKind.CRACK, "Door frame", 0.6))
        val findings = HealthTimeline.tenancy(moveIn, moveOut).associateBy { it.location }
        assertEquals(TenancyStatus.WORSENED_DURING_TENANCY, findings.getValue("Hall wall").status)
        assertEquals(0.4, findings.getValue("Hall wall").moveIn!!.measurement!!.value, 0.0)
        assertTrue(findings.getValue("Hall wall").chargeable)
        assertEquals(TenancyStatus.PRE_EXISTING, findings.getValue("Door frame").status)
        assertFalse(findings.getValue("Door frame").chargeable)
    }

    @Test
    fun onlyTheLatestReadingOfASpotCountsAndChargeableComesFirst() {
        val moveIn = listOf(rec(0, TestKind.TAP, "Tile B3", 0.9))
        val moveOut = listOf(
            rec(300, TestKind.TAP, "Tile A1", 0.95), rec(301, TestKind.TAP, "Tile A1", 0.2), // re-tested: solid after all
            rec(300, TestKind.TAP, "Tile B3", 0.9),
            rec(300, TestKind.TAP, "Tile C1", 0.4), rec(301, TestKind.TAP, "Tile C1", 0.85),
        )
        val findings = HealthTimeline.tenancy(moveIn, moveOut)
        assertEquals(listOf("Tile C1", "Tile B3"), findings.map { it.location })
        assertEquals(TenancyStatus.NEW_DURING_TENANCY, findings.first().status)
    }

    @Test
    fun recordsSplitAtTheMoveOutScan() {
        val records = listOf(rec(0, TestKind.TAP, "Tile A1", 0.1), rec(299, TestKind.TAP, "Tile A1", 0.1), rec(300, TestKind.TAP, "Tile A1", 0.9))
        val (moveIn, moveOut) = HealthTimeline.splitAt(records, Instant.parse("2026-12-01T10:00:00Z").plusSeconds(300 * 86_400L))
        assertEquals(2, moveIn.size)
        assertEquals(listOf(0.9), moveOut.map { it.measurement!!.value })
    }
}
