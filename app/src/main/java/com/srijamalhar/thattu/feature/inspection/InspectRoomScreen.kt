package com.srijamalhar.thattu.feature.inspection

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.inspection.InspectionStep
import com.srijamalhar.thattu.core.inspection.RoomPlan
import com.srijamalhar.thattu.core.inspection.RoomType
import com.srijamalhar.thattu.core.inspection.Severity
import com.srijamalhar.thattu.di.ActiveInspection
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.navigation.Routes
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict

/**
 * Guided "Inspect a room" (spec item A1). Pick a room, and Tikki walks a checklist tuned to it. Each
 * step opens the existing instrument already pointed at that room, and ticks itself off when the
 * instrument appends a record to the evidence chain. The flow ends on a room card, worst finding first.
 */
@Composable
fun InspectRoomScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val container = appContainer()
    val active by container.inspection.collectAsState()
    val records by container.evidence.records.collectAsState(initial = emptyList())
    val cost by container.perf.report.collectAsState()

    ScreenFrame(stringResource(R.string.title_inspect), onBack) {
        val current = active
        if (current == null) {
            RoomPicker {
                container.inspection.value = ActiveInspection(it)
                container.perf.start()
            }
        } else {
            val card = remember(current, records) { RoomPlan.card(current.room, records, current.startedAt) }
            Text(stringResource(roomName(current.room)), style = MaterialTheme.typography.titleLarge, color = Brand.Heading)
            val next = card.next
            Text(
                if (next == null) stringResource(R.string.inspect_all_done) else stringResource(R.string.inspect_next, stringResource(stepTitle(next))),
                fontWeight = FontWeight.Bold,
            )
            MutedText(stringResource(R.string.inspect_progress, card.steps.count { it.done }, card.steps.size))

            for (status in card.steps) {
                SectionCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(stepTitle(status.step)), style = MaterialTheme.typography.titleMedium)
                        if (status.done) {
                            VerdictChip(stringResource(R.string.inspect_done_count, status.records), Verdict.Good)
                        } else {
                            VerdictChip(stringResource(R.string.inspect_todo), Verdict.Warn)
                        }
                    }
                    MutedText(stringResource(stepHint(status.step)))
                    val label = stringResource(if (status.done) R.string.inspect_again else R.string.inspect_start)
                    if (status.step == next) {
                        Button(onClick = { onOpen(stepRoute(status.step)) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(label) }
                    } else {
                        OutlinedButton(onClick = { onOpen(stepRoute(status.step)) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(label) }
                    }
                }
            }

            SectionCard {
                Text(stringResource(R.string.inspect_card), style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VerdictChip(stringResource(R.string.inspect_defects, card.defects), if (card.defects > 0) Verdict.Bad else Verdict.Good)
                    VerdictChip(stringResource(R.string.inspect_checks, card.checks), Verdict.Warn)
                }
                if (card.findings.isEmpty()) {
                    MutedText(stringResource(R.string.inspect_no_findings))
                } else {
                    for (f in card.findings.take(8)) {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(kindTitle(f.record.kind)), fontWeight = FontWeight.Bold)
                                MutedText(f.record.location)
                            }
                            VerdictChip(stringResource(severityLabel(f.severity)), severityColor(f.severity))
                        }
                    }
                }
                Text(stringResource(R.string.inspect_cost), fontWeight = FontWeight.Bold)
                Text(cost.summary(), color = Brand.Teal)
                MutedText(
                    stringResource(
                        R.string.inspect_cost_note,
                        cost.peakThermalStatus,
                        cost.minHeadroom?.let { String.format(java.util.Locale.ROOT, "%.2f", it) } ?: "n/a",
                    ),
                )
                Button(onClick = { onOpen(Routes.VAULT) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.inspect_seal)) }
                OutlinedButton(onClick = { container.perf.stop(); container.inspection.value = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.inspect_another))
                }
            }
        }
    }
}

@Composable
private fun RoomPicker(onPick: (RoomType) -> Unit) {
    MutedText(stringResource(R.string.inspect_tikki_intro))
    Text(stringResource(R.string.inspect_pick), style = MaterialTheme.typography.titleMedium)
    for (room in RoomType.entries) {
        val steps = RoomPlan.steps(room).map { stringResource(stepTitle(it)) }
        SectionCard(Modifier.clickable { onPick(room) }) {
            Text(stringResource(roomName(room)), style = MaterialTheme.typography.titleMedium)
            MutedText(steps.joinToString(" · "))
        }
    }
}

private fun roomName(room: RoomType): Int = when (room) {
    RoomType.BATHROOM -> R.string.room_bathroom
    RoomType.BALCONY -> R.string.room_balcony
    RoomType.KITCHEN -> R.string.room_kitchen
    RoomType.BEDROOM -> R.string.room_bedroom
    RoomType.LIVING -> R.string.room_living
}

private fun stepTitle(step: InspectionStep): Int = when (step) {
    InspectionStep.TAP_TILES -> R.string.step_tap
    InspectionStep.SLOPE_TO_DRAIN -> R.string.step_slope
    InspectionStep.PONDING -> R.string.step_ponding
    InspectionStep.WALL_CRACKS -> R.string.step_cracks
}

private fun stepHint(step: InspectionStep): Int = when (step) {
    InspectionStep.TAP_TILES -> R.string.step_tap_hint
    InspectionStep.SLOPE_TO_DRAIN -> R.string.step_slope_hint
    InspectionStep.PONDING -> R.string.step_ponding_hint
    InspectionStep.WALL_CRACKS -> R.string.step_cracks_hint
}

private fun stepRoute(step: InspectionStep): String = when (step) {
    InspectionStep.TAP_TILES -> Routes.TILE
    InspectionStep.SLOPE_TO_DRAIN -> Routes.SLOPE
    InspectionStep.PONDING -> Routes.PONDING
    InspectionStep.WALL_CRACKS -> Routes.CRACK
}

private fun kindTitle(kind: TestKind): Int = when (kind) {
    TestKind.TAP -> R.string.step_tap
    TestKind.SLOPE, TestKind.DRAIN -> R.string.step_slope
    TestKind.PONDING -> R.string.step_ponding
    else -> R.string.step_cracks
}

private fun severityLabel(s: Severity): Int = when (s) {
    Severity.DEFECT -> R.string.severity_defect
    Severity.CHECK -> R.string.severity_check
    Severity.OK -> R.string.severity_ok
}

private fun severityColor(s: Severity) = when (s) {
    Severity.DEFECT -> Verdict.Bad
    Severity.CHECK -> Verdict.Warn
    Severity.OK -> Verdict.Good
}
