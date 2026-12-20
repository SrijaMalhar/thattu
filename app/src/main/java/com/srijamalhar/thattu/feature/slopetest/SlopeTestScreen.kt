package com.srijamalhar.thattu.feature.slopetest

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.slope.DrainVerdict
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.asString
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict
import java.util.Locale

@Composable
fun SlopeTestScreen(onBack: () -> Unit) {
    val vm: SlopeTestViewModel = viewModel(factory = SlopeTestViewModel.factory(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()
    DisposableEffect(Unit) {
        vm.startLive()
        onDispose { vm.stopLive() }
    }

    ScreenFrame(stringResource(R.string.title_slope), onBack) {
        MutedText(stringResource(R.string.slope_intro))
        if (!state.sensorAvailable) Text(stringResource(R.string.slope_no_sensor), color = Verdict.Bad)
        state.message?.let { Text(it.asString(), color = Verdict.Bad) }

        SectionCard {
            state.liveTiltDeg?.let { Text(stringResource(R.string.slope_live, "%.2f".format(Locale.ROOT, it)), color = Brand.Muted) }
            val label = when (state.step) {
                SlopeStep.FIRST -> R.string.slope_reading_1
                SlopeStep.TURN -> R.string.slope_reading_2
                SlopeStep.DONE -> R.string.slope_done
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = vm::measure, enabled = !state.measuring && state.step != SlopeStep.DONE && state.sensorAvailable) {
                    Text(stringResource(if (state.measuring) R.string.slope_hold_still else label))
                }
                OutlinedButton(onClick = vm::restart) { Text(stringResource(R.string.slope_start_over)) }
            }
        }

        val result = state.result
        val drain = state.drain
        if (result != null && drain != null) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DrainArrow(result.downhillDeg)
                    Column(Modifier.padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.slope_fall, "%.1f".format(Locale.ROOT, result.fallMmPerM)), style = MaterialTheme.typography.headlineSmall)
                        MutedText(stringResource(R.string.slope_detail, "%.2f".format(Locale.ROOT, result.tiltDeg), "%.1f".format(Locale.ROOT, drain.fallTowardDrainMmPerM)))
                        when (drain.verdict) {
                            DrainVerdict.DRAINS -> VerdictChip(stringResource(R.string.slope_drains), Verdict.Good)
                            DrainVerdict.TOO_FLAT -> VerdictChip(stringResource(R.string.slope_too_flat), Verdict.Warn)
                            DrainVerdict.FALLS_AWAY -> VerdictChip(stringResource(R.string.slope_falls_away), Verdict.Bad)
                        }
                    }
                }
                state.naiveFallMmPerM?.let {
                    Text(
                        stringResource(R.string.slope_naive, "%.1f".format(Locale.ROOT, it)),
                        color = Brand.Muted,
                        fontWeight = FontWeight.Normal,
                    )
                }
            }
        }
    }
}

/** Arrow pointing the way water runs; straight up means toward the drain. */
@Composable
private fun DrainArrow(downhillDeg: Double) {
    Canvas(Modifier.size(110.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(Brand.Outline, radius = size.minDimension / 2 - 4, center = c, style = Stroke(3f))
        rotate(downhillDeg.toFloat(), pivot = c) {
            val tip = Offset(c.x, size.height * 0.18f)
            drawLine(Brand.Orange, Offset(c.x, size.height * 0.8f), tip, 12f, StrokeCap.Round)
            drawLine(Brand.Orange, tip, Offset(c.x - size.width * 0.12f, tip.y + size.height * 0.16f), 12f, StrokeCap.Round)
            drawLine(Brand.Orange, tip, Offset(c.x + size.width * 0.12f, tip.y + size.height * 0.16f), 12f, StrokeCap.Round)
        }
    }
}
