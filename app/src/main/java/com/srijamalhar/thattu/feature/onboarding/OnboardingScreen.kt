package com.srijamalhar.thattu.feature.onboarding

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.locale.LanguageSwitch
import com.srijamalhar.thattu.ui.theme.Brand

/** First-run flag. Plain SharedPreferences, read synchronously so the first frame is the right screen. */
object Onboarding {
    private const val PREFS = "thattu_onboarding"
    private const val DONE = "done"

    fun done(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(DONE, false)

    fun markDone(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(DONE, true).apply()
    }
}

private class Page(val title: Int, val body: Int)

private val PAGES = listOf(
    Page(R.string.onb_1_title, R.string.onb_1_body),
    Page(R.string.onb_2_title, R.string.onb_2_body),
    Page(R.string.onb_3_title, R.string.onb_3_body),
)

/**
 * Three screens before the first inspection (spec item C1): what Thattu does, with the language
 * picked first; the privacy promise; and why it calibrates on a solid tile. Ends in the guided flow.
 */
@Composable
fun OnboardingScreen(onInspect: () -> Unit, onHome: () -> Unit) {
    val context = LocalContext.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    val p = PAGES[page]
    val finish = { go: () -> Unit -> Onboarding.markDone(context); go() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Brand.Background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = Brand.Heading)
            if (page < PAGES.lastIndex) TextButton(onClick = { finish(onHome) }) { Text(stringResource(R.string.onb_skip), color = Brand.Teal) }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = stringResource(R.string.home_mascot),
                modifier = Modifier.size(140.dp).clip(CircleShape).background(Brand.SurfaceHigh),
            )
        }
        Text(stringResource(p.title), style = MaterialTheme.typography.headlineSmall)
        MutedText(stringResource(p.body))
        if (page == 0) LanguageSwitch()

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PAGES.indices.forEach { i ->
                Box(Modifier.size(if (i == page) 12.dp else 8.dp).clip(CircleShape).background(if (i == page) Brand.Yellow else Brand.Outline))
            }
        }

        if (page < PAGES.lastIndex) {
            Button(onClick = { page++ }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.onb_next)) }
        } else {
            Button(onClick = { finish(onInspect) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.onb_start)) }
            OutlinedButton(onClick = { finish(onHome) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.onb_home)) }
        }
    }
}
