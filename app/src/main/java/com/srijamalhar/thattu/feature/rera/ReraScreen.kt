package com.srijamalhar.thattu.feature.rera

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.rera.ClaimStage
import com.srijamalhar.thattu.core.rera.LetterLanguage
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.asString
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict

private fun stageChip(stage: ClaimStage) = when (stage) {
    ClaimStage.OUTSIDE_LIABILITY -> R.string.stage_outside to Verdict.Neutral
    ClaimStage.AWAITING_REPAIR -> R.string.stage_awaiting to Verdict.Warn
    ClaimStage.RESCAN_DUE -> R.string.stage_rescan_due to Verdict.Warn
    ClaimStage.FIXED -> R.string.change_fixed to Verdict.Good
    ClaimStage.ESCALATE -> R.string.stage_escalate to Verdict.Bad
}

@Composable
fun ReraScreen(onBack: () -> Unit) {
    val vm: ReraViewModel = viewModel(factory = ReraViewModel.factory(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.serveNotice() }

    ScreenFrame(stringResource(R.string.title_rera), onBack) {
        MutedText(stringResource(R.string.rera_intro))

        SectionCard {
            Text(stringResource(R.string.rera_your_flat), style = MaterialTheme.typography.titleMedium)
            val d = state.details
            OutlinedTextField(d.ownerName, { vm.editDetails(d.copy(ownerName = it)) }, label = { Text(stringResource(R.string.rera_your_name)) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(d.flat, { vm.editDetails(d.copy(flat = it)) }, label = { Text(stringResource(R.string.rera_flat_number)) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(d.project, { vm.editDetails(d.copy(project = it)) }, label = { Text(stringResource(R.string.rera_project)) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(d.reraRegistration, { vm.editDetails(d.copy(reraRegistration = it)) }, label = { Text(stringResource(R.string.rera_registration)) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(d.builder, { vm.editDetails(d.copy(builder = it)) }, label = { Text(stringResource(R.string.rera_builder)) }, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = vm::saveDetails) { Text(stringResource(R.string.rera_save_details)) }
        }

        SectionCard {
            Text(stringResource(R.string.rera_serve_heading), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(state.possessionInput, vm::editPossession, label = { Text(stringResource(R.string.rera_possession_date)) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(state.servedInput, vm::editServed, label = { Text(stringResource(R.string.rera_notice_date)) }, modifier = Modifier.fillMaxWidth())
            state.error?.let { Text(it.asString(), color = Verdict.Bad) }
            Button(onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.serveNotice()
            }) { Text(stringResource(R.string.rera_start_clock)) }
        }

        val claim = state.claim
        val stage = state.stage
        if (claim != null && stage != null) {
            SectionCard {
                val days = state.daysLeft ?: 0
                Text(
                    if (days >= 0) pluralStringResource(R.plurals.rera_days_left, days.toInt(), days.toInt()) else pluralStringResource(R.plurals.rera_days_past, (-days).toInt(), (-days).toInt()),
                    style = MaterialTheme.typography.headlineSmall,
                )
                MutedText(stringResource(R.string.rera_repair_due, claim.claim.repairDueOn.toString()))
                val (labelRes, colour) = stageChip(stage)
                val label = stringResource(labelRes)
                if (colour == Verdict.Bad || colour == Verdict.Neutral) {
                    VerdictChip(label, colour, onColor = Brand.OnStrong)
                } else {
                    VerdictChip(label, colour)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.rescan(fixed = true) }) { Text(stringResource(R.string.rera_rescan_fixed)) }
                    OutlinedButton(onClick = { vm.rescan(fixed = false) }) { Text(stringResource(R.string.rera_rescan_still_there)) }
                }
            }
            val letterTitle = stringResource(state.letterTitle)
            SectionCard {
                Text(letterTitle, style = MaterialTheme.typography.titleMedium)
                if (state.canChooseLanguage) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((lang, label) in listOf(LetterLanguage.ENGLISH to stringResource(R.string.language_english), LetterLanguage.KANNADA to stringResource(R.string.language_kannada))) {
                            if (state.language == lang) {
                                Button(onClick = { vm.chooseLanguage(lang) }) { Text(label) }
                            } else {
                                OutlinedButton(onClick = { vm.chooseLanguage(lang) }) { Text(label) }
                            }
                        }
                    }
                }
                SelectionContainer { Text(state.letter, fontFamily = FontFamily.Monospace, fontSize = 12.sp) }
                Button(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, state.letter)
                    context.startActivity(Intent.createChooser(send, letterTitle))
                }) { Text(stringResource(R.string.share)) }
            }
        }
    }
}
