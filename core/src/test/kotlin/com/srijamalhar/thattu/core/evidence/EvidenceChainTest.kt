package com.srijamalhar.thattu.core.evidence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class EvidenceChainTest {

    private fun record(id: String, previous: String, value: Double = 0.9) = EvidenceRecord(
        id = id,
        capturedAt = Instant.parse("2026-12-16T10:00:00Z"),
        room = "Kitchen",
        location = "Tile A$id",
        kind = TestKind.TAP,
        measurement = Measurement(value, "p_hollow"),
        method = "tap test",
        calibration = "solid reference A1",
        measurementConfidence = 0.9,
        defectConfidence = value,
        mediaSha256 = emptyList(),
        device = "test",
        appVersion = "0.1.0",
        previousHash = previous,
    )

    private fun chainOf(n: Int): EvidenceChain {
        val chain = EvidenceChain()
        repeat(n) { chain.append(record("$it", chain.head)) }
        return chain
    }

    @Test
    fun hashIsSha256Hex() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            EvidenceHash.sha256Hex(ByteArray(0)),
        )
        assertEquals(64, EvidenceHash.of(record("x", EvidenceHash.GENESIS)).length)
    }

    @Test
    fun intactChainVerifies() {
        assertNull(chainOf(4).firstBrokenLink())
    }

    @Test
    fun editedRecordBreaksTheNextLink() {
        val records = chainOf(4).records.toMutableList()
        records[1] = records[1].copy(defectConfidence = 0.1)
        assertEquals(2, EvidenceChain(records).firstBrokenLink())
    }

    @Test
    fun removedRecordIsDetected() {
        val records = chainOf(4).records.toMutableList()
        records.removeAt(2)
        assertEquals(2, EvidenceChain(records).firstBrokenLink())
    }

    @Test(expected = IllegalArgumentException::class)
    fun appendRejectsWrongPrevious() {
        chainOf(2).append(record("bad", EvidenceHash.GENESIS))
    }

    @Test
    fun anyFieldChangesTheHash() {
        val a = record("1", EvidenceHash.GENESIS)
        assertNotEquals(EvidenceHash.of(a), EvidenceHash.of(a.copy(room = "Bathroom")))
    }
}
