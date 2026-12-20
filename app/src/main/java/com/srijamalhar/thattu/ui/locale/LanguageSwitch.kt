package com.srijamalhar.thattu.ui.locale

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.ui.components.MutedText

/** English, ಕನ್ನಡ, हिन्दी: each name in its own script, so it can be found by someone who reads only that one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguageSwitch() {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val current = remember(configuration) { AppLocales.current(context) }
    MutedText(stringResource(R.string.language_label))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (language in AppLanguage.entries) {
            val name = stringResource(language.nameRes())
            if (language == current) {
                Button(onClick = {}) { Text(name) }
            } else {
                OutlinedButton(onClick = { context.findActivity()?.let { AppLocales.set(it, language) } }) { Text(name) }
            }
        }
    }
}

private fun AppLanguage.nameRes(): Int = when (this) {
    AppLanguage.ENGLISH -> R.string.language_english
    AppLanguage.KANNADA -> R.string.language_kannada
    AppLanguage.HINDI -> R.string.language_hindi
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
