package com.srijamalhar.thattu.feature.propertypassport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.srijamalhar.thattu.core.timeline.HealthTimeline
import com.srijamalhar.thattu.core.timeline.SpotHistory
import com.srijamalhar.thattu.data.repository.EvidenceRepository
import com.srijamalhar.thattu.di.AppContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class TimelineViewModel(evidence: EvidenceRepository) : ViewModel() {

    /** Every inspected spot with its readings over time and what changed, defects first. */
    val spots: StateFlow<List<SpotHistory>> = evidence.records
        .map { HealthTimeline.spots(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { TimelineViewModel(container.evidence) }
        }
    }
}
