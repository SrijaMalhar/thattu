package com.srijamalhar.thattu.feature.tiletest

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.core.acoustic.TapVerdict
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.components.MeterRow
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.StatTile
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.components.Waveform
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict

private val ROOMS = listOf("Living room", "Kitchen", "Bedroom", "Bathroom", "Balcony")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TileTestScreen(onBack: () -> Unit) {
    val container = appContainer()
    val vm: TileTestViewModel = viewModel(factory = TileTestViewModel.factory(container))
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.startListening()
    }
    val listen = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            vm.startListening()
        } else {
            askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    // The microphone stays on only while this screen is visible.
    DisposableEffect(Unit) { onDispose { vm.stopListening() } }

    ScreenFrame("Tap test", onBack) {
        MutedText("Tap each tile with a coin. A solid tile clicks; a tile over a void rings like a small drum.")

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (room in ROOMS) {
                val on = room == state.room
                if (on) Button(onClick = {}) { Text(room) } else OutlinedButton(onClick = { vm.setRoom(room) }) { Text(room) }
            }
        }

        SectionCard {
            Text("1 · Calibrate", style = MaterialTheme.typography.titleMedium)
            MutedText(
                if (state.usingModel) {
                    "A trained model is scoring taps. Calibrating on a solid tile switches to this floor's own baseline."
                } else {
                    "Tap a tile you know is solid three times. Every floor rings differently."
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.startCalibration(); listen() }) { Text(if (state.calibrated) "Recalibrate" else "Calibrate") }
                when {
                    state.calibrating -> VerdictChip("heard ${state.referenceTaps} of 3", Verdict.Warn)
                    state.calibrated -> VerdictChip("calibrated", Verdict.Good)
                }
            }
        }

        SectionCard {
            Text("2 · Tap the floor", style = MaterialTheme.typography.titleMedium)
            MutedText("Select a tile, then tap it. The selection moves on by itself.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.listening) {
                    OutlinedButton(onClick = vm::stopListening) { Text("Stop listening") }
                    VerdictChip("listening", Brand.Teal)
                } else {
                    Button(onClick = listen) { Text("Start listening") }
                }
                OutlinedButton(onClick = vm::clearBoard) { Text("Clear") }
            }
            TileBoard(state.results, state.selected, vm::select)
        }

        state.message?.let { Text(it, color = Verdict.Warn) }

        val label = state.lastLabel
        val result = label?.let { state.results[it] }
        val wave = state.lastWave
        if (result != null && wave != null) {
            SectionCard {
                Text("Last tap · tile $label", style = MaterialTheme.typography.titleMedium)
                val verdict = result.assessment.verdict
                VerdictChip(if (verdict == TapVerdict.RETAKE) "RETAKE" else verdict.name, verdictColor(verdict))
                MeterRow("Hollow probability", result.assessment.hollowProbability, Brand.Orange)
                MeterRow("Measurement confidence", result.assessment.measurementConfidence, Brand.Teal)
                Waveform(wave, state.lastOnset, verdictColor(verdict))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("Centroid", "${result.features.centroidHz.toInt()} Hz")
                    StatTile("Below 1 kHz", "${(result.features.lowBandRatio * 100).toInt()}%")
                    StatTile("Ring time", "${result.features.decayMs.toInt()} ms")
                    StatTile("Over the room", "${result.features.snrDb.toInt()} dB")
                }
            }
        }
    }
}
