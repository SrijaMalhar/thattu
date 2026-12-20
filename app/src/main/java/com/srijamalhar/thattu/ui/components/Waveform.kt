package com.srijamalhar.thattu.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.srijamalhar.thattu.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.unit.dp
import com.srijamalhar.thattu.ui.theme.Brand
import kotlin.math.abs
import kotlin.math.max

/** Min/max envelope of one tap with a dashed marker at its onset. */
@Composable
fun Waveform(samples: FloatArray, onsetIndex: Int, color: Color) {
    val description = stringResource(R.string.waveform_a11y)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(90.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brand.Background)
            .semantics { contentDescription = description },
    ) {
        val mid = size.height / 2
        var peak = 1e-6f
        for (v in samples) peak = max(peak, abs(v))
        val columns = size.width.toInt().coerceAtLeast(1)
        val step = samples.size.toFloat() / columns
        for (x in 0 until columns) {
            var lo = 0f
            var hi = 0f
            val from = (x * step).toInt()
            val to = ((x + 1) * step).toInt().coerceAtMost(samples.size)
            for (i in from until to) {
                lo = minOf(lo, samples[i])
                hi = maxOf(hi, samples[i])
            }
            drawLine(color, Offset(x.toFloat(), mid - hi / peak * (mid - 4)), Offset(x.toFloat(), mid - lo / peak * (mid - 4)), 1.5f)
        }
        val onsetX = onsetIndex.toFloat() / samples.size * size.width
        drawLine(Brand.Heading, Offset(onsetX, 0f), Offset(onsetX, size.height), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
    }
}
