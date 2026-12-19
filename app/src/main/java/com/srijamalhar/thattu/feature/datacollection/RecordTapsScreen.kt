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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.core.dataset.DatasetProgress
import com.srijamalhar.thattu.core.dataset.TapLabel
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.components.MeterRow
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict
import kotlinx.coroutines.launch

@Composable
fun RecordTapsScreen(onBack: () -> Unit) {
    val vm: RecordTapsViewModel = viewModel(factory = RecordTapsViewModel.factory(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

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

    ScreenFrame("Record taps", onBack) {
        MutedText(
            "Build the real tap dataset. One tile per recording: hold the phone 10–20 cm above it, microphone side down, " +
                "and tap 5–10 times with the edge of a ₹5 coin, about a second apart.",
        )
        if (!state.unprocessedAudio) {
            MutedText("This phone has no raw audio source, so noise suppression may soften the taps. Note it if you train on these.")
        }

        SectionCard {
            Text("This tile", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (label in TapLabel.entries) {
                    val text = if (label == TapLabel.SOLID) "Solid" else "Hollow"
                    if (state.label == label) {
                        Button(onClick = { vm.setLabel(label) }, enabled = !state.recording) { Text(text) }
                    } else {
                        OutlinedButton(onClick = { vm.setLabel(label) }, enabled = !state.recording) { Text(text) }
                    }
                }
            }
            MutedText("Only label a tile hollow if a coin tap and a second listener agree, or it sits over a void you made.")
            OutlinedTextField(state.floor, vm::setFloor, label = { Text("Floor type (vitrified, ceramic, granite…)") }, modifier = Modifier.fillMaxWidth(), enabled = !state.recording)
            OutlinedTextField(state.room, vm::setRoom, label = { Text("Room") }, modifier = Modifier.fillMaxWidth(), enabled = !state.recording)
            OutlinedTextField(state.tile, vm::setTile, label = { Text("Tile (e.g. B3)") }, modifier = Modifier.fillMaxWidth(), enabled = !state.recording)
            OutlinedTextField(state.note, vm::setNote, label = { Text("Note (fan on, traffic…)") }, modifier = Modifier.fillMaxWidth(), enabled = !state.recording)

            if (state.recording) {
                Text("${state.taps} taps · ${state.seconds} s", style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::stopAndSave) { Text("Stop and save") }
                    OutlinedButton(onClick = vm::discard) { Text("Discard") }
                }
            } else {
                Button(onClick = record, enabled = state.canRecord) { Text("Start recording") }
            }
            state.message?.let { MutedText(it) }
        }

        SectionCard {
            val p = state.progress
            Text("Dataset", style = MaterialTheme.typography.titleMedium)
            MeterRow("Solid · ${p.solid} of ${DatasetProgress.MIN_PER_LABEL}", p.solid.toDouble() / DatasetProgress.MIN_PER_LABEL, Verdict.Good)
            MeterRow("Hollow · ${p.hollow} of ${DatasetProgress.MIN_PER_LABEL}", p.hollow.toDouble() / DatasetProgress.MIN_PER_LABEL, Verdict.Bad)
            MutedText("Floor types: ${p.floorTypes.sorted().joinToString().ifEmpty { "none yet" }} (need ${DatasetProgress.MIN_FLOOR_TYPES})")
            if (p.ready) {
                VerdictChip("Enough to train", Verdict.Good)
                MutedText("Keep a few recordings from a building the model has never seen for the final check.")
            } else {
                p.next?.let { MutedText(it) }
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
                            context.startActivity(Intent.createChooser(send, "Share tap dataset"))
                        }
                    },
                    enabled = state.recordings.isNotEmpty() && !state.recording,
                ) { Text("Share dataset") }
                OutlinedButton(onClick = vm::deleteLast, enabled = state.recordings.isNotEmpty() && !state.recording) { Text("Delete last") }
            }
            MutedText("Unzip into ml/ and run: python -m thattu_ml.train --data data")
            for (r in state.recordings.takeLast(5).reversed()) {
                Text(r.path, color = Brand.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
