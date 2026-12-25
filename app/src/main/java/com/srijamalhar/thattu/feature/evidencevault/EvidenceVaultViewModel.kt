package com.srijamalhar.thattu.feature.evidencevault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.evidence.AttestationReport
import com.srijamalhar.thattu.core.evidence.ClockCheck
import com.srijamalhar.thattu.core.evidence.ClockIssue
import com.srijamalhar.thattu.core.evidence.EvidenceChain
import com.srijamalhar.thattu.core.evidence.EvidenceHash
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.KeyAttestation
import com.srijamalhar.thattu.core.evidence.ReportBundle
import com.srijamalhar.thattu.core.evidence.ReportSeal
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.evidence.TimeAnchor
import com.srijamalhar.thattu.core.evidence.Witness
import com.srijamalhar.thattu.data.repository.EvidenceRepository
import com.srijamalhar.thattu.di.AppContainer
import com.srijamalhar.thattu.platform.security.KeystoreSigner
import com.srijamalhar.thattu.platform.time.TrustedClock
import com.srijamalhar.thattu.ui.UiText
import java.time.Duration
import java.time.Instant
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.srijamalhar.thattu.core.report.FlatReport
import com.srijamalhar.thattu.core.rera.FlatDetails
import com.srijamalhar.thattu.data.prefs.ProfileStore
import com.srijamalhar.thattu.platform.report.PdfReportWriter
import kotlinx.coroutines.flow.first
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RecordRow(val record: EvidenceRecord, val hash: String, val linkHolds: Boolean)

data class VaultState(
    val rows: List<RecordRow> = emptyList(),
    val chainIntact: Boolean = true,
    /** Records whose time shows the phone's clock was changed during the inspection. */
    val clockIssues: List<ClockIssue> = emptyList(),
    val sealPayload: String? = null,
    val sealValid: Boolean? = null,
    val keyLevel: String? = null,
    val sealError: UiText? = null,
    /** The sealed report as a thattu-report-1 file, ready to share; null until sealed. */
    val bundle: String? = null,
    /** The latest time anchor's offset (phone minus trusted time), if the evidence has one. */
    val clockOffset: Duration? = null,
    val clockMessage: UiText? = null,
    /** What the phone's secure hardware says about the seal key; null until checked. */
    val attestation: AttestationReport? = null,
    /** The attestation chain as PEM, for anyone who wants to check it themselves. */
    val attestationPem: String = "",
    /** QR payload asking a second phone to co-sign the current head; null until asked. */
    val witnessRequest: String? = null,
    val witnessMessage: UiText? = null,
)

