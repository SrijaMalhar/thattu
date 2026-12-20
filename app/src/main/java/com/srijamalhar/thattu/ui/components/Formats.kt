package com.srijamalhar.thattu.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "20 Dec 2026", with the month in the app's language (ಡಿಸೆಂ, दिसं.). */
@Composable
fun rememberDayFormatter(): DateTimeFormatter {
    val locale = LocalConfiguration.current.locales[0] ?: Locale.ENGLISH
    return remember(locale) { DateTimeFormatter.ofPattern("d MMM yyyy", locale).withZone(ZoneId.systemDefault()) }
}

/** A record's measurement in words: "32% hollow", "drains", "0.45 mm"; null when it has none. */
@Composable
fun measurementText(r: EvidenceRecord?): String? {
    val m = r?.measurement ?: return null
    return when (m.unit) {
        "p_hollow" -> stringResource(R.string.percent_hollow, (m.value * 100).toInt())
        "ponds" -> stringResource(if (m.value >= 1.0) R.string.reading_pools else R.string.reading_drains)
        else -> String.format(Locale.ROOT, "%.2f %s", m.value, m.unit)
    }
}
