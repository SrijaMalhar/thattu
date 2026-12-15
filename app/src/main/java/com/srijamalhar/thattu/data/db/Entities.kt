package com.srijamalhar.thattu.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.TestKind
import java.time.Instant

/** One row per evidence record. [seq] keeps chain order; [hash] is stored for quick display, never trusted. */
@Entity(tableName = "evidence", indices = [Index(value = ["seq"], unique = true)])
data class EvidenceEntity(
    @PrimaryKey val id: String,
    val seq: Int,
    val capturedAt: String,
    val room: String,
    val location: String,
    val kind: String,
    val measurementValue: Double?,
    val measurementUnit: String?,
    val method: String,
    val calibration: String?,
    val measurementConfidence: Double,
    val defectConfidence: Double,
    val mediaSha256: String,
    val device: String,
    val appVersion: String,
    val previousHash: String,
    val hash: String,
) {
    fun toRecord() = EvidenceRecord(
        id = id,
        capturedAt = Instant.parse(capturedAt),
        room = room,
        location = location,
        kind = TestKind.valueOf(kind),
        measurement = if (measurementValue != null && measurementUnit != null) Measurement(measurementValue, measurementUnit) else null,
        method = method,
        calibration = calibration,
        measurementConfidence = measurementConfidence,
        defectConfidence = defectConfidence,
        mediaSha256 = if (mediaSha256.isEmpty()) emptyList() else mediaSha256.split(","),
        device = device,
        appVersion = appVersion,
        previousHash = previousHash,
    )

    companion object {
        fun from(record: EvidenceRecord, seq: Int, hash: String) = EvidenceEntity(
            id = record.id,
            seq = seq,
            capturedAt = record.capturedAt.toString(),
            room = record.room,
            location = record.location,
            kind = record.kind.name,
            measurementValue = record.measurement?.value,
            measurementUnit = record.measurement?.unit,
            method = record.method,
            calibration = record.calibration,
            measurementConfidence = record.measurementConfidence,
            defectConfidence = record.defectConfidence,
            mediaSha256 = record.mediaSha256.joinToString(","),
            device = record.device,
            appVersion = record.appVersion,
            previousHash = record.previousHash,
            hash = hash,
        )
    }
}

/** A defect notice served to the builder, tracked against the RERA 14(3) clock. Dates are ISO yyyy-mm-dd. */
@Entity(tableName = "claims")
data class ClaimEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val possessionOn: String,
    val noticeServedOn: String,
    val rescan: String? = null,
    val rescanOn: String? = null,
)