class EvidenceVaultViewModel(
    private val evidence: EvidenceRepository,
    private val signer: KeystoreSigner,
    private val profile: ProfileStore? = null,
    /** Where witness files are kept, so their key certificates travel with the next sealed report. */
    private val witnessDir: File? = null,
) : ViewModel() {

    /** The records the current seal covers, so the PDF shows exactly what was sealed. */
    private var sealedRecords: List<EvidenceRecord> = emptyList()

    private val _state = MutableStateFlow(VaultState())
    val state: StateFlow<VaultState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val checked = runCatching {
                withContext(Dispatchers.Default) {
                    val chain = signer.attestationChain
                    KeyAttestation.verify(chain, signer.publicKeyDer) to pem(chain)
                }
            }.getOrNull()
            if (checked != null) _state.update { it.copy(attestation = checked.first, attestationPem = checked.second) }
        }
        viewModelScope.launch {
            evidence.records.collect { records ->
                val broken = EvidenceChain(records).firstBrokenLink()
                val rows = records.mapIndexed { i, r -> RecordRow(r, EvidenceHash.of(r), broken == null || i < broken) }
                // Any new finding invalidates an earlier seal; the user seals again when ready.
                val clock = ClockCheck.inspect(records, Instant.now())
                val offset = TimeAnchor.latest(records)?.second
                _state.update { it.copy(rows = rows, chainIntact = broken == null, clockIssues = clock, clockOffset = offset, sealPayload = null, sealValid = null, bundle = null) }
            }
        }
    }

    fun seal() {
        viewModelScope.launch {
            val sealed = runCatching {
                withContext(Dispatchers.Default) {
                    // Seal and bundle the same snapshot, so a record added meanwhile can't slip in between.
                    val chain = evidence.chain()
                    val seal = ReportSeal.seal(chain, signer)
                    val bundle = ReportBundle.encode(chain.records, seal, signer.attestationChain, witnessCertificates(chain.records))
                    sealedRecords = chain.records
                    Sealed(seal.toQrPayload(), seal.matches(chain), signer.securityLevel, bundle)
                }
            }
            sealed.onSuccess { r ->
                _state.update { it.copy(sealPayload = r.payload, sealValid = r.valid, keyLevel = r.level, bundle = r.bundle, sealError = null) }
            }.onFailure { e ->
                if (e is CancellationException) throw e
                _state.update { it.copy(sealError = UiText.res(R.string.vault_could_not_seal, e.message ?: e.javaClass.simpleName)) }
            }
        }
    }

    /** Records how far the phone's clock is from time the user cannot set, so the report's times can be trusted. */
    fun checkClock() {
        viewModelScope.launch {
            val reading = withContext(Dispatchers.Default) { TrustedClock.read() }
            if (reading == null) {
                _state.update { it.copy(clockMessage = UiText.res(R.string.vault_no_trusted_time)) }
            } else {
                evidence.anchorTime(reading.trusted, reading.phone, reading.source)
                val source = if (reading.source == "satellite time") R.string.time_source_satellite else R.string.time_source_network
                _state.update { it.copy(clockMessage = UiText.res(R.string.vault_clock_checked, UiText.res(source))) }
            }
        }
    }

    /**
     * Writes the sealed snapshot as a one-flat PDF (spec item A2) into [dir]. Null until sealed. The PDF is
     * the readable view; the .thattu.json bundle shared with it is what the verifier checks.
     */
    suspend fun exportPdf(dir: File): File? {
        val payload = _state.value.sealPayload ?: return null
        val records = sealedRecords.takeIf { it.isNotEmpty() } ?: return null
        val flat = profile?.details?.first() ?: FlatDetails()
        return withContext(Dispatchers.Default) {
            val report = FlatReport.build(records, payload, flat, _state.value.attestation)
            PdfReportWriter.write(report, File(dir, "thattu-report-${LocalDate.now()}.pdf"))
        }
    }

    /** Shows a QR code for a witness's phone to scan: it carries only the current chain head. */
    fun askWitness() {
        viewModelScope.launch {
            val head = evidence.chain().head
            _state.update { it.copy(witnessRequest = Witness.requestPayload(head), witnessMessage = null) }
        }
    }

    /** Checks a witness file against the current head and appends it. */
    fun addWitness(text: String) {
        viewModelScope.launch {
            val statement = Witness.decode(text)
            val record = statement?.let { evidence.addWitness(it) }
            if (statement == null || record == null) {
                _state.update { it.copy(witnessMessage = UiText.res(if (statement == null) R.string.witness_bad_file else R.string.witness_wrong_head)) }
                return@launch
            }
            witnessDir?.let { dir ->
                withContext(Dispatchers.IO) { File(dir.apply { mkdirs() }, Witness.fingerprint(statement.publicKeyDer) + ".json").writeText(text) }
            }
            _state.update { it.copy(witnessRequest = null, witnessMessage = UiText.res(R.string.witness_added, statement.role)) }
        }
    }

    private fun witnessCertificates(records: List<EvidenceRecord>): Map<String, List<ByteArray>> {
        val dir = witnessDir ?: return emptyMap()
        val wanted = records.filter { it.kind == TestKind.WITNESS }.flatMap { it.mediaSha256 }.toSet()
        return wanted.mapNotNull { fp ->
            val s = File(dir, "$fp.json").takeIf { it.exists() }?.readText()?.let(Witness::decode) ?: return@mapNotNull null
            s.attestation.takeIf { it.isNotEmpty() }?.let { fp to it }
        }.toMap()
    }

    fun clear() {
        viewModelScope.launch { evidence.clear() }
    }

    private class Sealed(val payload: String, val valid: Boolean, val level: String, val bundle: String)

    private fun pem(chain: List<ByteArray>): String = chain.joinToString("\n") { der ->
        "-----BEGIN CERTIFICATE-----\n" + Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(der) + "\n-----END CERTIFICATE-----"
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { EvidenceVaultViewModel(container.evidence, container.signer, container.profile, File(container.context.filesDir, "witnesses")) }
        }
    }
}
