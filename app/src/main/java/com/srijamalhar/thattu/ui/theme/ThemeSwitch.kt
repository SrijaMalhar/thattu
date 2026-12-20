package com.srijamalhar.thattu.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.ui.components.MutedText

/** Dark or light. Site visits happen on open balconies at noon, where a dark screen washes out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeSwitch() {
    val context = LocalContext.current
    MutedText(stringResource(R.string.theme_label))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (light in listOf(false, true)) {
            val name = stringResource(if (light) R.string.theme_light else R.string.theme_dark)
            if (ThemeMode.light == light) {
                Button(onClick = {}) { Text(name) }
            } else {
                OutlinedButton(onClick = { ThemeChoice.set(context, light) }) { Text(name) }
            }
        }
    }
}
