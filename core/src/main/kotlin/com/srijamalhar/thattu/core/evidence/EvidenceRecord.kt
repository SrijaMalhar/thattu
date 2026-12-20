package com.srijamalhar.thattu.core.evidence

import java.time.Instant

enum class TestKind { TAP, SLOPE, DRAIN, PONDING, CRACK, DAMP, PHOTO, NOTE, WITNESS }

data class Measurement(val value: Double, val unit: String)

/**
 * One finding, exactly as captured. Records are never edited: a re-scan or a repair check
 * appends a new record that points back to the one it follows.
 */
data class EvidenceRecord(
    val id: String,
    val capturedAt: Instant,
    val room: String,
    val location: String,
    val kind: TestKind,
    val measurement: Measurement?,
    /** How the reading was taken, e.g. "tap test, 5 taps, solid reference on tile B2". */
    val method: String,
    val calibration: String?,
    /** Did the phone capture a clean reading? 0..1 */
    val measurementConfidence: Double,
    /** How strongly the reading points to a real defect? 0..1 */
    val defectConfidence: Double,
    /** SHA-256 of every photo or audio file attached, hex encoded. */
    val mediaSha256: List<String>,
    val device: String,
    val appVersion: String,
    /** Hash of the record before this one in the flat's evidence chain. */
    val previousHash: String,
) {
    init {
        require(measurementConfidence in 0.0..1.0) { "measurementConfidence must be within 0..1" }
        require(defectConfidence in 0.0..1.0) { "defectConfidence must be within 0..1" }
    }
}
