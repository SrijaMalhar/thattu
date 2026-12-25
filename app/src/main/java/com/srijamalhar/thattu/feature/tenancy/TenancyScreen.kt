package com.srijamalhar.thattu.feature.tenancy

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.timeline.TenancyFinding
import com.srijamalhar.thattu.core.timeline.TenancyStatus
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.components.measurementText
import com.srijamalhar.thattu.ui.components.rememberDayFormatter
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict

@Composable
private fun value(r: EvidenceRecord?): String = measurementText(r) ?: stringResource(R.string.reading_not_recorded)

@Composable
fun TenancyScreen(onBack: () -> Unit) {
    val vm: TenancyViewModel = viewModel(factory = TenancyViewModel.factory(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()
    val day = rememberDayFormatter()

    ScreenFrame(stringResource(R.string.title_tenancy), onBack) {
        MutedText(stringResource(R.string.tenancy_intro))

        SectionCard {
            val from = state.moveOutFrom
            if (from == null) {
                Text(stringResource(R.string.tenancy_move_in_heading), style = MaterialTheme.typography.titleMedium)
                MutedText(pluralStringResource(R.plurals.tenancy_move_in_count, state.moveInCount, state.moveInCount))
                Button(onClick = vm::startMoveOut, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.tenancy_start_move_out)) }
            } else {
                Text(stringResource(R.string.tenancy_move_out_since, day.format(from)), style = MaterialTheme.typography.titleMedium)
                MutedText(stringResource(R.string.tenancy_counts, state.moveInCount, state.moveOutCount))
                OutlinedButton(onClick = vm::undoMoveOut, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.tenancy_back_to_move_in)) }
            }
        }

        if (state.moveOutFrom != null) {
            if (state.findings.isEmpty()) {
                SectionCard {
                    VerdictChip(stringResource(R.string.tenancy_no_defects), Verdict.Good)
                    MutedText(stringResource(R.string.tenancy_no_defects_detail))
                }
            }
            if (state.chargeable.isNotEmpty()) {
                Text(stringResource(R.string.tenancy_chargeable), style = MaterialTheme.typography.titleMedium)
                state.chargeable.forEach { FindingCard(it) }
            }
            if (state.preExisting.isNotEmpty()) {
                Text(stringResource(R.string.tenancy_pre_existing_heading), style = MaterialTheme.typography.titleMedium)
                state.preExisting.forEach { FindingCard(it) }
            }
        }
    }
}

@Composable
private fun FindingCard(f: TenancyFinding) {
    val day = rememberDayFormatter()
    SectionCard {
        Text("${f.location} · ${f.room}", style = MaterialTheme.typography.titleMedium)
        when (f.status) {
            TenancyStatus.NEW_DURING_TENANCY -> VerdictChip(stringResource(R.string.tenancy_new), Verdict.Bad, onColor = Brand.OnStrong)
            TenancyStatus.WORSENED_DURING_TENANCY -> VerdictChip(stringResource(R.string.tenancy_worsened), Verdict.Warn)
            TenancyStatus.PRE_EXISTING -> VerdictChip(stringResource(R.string.tenancy_pre_existing), Verdict.Good)
        }
        MutedText(stringResource(R.string.tenancy_move_in_value, value(f.moveIn)))
        MutedText(stringResource(R.string.tenancy_move_out_value, value(f.moveOut), day.format(f.moveOut.capturedAt)))
    }
}
