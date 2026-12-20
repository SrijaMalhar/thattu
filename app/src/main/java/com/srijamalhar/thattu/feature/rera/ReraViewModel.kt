package com.srijamalhar.thattu.feature.rera

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.evidence.EvidenceChain
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.rera.ClaimStage
import com.srijamalhar.thattu.core.rera.FlatDetails
import com.srijamalhar.thattu.core.rera.LetterLanguage
import com.srijamalhar.thattu.core.rera.ReraLetters
import com.srijamalhar.thattu.core.rera.RescanResult
import com.srijamalhar.thattu.data.prefs.ProfileStore
import com.srijamalhar.thattu.data.repository.ClaimRepository
import com.srijamalhar.thattu.data.repository.EvidenceRepository
import com.srijamalhar.thattu.data.repository.StoredClaim
import com.srijamalhar.thattu.di.AppContainer
import com.srijamalhar.thattu.ui.UiText
import com.srijamalhar.thattu.ui.locale.AppLanguage
import com.srijamalhar.thattu.ui.locale.AppLocales
import com.srijamalhar.thattu.work.ReraReminders
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReraState(
    val details: FlatDetails = FlatDetails(),
    val possessionInput: String = "",
    val servedInput: String = LocalDate.now().toString(),
    val claim: StoredClaim? = null,
    val stage: ClaimStage? = null,
    val daysLeft: Long? = null,
    @StringRes val letterTitle: Int = R.string.rera_letter_notice,
    val letter: String = "",
    /** Language of the defect notice; the K-RERA complaint is always drafted in English. */
    val language: LetterLanguage = LetterLanguage.ENGLISH,
    /** False once the claim escalates, because the complaint has no Kannada version. */
    val canChooseLanguage: Boolean = true,
    val error: UiText? = null,
)

class ReraViewModel(
    private val appContext: Context,
    private val claims: ClaimRepository,
    private val profile: ProfileStore,
    private val evidence: EvidenceRepository,
    /** Kannada when the app itself is in Kannada, so the notice starts in the reader's language. */
    initialLanguage: LetterLanguage = LetterLanguage.ENGLISH,
) : ViewModel() {

    private val _state = MutableStateFlow(ReraState())
    val state: StateFlow<ReraState> = _state.asStateFlow()
    private val language = MutableStateFlow(initialLanguage)

    init {
        viewModelScope.launch {
            val savedPossession = profile.possessionOn.first()
            if (savedPossession != null) _state.update { it.copy(possessionInput = savedPossession) }
            combine(claims.latest, profile.details, evidence.records, language) { claim, details, records, lang ->
                Inputs(claim, details, records, lang)
            }.collect { (claim, details, records, lang) ->
                val today = LocalDate.now()
                val head = EvidenceChain(records).head
                val stage = claim?.claim?.stage(today)
                val escalate = stage == ClaimStage.ESCALATE
                val letter = claim?.claim?.let {
                    if (escalate) ReraLetters.complaint(details, it, records, head) else ReraLetters.notice(details, it, records, head, lang)
                } ?: ""
                _state.update {
                    it.copy(
                        details = details,
                        claim = claim,
                        stage = stage,
                        daysLeft = claim?.claim?.daysLeft(today),
                        letterTitle = if (escalate) R.string.rera_letter_complaint else R.string.rera_letter_notice,
                        letter = letter,
                        language = lang,
                        canChooseLanguage = !escalate,
                    )
                }
            }
        }
    }

    fun chooseLanguage(lang: LetterLanguage) {
        language.value = lang
    }

    fun editDetails(details: FlatDetails) = _state.update { it.copy(details = details) }
    fun editPossession(text: String) = _state.update { it.copy(possessionInput = text, error = null) }
    fun editServed(text: String) = _state.update { it.copy(servedInput = text, error = null) }

    fun saveDetails() {
        viewModelScope.launch { profile.save(_state.value.details, _state.value.possessionInput.ifBlank { null }) }
    }

    fun serveNotice() {
        val possession = parse(_state.value.possessionInput) ?: return fail(R.string.rera_error_possession)
        val served = parse(_state.value.servedInput) ?: return fail(R.string.rera_error_notice)
        if (served.isBefore(possession)) return fail(R.string.rera_error_order)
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

    private fun fail(@StringRes message: Int) = _state.update { it.copy(error = UiText.res(message)) }

    private fun parse(text: String): LocalDate? = try {
        LocalDate.parse(text.trim())
    } catch (e: DateTimeParseException) {
        null
    }

    private data class Inputs(
        val claim: StoredClaim?,
        val details: FlatDetails,
        val records: List<EvidenceRecord>,
        val language: LetterLanguage,
    )

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                val context = container.context.applicationContext
                val letter = if (AppLocales.current(context) == AppLanguage.KANNADA) LetterLanguage.KANNADA else LetterLanguage.ENGLISH
                ReraViewModel(context, container.claims, container.profile, container.evidence, letter)
            }
        }
    }
}
