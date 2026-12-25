package com.srijamalhar.thattu.feature.datacollection

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.acoustic.HammerSpike
import com.srijamalhar.thattu.core.acoustic.TapCue
import com.srijamalhar.thattu.core.dataset.TapLabel
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.StatTile
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.theme.Verdict
import java.util.Locale

/** The team's Haptic Hammer spike (spec item E1). Reached from the hidden tap recorder. */
@Composable
fun HammerSpikeScreen(onBack: () -> Unit) {
    val vm: HammerSpikeViewModel = viewModel(factory = HammerSpikeViewModel.factory(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) vm.fire() }
    val fire = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            vm.fire()
        } else {
            askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    ScreenFrame(stringResource(R.string.title_hammer), onBack) {
        MutedText(stringResource(R.string.hammer_intro))
        SectionCard {
            Text(stringResource(R.string.taps_this_tile), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (label in TapLabel.entries) {
                    val text = stringResource(if (label == TapLabel.SOLID) R.string.label_solid else R.string.label_hollow)
                    if (state.label == label) {
                        Button(onClick = { vm.setLabel(label) }, enabled = !state.firing) { Text(text) }
                    } else {
                        OutlinedButton(onClick = { vm.setLabel(label) }, enabled = !state.firing) { Text(text) }
                    }
                }
            }
            Button(onClick = fire, enabled = !state.firing, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (state.firing) R.string.hammer_firing else R.string.hammer_fire, HammerSpikeViewModel.PULSES))
            }
            OutlinedButton(onClick = vm::reset, enabled = !state.firing) { Text(stringResource(R.string.clear)) }
            state.error?.let { MutedText(it) }
        }

        val r = state.result
        SectionCard {
            Text(stringResource(R.string.hammer_result), style = MaterialTheme.typography.titleMedium)
            MutedText(stringResource(R.string.hammer_counts, r.solid, r.hollow))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in r.cues) StatTile(stringResource(cueName(c.cue)), String.format(Locale.ROOT, "d = %.2f", c.d))
            }
            when (r.outcome) {
                HammerSpike.Outcome.NEED_MORE -> VerdictChip(stringResource(R.string.hammer_need_more, HammerSpike.MIN_PULSES), Verdict.Warn)
                HammerSpike.Outcome.SEPARABLE -> VerdictChip(stringResource(R.string.hammer_separable), Verdict.Good)
                HammerSpike.Outcome.NOT_SEPARABLE -> VerdictChip(stringResource(R.string.hammer_not_separable), Verdict.Bad)
            }
            MutedText(stringResource(R.string.hammer_gate))
        }
    }
}

private fun cueName(cue: TapCue): Int = when (cue) {
    TapCue.RING_TIME -> R.string.tile_stat_ring
    TapCue.LOW_BAND -> R.string.tile_stat_low_band
    TapCue.CENTROID -> R.string.tile_stat_centroid
}
