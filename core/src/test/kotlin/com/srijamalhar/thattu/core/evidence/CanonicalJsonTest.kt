package com.srijamalhar.thattu.core.evidence

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class CanonicalJsonTest {

    private val record = EvidenceRecord(
        id = "r1",
        capturedAt = Instant.parse("2026-12-16T10:15:30Z"),
        room = "Bathroom",
        location = "Tile C3",
        kind = TestKind.TAP,
        measurement = Measurement(0.92, "p_hollow"),
        method = "tap test, 5 taps",
        calibration = null,
        measurementConfidence = 0.95,
        defectConfidence = 0.92,
        mediaSha256 = listOf("ab", "cd"),
        device = "iQOO 16",
        appVersion = "0.1.0",
        previousHash = "0".repeat(64),
    )

    @Test
    fun keysAreSortedAndCompact() {
        val expected = "{\"app_version\":\"0.1.0\",\"calibration\":null,\"captured_at\":\"2026-12-16T10:15:30Z\"," +
            "\"defect_confidence\":0.92,\"device\":\"iQOO 16\",\"id\":\"r1\",\"kind\":\"TAP\",\"location\":\"Tile C3\"," +
            "\"measurement\":{\"unit\":\"p_hollow\",\"value\":0.92},\"measurement_confidence\":0.95," +
            "\"media_sha256\":[\"ab\",\"cd\"],\"method\":\"tap test, 5 taps\",\"previous_hash\":\"${"0".repeat(64)}\"," +
            "\"room\":\"Bathroom\"}"
        assertEquals(expected, CanonicalJson.encode(record))
    }

    @Test
    fun sameRecordGivesSameBytes() {
        assertEquals(CanonicalJson.encode(record), CanonicalJson.encode(record.copy()))
    }

    @Test
    fun numbersAreStable() {
        assertEquals("0.1", CanonicalJson.num(0.1))
        assertEquals("17.455065", CanonicalJson.num(17.4550649))
        assertEquals("3", CanonicalJson.num(3.0))
        assertEquals("0", CanonicalJson.num(-0.0))
    }

    @Test
    fun stringsAreEscaped() {
        assertEquals("\"a\\\"b\\\\c\\n\"", CanonicalJson.str("a\"b\\c\n"))
    }
}
