package com.srijamalhar.thattu.feature.datacollection

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.dataset.DatasetProgress
import com.srijamalhar.thattu.core.dataset.TapLabel
import com.srijamalhar.thattu.ui.UiText
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.asString
import com.srijamalhar.thattu.ui.components.MeterRow
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict
import kotlinx.coroutines.launch

@Composable
fun RecordTapsScreen(onBack: () -> Unit, onHammer: () -> Unit = {}) {
    val vm: RecordTapsViewModel = viewModel(factory = RecordTapsViewModel.factory(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shareChooser = stringResource(R.string.taps_share_chooser)

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) vm.start() }
    val record = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            vm.start()
        } else {
            askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    // The microphone stays on only while this screen is visible.
    DisposableEffect(Unit) { onDispose { vm.discard() } }

    ScreenFrame(stringResource(R.string.title_record_taps), onBack) {
        MutedText(stringResource(R.string.taps_intro))
        OutlinedButton(onClick = onHammer) { Text(stringResource(R.string.taps_open_hammer)) }
        if (!state.unprocessedAudio) {
            MutedText(stringResource(R.string.taps_no_raw_audio))
        }

        SectionCard {
            Text(stringResource(R.string.taps_this_tile), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (label in TapLabel.entries) {
                    val text = stringResource(if (label == TapLabel.SOLID) R.string.label_solid else R.string.label_hollow)
                    if (state.label == label) {
                        Button(onClick = { vm.setLabel(label) }, enabled = !state.recording) { Text(text) }
                    } else {
                        OutlinedButton(onClick = { vm.setLabel(label) }, enabled = !state.recording) { Text(text) }
                    }
                }
            }
            MutedText(stringResource(R.string.taps_label_rule))
            OutlinedTextField(state.floor, vm::setFloor, label = { Text(stringResource(R.string.taps_floor_type)) }, modifier = Modifier.fillMaxWidth(), enabled = !state.recording)
            OutlinedTextField(state.room, vm::setRoom, label = { Text(stringResource(R.string.taps_room)) }, modifier = Modifier.fillMaxWidth(), enabled = !state.recording)
            OutlinedTextField(state.tile, vm::setTile, label = { Text(stringResource(R.string.taps_tile)) }, modifier = Modifier.fillMaxWidth(), enabled = !state.recording)
            OutlinedTextField(state.note, vm::setNote, label = { Text(stringResource(R.string.taps_note)) }, modifier = Modifier.fillMaxWidth(), enabled = !state.recording)

            if (state.recording) {
                Text(stringResource(R.string.taps_counter, state.taps, state.seconds), style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::stopAndSave) { Text(stringResource(R.string.taps_stop_and_save)) }
                    OutlinedButton(onClick = vm::discard) { Text(stringResource(R.string.taps_discard)) }
                }
            } else {
                Button(onClick = record, enabled = state.canRecord) { Text(stringResource(R.string.taps_start)) }
            }
            state.message?.let { MutedText(it.asString()) }
        }

        SectionCard {
            val p = state.progress
            Text(stringResource(R.string.taps_dataset), style = MaterialTheme.typography.titleMedium)
            MeterRow(stringResource(R.string.taps_solid_progress, p.solid, DatasetProgress.MIN_PER_LABEL), p.solid.toDouble() / DatasetProgress.MIN_PER_LABEL, Verdict.Good)
            MeterRow(stringResource(R.string.taps_hollow_progress, p.hollow, DatasetProgress.MIN_PER_LABEL), p.hollow.toDouble() / DatasetProgress.MIN_PER_LABEL, Verdict.Bad)
            val noneYet = stringResource(R.string.taps_none_yet)
            MutedText(stringResource(R.string.taps_floor_types, p.floorTypes.sorted().joinToString().ifEmpty { noneYet }, DatasetProgress.MIN_FLOOR_TYPES))
            if (p.ready) {
                VerdictChip(stringResource(R.string.taps_enough), Verdict.Good)
                MutedText(stringResource(R.string.taps_holdout))
            } else {
                nextStep(p)?.let { MutedText(it.asString()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        scope.launch {
                            val zip = vm.export()
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", zip)
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("application/zip")
                                .putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(send, shareChooser))
                        }
                    },
                    enabled = state.recordings.isNotEmpty() && !state.recording,
                ) { Text(stringResource(R.string.taps_share_dataset)) }
                OutlinedButton(onClick = vm::deleteLast, enabled = state.recordings.isNotEmpty() && !state.recording) { Text(stringResource(R.string.taps_delete_last)) }
            }
            MutedText(stringResource(R.string.taps_train_command, "python -m thattu_ml.train --data data"))
            for (r in state.recordings.takeLast(5).reversed()) {
                Text(r.path, color = Brand.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/**
 * What to record next, in the app's language. Same rule as [DatasetProgress.next] in core,
 * which stays English for the training scripts' logs.
 */
internal fun nextStep(p: DatasetProgress): UiText? = when {
    p.ready -> null
    p.floorTypes.size < DatasetProgress.MIN_FLOOR_TYPES ->
        UiText.plural(R.plurals.taps_next_floor_types, DatasetProgress.MIN_FLOOR_TYPES - p.floorTypes.size)
    p.solid < p.hollow -> UiText.plural(R.plurals.taps_next_solid, DatasetProgress.MIN_PER_LABEL - p.solid)
    else -> UiText.plural(R.plurals.taps_next_hollow, DatasetProgress.MIN_PER_LABEL - p.hollow)
}
