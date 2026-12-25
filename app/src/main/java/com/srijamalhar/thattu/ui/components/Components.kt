package com.srijamalhar.thattu.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict

/** Plain screen frame: back link, title, scrolling content. */
@Composable
fun ScreenFrame(title: String, onBack: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Brand.Background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (onBack != null) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back), color = Brand.Teal) }
        }
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        content()
    }
}

@Composable
fun SectionCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Brand.Surface)
            .border(1.dp, Brand.Outline, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
fun VerdictChip(text: String, color: Color, onColor: Color = Color(0xFF06140C)) {
    Text(
        // A mark as well as a colour, so the verdict reads without colour vision and in greyscale.
        verdictMark(color)?.let { "$it  $text" } ?: text,
        color = onColor,
        fontWeight = FontWeight.ExtraBold,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(color)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

/** ✓ good, ! warning, ✕ bad, ↻ retake: the shape that goes with each verdict colour. */
fun verdictMark(color: Color): String? = when (color) {
    Verdict.Good -> "✓"
    Verdict.Warn -> "!"
    Verdict.Bad -> "✕"
    Verdict.Neutral -> "↻"
    else -> null
}

/** Label, a filled bar and the percentage. */
@Composable
fun MeterRow(label: String, fraction: Double, color: Color) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Brand.Muted, style = MaterialTheme.typography.bodyMedium)
            Text("${(fraction * 100).toInt()}%", fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier
                .padding(top = 4.dp)
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(Brand.SurfaceHigh),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.toFloat().coerceIn(0f, 1f))
                    .height(10.dp)
                    .background(color),
            )
        }
    }
}

@Composable
fun MutedText(text: String) {
    Text(text, color = Brand.Muted, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Brand.SurfaceHigh)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .width(140.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(label, color = Brand.Muted, style = MaterialTheme.typography.bodyMedium)
        Text(value, fontWeight = FontWeight.Bold)
    }
}
