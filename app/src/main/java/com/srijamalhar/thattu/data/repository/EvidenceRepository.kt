package com.srijamalhar.thattu.data.repository

import com.srijamalhar.thattu.core.evidence.EvidenceChain
import com.srijamalhar.thattu.core.evidence.EvidenceHash
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.EvidenceSigner
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.ReportSeal
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.evidence.TimeAnchor
import com.srijamalhar.thattu.core.evidence.Witness
import com.srijamalhar.thattu.core.evidence.WitnessStatement
import com.srijamalhar.thattu.data.db.EvidenceDao
import com.srijamalhar.thattu.data.db.EvidenceEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/** What a test knows about a finding; the repository adds identity, time and the chain link. */
data class EvidenceDraft(
    val room: String,
    val location: String,
    val kind: TestKind,
    val measurement: Measurement?,
    val method: String,
    val calibration: String?,
    val measurementConfidence: Double,
    val defectConfidence: Double,
    val mediaSha256: List<String> = emptyList(),
)

class EvidenceRepository(
    private val dao: EvidenceDao,
    private val signer: EvidenceSigner,
    private val device: String,
    private val appVersion: String,
) {
    private val appendLock = Mutex()

    val records: Flow<List<EvidenceRecord>> = dao.observeAll().map { rows -> rows.map { it.toRecord() } }

    /** Appends a finding to the end of the chain. Serialised so two tests can never fork the chain. */
    suspend fun append(draft: EvidenceDraft): EvidenceRecord = appendLock.withLock {
        val last = dao.last()
        val record = EvidenceRecord(
            id = UUID.randomUUID().toString(),
            capturedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS),
            room = draft.room,
            location = draft.location,
            kind = draft.kind,
            measurement = draft.measurement,
            method = draft.method,
            calibration = draft.calibration,
            measurementConfidence = draft.measurementConfidence.coerceIn(0.0, 1.0),
            defectConfidence = draft.defectConfidence.coerceIn(0.0, 1.0),
            mediaSha256 = draft.mediaSha256,
            device = device,
            appVersion = appVersion,
            previousHash = last?.let { EvidenceHash.of(it.toRecord()) } ?: EvidenceHash.GENESIS,
        )
        dao.insert(EvidenceEntity.from(record, seq = (last?.seq ?: -1) + 1, hash = EvidenceHash.of(record)))
        record
    }

    /**
     * Appends a time anchor: how far the phone's clock is from a trusted source. [trusted] and [phone] are
     * read together by the caller; the record keeps the phone's own time like every other record.
     */
    suspend fun anchorTime(trusted: Instant, phone: Instant, source: String): EvidenceRecord {
        val offset = TimeAnchor.offsetSeconds(phone, trusted)
        return append(
            EvidenceDraft(
                room = "Report",
                location = TimeAnchor.LOCATION,
                kind = TestKind.NOTE,
                measurement = Measurement(offset, TimeAnchor.UNIT),
                method = "phone clock compared with $source",
                calibration = null,
                measurementConfidence = 1.0,
                defectConfidence = 0.0,
            ),
        )
    }

    /**
     * Appends a witness co-sign (spec A3), only if it signs the current head with a key that is not this
     * phone's own. Null when it does not fit, for example because a finding was added after the QR was shown.
     */
    suspend fun addWitness(statement: WitnessStatement): EvidenceRecord? = appendLock.withLock {
        val last = dao.last()
        val chain = EvidenceChain(dao.all().map { it.toRecord() })
        val record = Witness.record(
            statement, chain, signer.publicKeyDer, Instant.now().truncatedTo(ChronoUnit.SECONDS), device, appVersion,
            id = UUID.randomUUID().toString(),
        ) ?: return@withLock null
        dao.insert(EvidenceEntity.from(record, seq = (last?.seq ?: -1) + 1, hash = EvidenceHash.of(record)))
        record
    }

    suspend fun chain(): EvidenceChain = EvidenceChain(dao.all().map { it.toRecord() })

    suspend fun seal(): ReportSeal = ReportSeal.seal(chain(), signer)

    suspend fun clear() = appendLock.withLock { dao.clear() }
}
