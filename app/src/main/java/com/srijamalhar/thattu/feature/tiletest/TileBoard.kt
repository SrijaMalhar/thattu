package com.srijamalhar.thattu.feature.tiletest

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.acoustic.TapVerdict
import com.srijamalhar.thattu.ui.components.verdictMark
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict

@StringRes
fun verdictLabel(v: TapVerdict): Int = when (v) {
    TapVerdict.SOLID -> R.string.verdict_solid
    TapVerdict.UNCERTAIN -> R.string.verdict_uncertain
    TapVerdict.HOLLOW -> R.string.verdict_hollow
    TapVerdict.RETAKE -> R.string.verdict_retake
}

fun verdictColor(v: TapVerdict): Color = when (v) {
    TapVerdict.SOLID -> Verdict.Good
    TapVerdict.UNCERTAIN -> Verdict.Warn
    TapVerdict.HOLLOW -> Verdict.Bad
    TapVerdict.RETAKE -> Verdict.Neutral
}

/** The 3×3 heat-map: untested tiles stay tile-coloured, tested ones take their verdict colour. */
@Composable
fun TileBoard(results: Map<String, TileResult>, selected: String, onSelect: (String) -> Unit) {
    Column(
        Modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Brand.Grout)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (row in TILE_LABELS.chunked(3)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (label in row) {
                    val result = results[label]
                    val fill = result?.let { verdictColor(it.assessment.verdict) } ?: Brand.Tile
                    val ink = if (result == null) Color(0xFF5B4A2C) else Color.White
                    val isSelected = label == selected
                    val spoken = if (result == null) {
                        stringResource(R.string.tile_a11y_untested, label)
                    } else {
                        stringResource(
                            R.string.tile_a11y,
                            label,
                            stringResource(verdictLabel(result.assessment.verdict)),
                            (result.assessment.hollowProbability * 100).toInt(),
                        )
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(fill)
                            .then(if (label == selected) Modifier.border(3.dp, Brand.Teal, RoundedCornerShape(8.dp)) else Modifier)
                            .clickable { onSelect(label) }
                            .semantics(mergeDescendants = true) {
                                contentDescription = spoken
                                role = Role.Button
                                this.selected = isSelected
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val mark = result?.let { verdictMark(verdictColor(it.assessment.verdict)) }
                            Text(mark?.let { "$it $label" } ?: label, color = ink, fontWeight = FontWeight.Bold)
                            if (result != null) {
                                Text(
                                    stringResource(R.string.percent_hollow, (result.assessment.hollowProbability * 100).toInt()),
                                    color = ink,
                                    fontSize = 11.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
