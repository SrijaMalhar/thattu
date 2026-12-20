package com.srijamalhar.thattu.feature.ponding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.vision.PondingVerdict
import com.srijamalhar.thattu.platform.camera.CameraFrames
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.asString
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.components.WithCameraPermission
import com.srijamalhar.thattu.ui.components.toOverlay
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict

@Composable
fun PondingScreen(onBack: () -> Unit) {
    val vm: PondingViewModel = viewModel(factory = PondingViewModel.factory(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()

    ScreenFrame(stringResource(R.string.title_ponding), onBack) {
        MutedText(stringResource(R.string.ponding_intro))
        WithCameraPermission {
            Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(16.dp))) {
                CameraFrames(Modifier.fillMaxSize(), maxWidth = 200, onFrame = vm::onFrame)
                val overlay = remember(state.wet) { state.wet?.toOverlay(0x803B82F6.toInt()) }
                overlay?.let { Image(it, stringResource(R.string.ponding_wet_area), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Canvas(Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2, size.height / 2)
                    drawCircle(Brand.Yellow, size.minDimension * 0.06f, c, style = Stroke(4f))
                    drawLine(Brand.Yellow, Offset(c.x - 40f, c.y), Offset(c.x + 40f, c.y), 3f)
                    drawLine(Brand.Yellow, Offset(c.x, c.y - 40f), Offset(c.x, c.y + 40f), 3f)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (state.phase) {
                PondingPhase.AIM -> Button(onClick = vm::recordDryFloor) { Text(stringResource(R.string.ponding_record_dry)) }
                PondingPhase.TRACKING -> OutlinedButton(onClick = vm::stop) { Text(stringResource(R.string.stop)) }
                PondingPhase.DONE -> OutlinedButton(onClick = vm::restart) { Text(stringResource(R.string.ponding_test_again)) }
            }
        }
        state.message?.takeIf { state.phase == PondingPhase.TRACKING }?.let { Text(it.asString(), color = Brand.Muted) }

        state.reading?.let { r ->
            SectionCard {
                when (r.verdict) {
                    PondingVerdict.SPREADING -> VerdictChip(stringResource(R.string.ponding_spreading), Verdict.Warn)
                    PondingVerdict.REACHES_DRAIN -> VerdictChip(stringResource(R.string.ponding_reaches), Verdict.Good)
                    PondingVerdict.PONDS_AWAY -> VerdictChip(stringResource(R.string.ponding_pools), Verdict.Bad, onColor = Brand.OnStrong)
                }
                Text(stringResource(R.string.ponding_wet_fraction, (r.wetFraction * 100).toInt()), style = MaterialTheme.typography.bodyLarge)
                r.flowDeg?.let { MutedText(stringResource(R.string.ponding_flow, it.toInt())) }
                MutedText(stringResource(R.string.ponding_confidence, (r.measurementConfidence * 100).toInt(), r.frames))
                if (state.phase == PondingPhase.DONE) {
                    Button(onClick = vm::save, enabled = !state.saved) { Text(stringResource(if (state.saved) R.string.saved_to_evidence else R.string.save_to_evidence)) }
                }
            }
        }
    }
}
