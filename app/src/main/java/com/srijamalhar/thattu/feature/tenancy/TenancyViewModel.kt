package com.srijamalhar.thattu.feature.tenancy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.srijamalhar.thattu.core.timeline.HealthTimeline
import com.srijamalhar.thattu.core.timeline.TenancyFinding
import com.srijamalhar.thattu.data.prefs.ProfileStore
import com.srijamalhar.thattu.data.repository.EvidenceRepository
import com.srijamalhar.thattu.di.AppContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant

data class TenancyState(
    /** When the move-out scan started, or null while the tenant is still on the move-in scan. */
    val moveOutFrom: Instant? = null,
    val moveInCount: Int = 0,
    val moveOutCount: Int = 0,
    val findings: List<TenancyFinding> = emptyList(),
) {
    val chargeable: List<TenancyFinding> get() = findings.filter { it.chargeable }
    val preExisting: List<TenancyFinding> get() = findings.filterNot { it.chargeable }
}

class TenancyViewModel(evidence: EvidenceRepository, private val profile: ProfileStore) : ViewModel() {

    val state: StateFlow<TenancyState> = combine(evidence.records, profile.moveOutFrom) { records, from ->
        if (from == null) {
            TenancyState(moveInCount = records.size)
        } else {
            val (moveIn, moveOut) = HealthTimeline.splitAt(records, from)
            TenancyState(from, moveIn.size, moveOut.size, HealthTimeline.tenancy(moveIn, moveOut))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TenancyState())

    /** Everything recorded from now on belongs to the move-out scan. */
    fun startMoveOut() {
        viewModelScope.launch { profile.setMoveOutFrom(Instant.now()) }
    }

    fun undoMoveOut() {
        viewModelScope.launch { profile.setMoveOutFrom(null) }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { TenancyViewModel(container.evidence, container.profile) }
        }
    }
}
