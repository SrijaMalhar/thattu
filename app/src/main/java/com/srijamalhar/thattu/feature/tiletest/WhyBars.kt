package com.srijamalhar.thattu.feature.tiletest

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.acoustic.TapCue
import com.srijamalhar.thattu.core.acoustic.TapReason
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.theme.Brand
import kotlin.math.abs

/** A push of this size fills half the bar. The hollow line sits at a total push of 3. */
private const val FULL_PUSH = 3.0

/**
 * "Why" bars for one tap (spec item C5): each cue the baseline listens for, the tap's value against
 * the solid tile from calibration, and a bar from the centre that leans left towards solid or right
 * towards hollow. The bars are the scorer's own pushes, so together they are the verdict.
 */
@Composable
fun WhyBars(reasons: List<TapReason>) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.why_heading), style = MaterialTheme.typography.titleSmall)
        if (reasons.isEmpty()) {
            MutedText(stringResource(R.string.why_model_note))
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.why_towards_solid), color = Brand.Teal, style = MaterialTheme.typography.labelSmall)
                Text(stringResource(R.string.why_towards_hollow), color = Brand.Orange, style = MaterialTheme.typography.labelSmall)
            }
            for (r in reasons) ReasonRow(r)
        }
    }
}

@Composable
private fun ReasonRow(r: TapReason) {
    val name = stringResource(cueName(r.cue))
    val towards = stringResource(if (r.push >= 0) R.string.why_towards_hollow else R.string.why_towards_solid)
    val values = stringResource(R.string.why_vs_reference, format(r.cue, r.value), format(r.cue, r.reference))
    val spoken = "$name, $values, $towards"
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            Text(values, color = Brand.Muted, style = MaterialTheme.typography.bodySmall)
        }
        val half = (abs(r.push) / FULL_PUSH).coerceIn(0.0, 1.0).toFloat()
        Row(
            Modifier
                .padding(top = 4.dp)
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(Brand.SurfaceHigh),
        ) {
            // Left half fills from the centre outwards for a push towards solid.
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterEnd) {
                if (r.push < 0) Box(Modifier.fillMaxWidth(half).fillMaxHeight().background(Brand.Teal))
            }
            Box(Modifier.width(2.dp).fillMaxHeight().background(Brand.Muted))
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                if (r.push > 0) Box(Modifier.fillMaxWidth(half).fillMaxHeight().background(Brand.Orange))
            }
        }
    }
}

private fun cueName(cue: TapCue): Int = when (cue) {
    TapCue.RING_TIME -> R.string.tile_stat_ring
    TapCue.LOW_BAND -> R.string.tile_stat_low_band
    TapCue.CENTROID -> R.string.tile_stat_centroid
}

/** Numbers with their units; units are symbols (ms, %, Hz), the same in every language. */
private fun format(cue: TapCue, v: Double): String = when (cue) {
    TapCue.RING_TIME -> "${v.toInt()} ms"
    TapCue.LOW_BAND -> "${(v * 100).toInt()}%"
    TapCue.CENTROID -> "${v.toInt()} Hz"
}
