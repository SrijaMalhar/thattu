package com.srijamalhar.thattu.data.db

import com.srijamalhar.thattu.core.evidence.EvidenceHash
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.TestKind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class EvidenceEntityTest {

    private val record = EvidenceRecord(
        id = "r1",
        capturedAt = Instant.parse("2026-12-16T10:00:00Z"),
        room = "Kitchen",
        location = "Tile A1",
        kind = TestKind.TAP,
        measurement = Measurement(0.91, "p_hollow"),
        method = "tap test",
        calibration = "3 taps on a solid reference tile",
        measurementConfidence = 0.95,
        defectConfidence = 0.91,
        mediaSha256 = listOf("ab", "cd"),
        device = "iQOO 16",
        appVersion = "0.1.0",
        previousHash = EvidenceHash.GENESIS,
    )

    @Test
    fun roundTripKeepsTheRecordAndItsHash() {
        val back = EvidenceEntity.from(record, seq = 0, hash = EvidenceHash.of(record)).toRecord()
        assertEquals(record, back)
        assertEquals(EvidenceHash.of(record), EvidenceHash.of(back))
    }

    @Test
    fun emptyMediaAndMissingMeasurementSurvive() {
        val bare = record.copy(mediaSha256 = emptyList(), measurement = null, calibration = null)
        assertEquals(bare, EvidenceEntity.from(bare, seq = 3, hash = EvidenceHash.of(bare)).toRecord())
    }
}
