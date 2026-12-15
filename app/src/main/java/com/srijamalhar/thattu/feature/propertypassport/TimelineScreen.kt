package com.srijamalhar.thattu.feature.propertypassport

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.timeline.Change
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH).withZone(ZoneId.systemDefault())

private fun reading(r: EvidenceRecord): String {
    val m = r.measurement ?: return DAY.format(r.capturedAt)
    val value = when (m.unit) {
        "p_hollow" -> "${(m.value * 100).toInt()}% hollow"
        "ponds" -> if (m.value >= 1.0) "pools" else "drains"
        else -> String.format(Locale.ROOT, "%.2f %s", m.value, m.unit)
    }
    return "${DAY.format(r.capturedAt)} · $value"
}

@Composable
fun TimelineScreen(onBack: () -> Unit) {
    val vm: TimelineViewModel = viewModel(factory = TimelineViewModel.factory(appContainer()))
    val spots by vm.spots.collectAsStateWithLifecycle()

    ScreenFrame("Property health", onBack) {
        MutedText("Every spot you have tested, oldest reading first. Re-scan a spot to see whether a repair held or a crack is growing.")
        if (spots.isEmpty()) MutedText("Nothing recorded yet.")
        for (spot in spots) {
            SectionCard {
                Text("${spot.location} · ${spot.room}", style = MaterialTheme.typography.titleMedium)
                when (spot.change) {
                    Change.NEW_DEFECT -> VerdictChip("New defect", Verdict.Bad, onColor = Brand.Ink)
                    Change.WORSENED -> VerdictChip("Getting worse", Verdict.Bad, onColor = Brand.Ink)
                    Change.STILL_DEFECTIVE -> VerdictChip("Still defective", Verdict.Warn)
                    Change.FIXED -> VerdictChip("Repair verified", Verdict.Good)
                    Change.OK -> VerdictChip("OK", Verdict.Good)
                }
                for (r in spot.readings) MutedText(reading(r))
            }
        }
    }
}
