package com.srijamalhar.thattu.feature.tenancy

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.timeline.TenancyFinding
import com.srijamalhar.thattu.core.timeline.TenancyStatus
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

private fun value(r: EvidenceRecord?): String {
    val m = r?.measurement ?: return "not recorded"
    return when (m.unit) {
        "p_hollow" -> "${(m.value * 100).toInt()}% hollow"
        "ponds" -> if (m.value >= 1.0) "pools" else "drains"
        else -> String.format(Locale.ROOT, "%.2f %s", m.value, m.unit)
    }
}

@Composable
fun TenancyScreen(onBack: () -> Unit) {
    val vm: TenancyViewModel = viewModel(factory = TenancyViewModel.factory(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()

    ScreenFrame("Move-in vs move-out", onBack) {
        MutedText(
            "Scan the flat when you move in and again when you move out. Damage that was already in the " +
                "move-in scan is not yours to pay for, and the signed records prove it.",
        )

        SectionCard {
            val from = state.moveOutFrom
            if (from == null) {
                Text("Move-in scan", style = MaterialTheme.typography.titleMedium)
                MutedText("${state.moveInCount} records so far. Run the tests in every room, then come back here on the day you move out.")
                Button(onClick = vm::startMoveOut, modifier = Modifier.fillMaxWidth()) { Text("Start move-out scan") }
            } else {
                Text("Move-out scan since ${DAY.format(from)}", style = MaterialTheme.typography.titleMedium)
                MutedText("${state.moveInCount} move-in records · ${state.moveOutCount} move-out records. Re-test the same spots with the same room and location names.")
                OutlinedButton(onClick = vm::undoMoveOut, modifier = Modifier.fillMaxWidth()) { Text("Back to move-in scan") }
            }
        }

        if (state.moveOutFrom != null) {
            if (state.findings.isEmpty()) {
                SectionCard {
                    VerdictChip("No defects at move-out", Verdict.Good)
                    MutedText("Nothing in the move-out scan is above the defect threshold.")
                }
            }
            if (state.chargeable.isNotEmpty()) {
                Text("Appeared or grew during the tenancy", style = MaterialTheme.typography.titleMedium)
                state.chargeable.forEach { FindingCard(it) }
            }
            if (state.preExisting.isNotEmpty()) {
                Text("Already there at move-in", style = MaterialTheme.typography.titleMedium)
                state.preExisting.forEach { FindingCard(it) }
            }
        }
    }
}

@Composable
private fun FindingCard(f: TenancyFinding) {
    SectionCard {
        Text("${f.location} · ${f.room}", style = MaterialTheme.typography.titleMedium)
        when (f.status) {
            TenancyStatus.NEW_DURING_TENANCY -> VerdictChip("New during tenancy", Verdict.Bad, onColor = Brand.Ink)
            TenancyStatus.WORSENED_DURING_TENANCY -> VerdictChip("Worse than at move-in", Verdict.Warn)
            TenancyStatus.PRE_EXISTING -> VerdictChip("Pre-existing", Verdict.Good)
        }
        MutedText("Move-in: ${value(f.moveIn)}")
        MutedText("Move-out: ${value(f.moveOut)} on ${DAY.format(f.moveOut.capturedAt)}")
    }
}
