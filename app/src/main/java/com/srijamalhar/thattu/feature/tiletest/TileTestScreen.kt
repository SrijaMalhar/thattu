package com.srijamalhar.thattu.feature.tiletest

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.srijamalhar.thattu.core.acoustic.TapVerdict
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.asString
import com.srijamalhar.thattu.ui.components.MeterRow
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.StatTile
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.components.Waveform
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict

/** Room names as stored in the signed record (English), with the words shown on the button. */
private val ROOMS = listOf(
    "Living room" to R.string.room_living,
    "Kitchen" to R.string.room_kitchen,
    "Bedroom" to R.string.room_bedroom,
    "Bathroom" to R.string.room_bathroom,
    "Balcony" to R.string.room_balcony,
)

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
    // A pulse on every verdict, stronger for hollow, so a person kneeling with the phone on the floor
    // knows the tap counted without looking at the screen.
    val haptics = LocalHapticFeedback.current
    val heard = state.lastLabel?.let { state.results[it] }
    LaunchedEffect(heard) {
        val v = heard?.assessment?.verdict ?: return@LaunchedEffect
        haptics.performHapticFeedback(if (v == TapVerdict.HOLLOW) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
    }
    // The microphone stays on only while this screen is visible.
    DisposableEffect(Unit) { onDispose { vm.stopListening() } }

    ScreenFrame(stringResource(R.string.title_tile), onBack) {
        MutedText(stringResource(R.string.tile_intro))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((room, name) in ROOMS) {
                val on = room == state.room
                if (on) Button(onClick = {}) { Text(stringResource(name)) } else OutlinedButton(onClick = { vm.setRoom(room) }) { Text(stringResource(name)) }
            }
        }

        SectionCard {
            Text(stringResource(R.string.tile_calibrate_heading), style = MaterialTheme.typography.titleMedium)
            MutedText(
                stringResource(if (state.usingModel) R.string.tile_calibrate_model else R.string.tile_calibrate_hint),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.startCalibration(); listen() }) { Text(stringResource(if (state.calibrated) R.string.tile_recalibrate else R.string.tile_calibrate)) }
                when {
                    state.calibrating -> VerdictChip(stringResource(R.string.tile_heard_of, state.referenceTaps), Verdict.Warn)
                    state.calibrated -> VerdictChip(stringResource(R.string.tile_calibrated), Verdict.Good)
                }
            }
        }

        SectionCard {
            Text(stringResource(R.string.tile_tap_heading), style = MaterialTheme.typography.titleMedium)
            MutedText(stringResource(R.string.tile_tap_hint))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.listening) {
                    OutlinedButton(onClick = vm::stopListening) { Text(stringResource(R.string.tile_stop_listening)) }
                    VerdictChip(stringResource(R.string.tile_listening), Brand.Teal)
                } else {
                    Button(onClick = listen) { Text(stringResource(R.string.tile_start_listening)) }
                }
                OutlinedButton(onClick = vm::clearBoard) { Text(stringResource(R.string.clear)) }
            }
            TileBoard(state.results, state.selected, vm::select)
        }

        state.message?.let { Text(it.asString(), color = Verdict.Warn) }

        val label = state.lastLabel
        val result = label?.let { state.results[it] }
        val wave = state.lastWave
        if (result != null && wave != null) {
            SectionCard {
                Text(stringResource(R.string.tile_last_tap, label), style = MaterialTheme.typography.titleMedium)
                val verdict = result.assessment.verdict
                VerdictChip(stringResource(verdictLabel(verdict)), verdictColor(verdict))
                MeterRow(stringResource(R.string.tile_hollow_probability), result.assessment.hollowProbability, Brand.Orange)
                MeterRow(stringResource(R.string.measurement_confidence), result.assessment.measurementConfidence, Brand.Teal)
                WhyBars(result.reasons)
                Waveform(wave, state.lastOnset, verdictColor(verdict))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(stringResource(R.string.tile_stat_centroid), "${result.features.centroidHz.toInt()} Hz")
                    StatTile(stringResource(R.string.tile_stat_low_band), "${(result.features.lowBandRatio * 100).toInt()}%")
                    StatTile(stringResource(R.string.tile_stat_ring), "${result.features.decayMs.toInt()} ms")
                    StatTile(stringResource(R.string.tile_stat_snr), "${result.features.snrDb.toInt()} dB")
                }
            }
        }
    }
}
