package com.srijamalhar.thattu.feature.rera

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.srijamalhar.thattu.core.evidence.EvidenceChain
import com.srijamalhar.thattu.core.rera.ClaimStage
import com.srijamalhar.thattu.core.rera.FlatDetails
import com.srijamalhar.thattu.core.rera.ReraLetters
import com.srijamalhar.thattu.core.rera.RescanResult
import com.srijamalhar.thattu.data.prefs.ProfileStore
import com.srijamalhar.thattu.data.repository.ClaimRepository
import com.srijamalhar.thattu.data.repository.EvidenceRepository
import com.srijamalhar.thattu.data.repository.StoredClaim
import com.srijamalhar.thattu.di.AppContainer
import com.srijamalhar.thattu.work.ReraReminders
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeParseException

data class ReraState(
    val details: FlatDetails = FlatDetails(),
    val possessionInput: String = "",
    val servedInput: String = LocalDate.now().toString(),
    val claim: StoredClaim? = null,
    val stage: ClaimStage? = null,
    val daysLeft: Long? = null,
    val letterTitle: String = "Defect notice",
    val letter: String = "",
    val error: String? = null,
)

class ReraViewModel(
    private val appContext: Context,
    private val claims: ClaimRepository,
    private val profile: ProfileStore,
    private val evidence: EvidenceRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ReraState())
    val state: StateFlow<ReraState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val savedPossession = profile.possessionOn.first()
            if (savedPossession != null) _state.update { it.copy(possessionInput = savedPossession) }
            combine(claims.latest, profile.details, evidence.records) { claim, details, records ->
                Triple(claim, details, records)
            }.collect { (claim, details, records) ->
                val today = LocalDate.now()
                val head = EvidenceChain(records).head
                val stage = claim?.claim?.stage(today)
                val escalate = stage == ClaimStage.ESCALATE
                val letter = claim?.claim?.let {
                    if (escalate) ReraLetters.complaint(details, it, records, head) else ReraLetters.notice(details, it, records, head)
                } ?: ""
                _state.update {
                    it.copy(
                        details = details,
                        claim = claim,
                        stage = stage,
                        daysLeft = claim?.claim?.daysLeft(today),
                        letterTitle = if (escalate) "Draft complaint to K-RERA" else "Defect notice",
                        letter = letter,
                    )
                }
            }
        }
    }

    fun editDetails(details: FlatDetails) = _state.update { it.copy(details = details) }
    fun editPossession(text: String) = _state.update { it.copy(possessionInput = text, error = null) }
    fun editServed(text: String) = _state.update { it.copy(servedInput = text, error = null) }

    fun saveDetails() {
        viewModelScope.launch { profile.save(_state.value.details, _state.value.possessionInput.ifBlank { null }) }
    }

    fun serveNotice() {
        val possession = parse(_state.value.possessionInput) ?: return fail("Enter the possession date as yyyy-mm-dd.")
        val served = parse(_state.value.servedInput) ?: return fail("Enter the notice date as yyyy-mm-dd.")
        if (served.isBefore(possession)) return fail("The notice can't be served before possession.")
        viewModelScope.launch {
            profile.save(_state.value.details, possession.toString())
            val id = claims.serve(possession, served)
            ReraReminders.schedule(appContext, id, served.plusDays(30))
        }
    }

    fun rescan(fixed: Boolean) {
        val claim = _state.value.claim ?: return
        viewModelScope.launch {
            claims.recordRescan(claim.id, if (fixed) RescanResult.FIXED else RescanResult.NOT_FIXED, LocalDate.now())
        }
    }

    private fun fail(message: String) = _state.update { it.copy(error = message) }

    private fun parse(text: String): LocalDate? = try {
        LocalDate.parse(text.trim())
    } catch (e: DateTimeParseException) {
        null
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { ReraViewModel(container.context.applicationContext, container.claims, container.profile, container.evidence) }
        }
    }
}
