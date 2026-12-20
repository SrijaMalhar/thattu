package com.srijamalhar.thattu.core.inspection

import com.srijamalhar.thattu.core.evidence.EvidenceHash
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.TestKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class RoomPlanTest {

    private val t0 = Instant.parse("2026-12-20T10:00:00Z")

    private fun record(room: String, kind: TestKind, defect: Double, minutes: Long = 0) = EvidenceRecord(
        id = "$room-$kind-$minutes",
        capturedAt = t0.plusSeconds(minutes * 60),
        room = room,
        location = "Tile B2",
        kind = kind,
        measurement = null,
        method = "test",
        calibration = null,
        measurementConfidence = 0.9,
        defectConfidence = defect,
        mediaSha256 = emptyList(),
        device = "test",
        appVersion = "test",
        previousHash = EvidenceHash.GENESIS,
    )

    @Test
    fun wetRoomsGetSlopeAndPondingDryRoomsDoNot() {
        for (wet in listOf(RoomType.BATHROOM, RoomType.BALCONY)) {
            assertTrue(InspectionStep.PONDING in RoomPlan.steps(wet))
            assertTrue(InspectionStep.SLOPE_TO_DRAIN in RoomPlan.steps(wet))
        }
        assertFalse(InspectionStep.PONDING in RoomPlan.steps(RoomType.BEDROOM))
        assertEquals(InspectionStep.TAP_TILES, RoomPlan.steps(RoomType.LIVING).first())
        RoomType.values().forEach { assertTrue(InspectionStep.WALL_CRACKS in RoomPlan.steps(it)) }
    }

    @Test
    fun stepsTickOffFromTheEvidenceChain() {
        val records = listOf(
            record("Bathroom", TestKind.TAP, 0.9, 1),
            record("Bathroom", TestKind.TAP, 0.1, 2),
            record("Bathroom", TestKind.DRAIN, 0.5, 3),
        )
        val card = RoomPlan.card(RoomType.BATHROOM, records, since = t0)
        assertEquals(listOf(2, 1, 0, 0), card.steps.map { it.records })
        assertFalse(card.complete)
        assertEquals(InspectionStep.PONDING, card.next)
    }

    @Test
    fun otherRoomsAndOlderScansDoNotCount() {
        val records = listOf(
            record("Kitchen", TestKind.TAP, 0.9, 5),
            record("Bedroom", TestKind.TAP, 0.9, -60),
            record("Bedroom", TestKind.PONDING, 0.9, 5),
        )
        val card = RoomPlan.card(RoomType.BEDROOM, records, since = t0)
        assertTrue(card.steps.none { it.done })
        assertTrue("a ponding record is not part of a bedroom check", card.findings.isEmpty())
    }

    @Test
    fun roomCardListsWorstFindingsFirst() {
        val records = listOf(
            record("Balcony", TestKind.TAP, 0.1, 1),
            record("Balcony", TestKind.CRACK, 0.5, 2),
            record("Balcony", TestKind.TAP, 0.95, 3),
            record("Balcony", TestKind.DRAIN, 0.8, 4),
            record("Balcony", TestKind.PONDING, 0.85, 5),
        )
        val card = RoomPlan.card(RoomType.BALCONY, records, since = t0)
        assertTrue(card.complete)
        assertNull(card.next)
        assertEquals(3, card.defects)
        assertEquals(1, card.checks)
        assertEquals(listOf(Severity.DEFECT, Severity.DEFECT, Severity.DEFECT, Severity.CHECK, Severity.OK), card.findings.map { it.severity })
        assertEquals("newest defect first", TestKind.PONDING, card.findings.first().record.kind)
    }

    @Test
    fun severityBandsMatchTheVerdictThresholds() {
        assertEquals(Severity.DEFECT, RoomPlan.severity(record("Kitchen", TestKind.TAP, 0.7)))
        assertEquals(Severity.CHECK, RoomPlan.severity(record("Kitchen", TestKind.TAP, 0.3)))
        assertEquals(Severity.OK, RoomPlan.severity(record("Kitchen", TestKind.TAP, 0.29)))
    }
}
