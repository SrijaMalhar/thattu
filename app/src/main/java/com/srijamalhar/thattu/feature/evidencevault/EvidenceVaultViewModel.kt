package com.srijamalhar.thattu.feature.evidencevault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.srijamalhar.thattu.core.evidence.AttestationReport
import com.srijamalhar.thattu.core.evidence.ClockCheck
import com.srijamalhar.thattu.core.evidence.ClockIssue
import com.srijamalhar.thattu.core.evidence.EvidenceChain
import com.srijamalhar.thattu.core.evidence.EvidenceHash
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.KeyAttestation
import com.srijamalhar.thattu.data.repository.EvidenceRepository
import com.srijamalhar.thattu.di.AppContainer
import com.srijamalhar.thattu.platform.security.KeystoreSigner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.Base64

data class RecordRow(val record: EvidenceRecord, val hash: String, val linkHolds: Boolean)

data class VaultState(
    val rows: List<RecordRow> = emptyList(),
    val chainIntact: Boolean = true,
    /** Records whose time shows the phone's clock was changed during the inspection. */
    val clockIssues: List<ClockIssue> = emptyList(),
    val sealPayload: String? = null,
    val sealValid: Boolean? = null,
    val keyLevel: String? = null,
    val sealError: String? = null,
    /** What the phone's secure hardware says about the seal key; null until checked. */
    val attestation: AttestationReport? = null,
    /** The attestation chain as PEM, for anyone who wants to check it themselves. */
    val attestationPem: String = "",
)

class EvidenceVaultViewModel(
    private val evidence: EvidenceRepository,
    private val signer: KeystoreSigner,
) : ViewModel() {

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
                _state.update { it.copy(rows = rows, chainIntact = broken == null, clockIssues = clock, sealPayload = null, sealValid = null) }
            }
        }
    }

    fun seal() {
        viewModelScope.launch {
            val sealed = runCatching {
                withContext(Dispatchers.Default) {
                    val seal = evidence.seal()
                    Triple(seal.toQrPayload(), seal.matches(evidence.chain()), signer.securityLevel)
                }
            }
            sealed.onSuccess { (payload, valid, level) ->
                _state.update { it.copy(sealPayload = payload, sealValid = valid, keyLevel = level, sealError = null) }
            }.onFailure { e ->
                if (e is CancellationException) throw e
                _state.update { it.copy(sealError = "Could not seal: ${e.message ?: e.javaClass.simpleName}") }
            }
        }
    }

    fun clear() {
        viewModelScope.launch { evidence.clear() }
    }

    private fun pem(chain: List<ByteArray>): String = chain.joinToString("\n") { der ->
        "-----BEGIN CERTIFICATE-----\n" + Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(der) + "\n-----END CERTIFICATE-----"
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { EvidenceVaultViewModel(container.evidence, container.signer) }
        }
    }
}
