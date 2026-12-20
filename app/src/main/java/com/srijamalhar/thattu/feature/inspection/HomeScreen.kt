package com.srijamalhar.thattu.feature.inspection

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.locale.LanguageSwitch
import com.srijamalhar.thattu.ui.navigation.Routes
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.ThemeSwitch

private data class Entry(val route: String, @StringRes val title: Int, @StringRes val line: Int)

private val entries = listOf(
    Entry(Routes.DEVICE, R.string.title_device, R.string.line_device),
    Entry(Routes.TILE, R.string.title_tile, R.string.line_tile),
    Entry(Routes.SLOPE, R.string.title_slope, R.string.line_slope),
    Entry(Routes.PONDING, R.string.title_ponding, R.string.line_ponding),
    Entry(Routes.CRACK, R.string.title_crack, R.string.line_crack),
    Entry(Routes.TIMELINE, R.string.title_timeline, R.string.line_timeline),
    Entry(Routes.TENANCY, R.string.title_tenancy, R.string.line_tenancy),
    Entry(Routes.VAULT, R.string.title_vault, R.string.line_vault),
    Entry(Routes.RERA, R.string.title_rera, R.string.line_rera),
)

/**
 * Home shows only what a homebuyer needs. The tap recorder is a dataset tool for the team, so it sits
 * behind a long-press on the version label instead of on the main list (spec item C7).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "dev"
    }
    val recorderLabel = stringResource(R.string.home_version_long_press)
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
                Text(stringResource(R.string.tagline), color = Brand.Heading, style = MaterialTheme.typography.titleMedium)
            }
        }
        MutedText(stringResource(R.string.home_intro))
        LanguageSwitch()
        ThemeSwitch()
        Card(
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).clickable { onOpen(Routes.INSPECT) },
            colors = CardDefaults.cardColors(containerColor = Brand.Yellow, contentColor = Brand.OnYellow),
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.title_inspect), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.line_inspect), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text(stringResource(R.string.home_my_flat), style = MaterialTheme.typography.titleSmall, color = Brand.Muted)
        for (e in entries) {
            SectionCard(Modifier.clickable { onOpen(e.route) }) {
                Text(stringResource(e.title), style = MaterialTheme.typography.titleMedium)
                MutedText(stringResource(e.line))
            }
        }
        Text(
            stringResource(R.string.home_version, version),
            color = Brand.Muted,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .combinedClickable(
                    onClick = {},
                    onLongClickLabel = recorderLabel,
                    onLongClick = { onOpen(Routes.RECORD_TAPS) },
                )
                .padding(12.dp),
        )
    }
}
