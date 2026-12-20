package com.srijamalhar.thattu.feature.propertypassport

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.timeline.Change
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.components.measurementText
import com.srijamalhar.thattu.ui.components.rememberDayFormatter
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict
import java.time.format.DateTimeFormatter

@Composable
private fun reading(r: EvidenceRecord, day: DateTimeFormatter): String {
    val date = day.format(r.capturedAt)
    val value = measurementText(r) ?: return date
    return "$date · $value"
}

@Composable
fun TimelineScreen(onBack: () -> Unit) {
    val vm: TimelineViewModel = viewModel(factory = TimelineViewModel.factory(appContainer()))
    val spots by vm.spots.collectAsStateWithLifecycle()
    val day = rememberDayFormatter()

    ScreenFrame(stringResource(R.string.title_timeline), onBack) {
        MutedText(stringResource(R.string.timeline_intro))
        if (spots.isEmpty()) MutedText(stringResource(R.string.timeline_empty))
        for (spot in spots) {
            SectionCard {
                Text("${spot.location} · ${spot.room}", style = MaterialTheme.typography.titleMedium)
                when (spot.change) {
                    Change.NEW_DEFECT -> VerdictChip(stringResource(R.string.change_new_defect), Verdict.Bad, onColor = Brand.OnStrong)
                    Change.WORSENED -> VerdictChip(stringResource(R.string.change_worsened), Verdict.Bad, onColor = Brand.OnStrong)
                    Change.STILL_DEFECTIVE -> VerdictChip(stringResource(R.string.change_still_defective), Verdict.Warn)
                    Change.FIXED -> VerdictChip(stringResource(R.string.change_fixed), Verdict.Good)
                    Change.OK -> VerdictChip(stringResource(R.string.change_ok), Verdict.Good)
                }
                for (r in spot.readings) MutedText(reading(r, day))
            }
        }
    }
}
