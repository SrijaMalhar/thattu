package com.srijamalhar.thattu.feature.inspection

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.locale.LanguageSwitch
import com.srijamalhar.thattu.ui.navigation.Routes
import com.srijamalhar.thattu.ui.theme.Brand

private data class Entry(val route: String, @StringRes val title: Int, @StringRes val line: Int)

private val entries = listOf(
    Entry(Routes.TILE, R.string.title_tile, R.string.line_tile),
    Entry(Routes.SLOPE, R.string.title_slope, R.string.line_slope),
    Entry(Routes.PONDING, R.string.title_ponding, R.string.line_ponding),
    Entry(Routes.CRACK, R.string.title_crack, R.string.line_crack),
    Entry(Routes.TIMELINE, R.string.title_timeline, R.string.line_timeline),
    Entry(Routes.TENANCY, R.string.title_tenancy, R.string.line_tenancy),
    Entry(Routes.VAULT, R.string.title_vault, R.string.line_vault),
    Entry(Routes.RERA, R.string.title_rera, R.string.line_rera),
    Entry(Routes.RECORD_TAPS, R.string.title_record_taps, R.string.line_record_taps),
)

@Composable
fun HomeScreen(onOpen: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Brand.Background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = stringResource(R.string.home_mascot),
                modifier = Modifier.size(84.dp).clip(CircleShape).background(Brand.SurfaceHigh),
            )
            Column(Modifier.padding(start = 12.dp)) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall)
                Text(stringResource(R.string.tagline), color = Brand.Yellow, style = MaterialTheme.typography.titleMedium)
            }
        }
        MutedText(stringResource(R.string.home_intro))
        LanguageSwitch()
        for (e in entries) {
            SectionCard(Modifier.clickable { onOpen(e.route) }) {
                Text(stringResource(e.title), style = MaterialTheme.typography.titleMedium)
                MutedText(stringResource(e.line))
            }
        }
    }
}
