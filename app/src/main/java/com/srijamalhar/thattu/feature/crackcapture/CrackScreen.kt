package com.srijamalhar.thattu.feature.crackcapture

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.platform.camera.CameraFrames
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.StatTile
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.components.WithCameraPermission
import com.srijamalhar.thattu.ui.components.toImageBitmap
import com.srijamalhar.thattu.ui.components.toOverlay
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CrackScreen(onBack: () -> Unit) {
    val vm: CrackViewModel = viewModel(factory = CrackViewModel.factory(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()

    ScreenFrame("Crack width", onBack) {
        MutedText("Put a coin or ruler beside the crack, fill the frame with both, and capture. Then tap the two ends of the reference.")
        WithCameraPermission {
            val image = state.captured
            if (image == null) {
                CameraFrames(
                    Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(16.dp)),
                    maxWidth = 960,
                    onFrame = vm::onFrame,
                )
                Button(onClick = vm::capture) { Text("Capture") }
            } else {
                val bitmap = remember(image) { image.toImageBitmap() }
                val overlay = remember(state.mask) { state.mask?.toOverlay(0xB3EF4444.toInt()) }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(image.width.toFloat() / image.height)
                        .clip(RoundedCornerShape(16.dp))
                        .pointerInput(image) {
                            detectTapGestures { tap ->
                                vm.tapImage(tap.x * image.width / size.width, tap.y * image.height / size.height)
                            }
                        },
                ) {
                    Image(bitmap, "Captured wall", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                    overlay?.let { Image(it, "Detected crack", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
                    Canvas(Modifier.fillMaxSize()) {
                        val sx = size.width / image.width
                        val sy = size.height / image.height
                        val pts = state.refPoints.map { Offset(it.first * sx, it.second * sy) }
                        if (pts.size == 2) drawLine(Brand.Yellow, pts[0], pts[1], 4f)
                        pts.forEach { drawCircle(Brand.Yellow, 10f, it) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(state.refMm, vm::setRefMm, label = { Text("Reference length (mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::measure, enabled = !state.busy) { Text(if (state.busy) "Measuring…" else "Measure") }
                    OutlinedButton(onClick = vm::retake) { Text("Retake") }
                }
            }
        }
        state.message?.let { Text(it, color = Verdict.Warn) }

        state.result?.let { m ->
            SectionCard {
                Text("%.2f mm at its widest".format(Locale.ROOT, m.maxWidthMm), style = MaterialTheme.typography.headlineSmall)
                if (m.category.needsEngineer) {
                    VerdictChip("${m.category.label}: show a structural engineer", Verdict.Bad, onColor = Brand.Ink)
                } else {
                    VerdictChip(m.category.label, if (m.category.ordinal >= 2) Verdict.Warn else Verdict.Good)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile("Typical width", "%.2f mm".format(Locale.ROOT, m.meanWidthMm))
                    StatTile("Length", "%.0f mm".format(Locale.ROOT, m.lengthMm))
                    StatTile("Measurement", "${(m.measurementConfidence * 100).toInt()}% confident")
                }
                OutlinedTextField(state.location, vm::setLocation, label = { Text("Where is it?") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(onClick = vm::save, enabled = !state.saved) { Text(if (state.saved) "Saved to evidence" else "Save to evidence") }
            }
        }
    }
}
