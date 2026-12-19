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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.core.rera.ClaimStage
import com.srijamalhar.thattu.core.rera.LetterLanguage
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict

private fun stageChip(stage: ClaimStage) = when (stage) {
    ClaimStage.OUTSIDE_LIABILITY -> "Outside the 5-year window" to Verdict.Neutral
    ClaimStage.AWAITING_REPAIR -> "Builder still has time" to Verdict.Warn
    ClaimStage.RESCAN_DUE -> "Re-scan due" to Verdict.Warn
    ClaimStage.FIXED -> "Repair verified" to Verdict.Good
    ClaimStage.ESCALATE -> "Escalate to K-RERA" to Verdict.Bad
}

@Composable
fun ReraScreen(onBack: () -> Unit) {
    val vm: ReraViewModel = viewModel(factory = ReraViewModel.factory(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.serveNotice() }

    ScreenFrame("RERA clock", onBack) {
        MutedText("Section 14(3): defects reported within five years of possession must be fixed by the builder free of charge within 30 days.")

        SectionCard {
            Text("Your flat", style = MaterialTheme.typography.titleMedium)
            val d = state.details
            OutlinedTextField(d.ownerName, { vm.editDetails(d.copy(ownerName = it)) }, label = { Text("Your name") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(d.flat, { vm.editDetails(d.copy(flat = it)) }, label = { Text("Flat number") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(d.project, { vm.editDetails(d.copy(project = it)) }, label = { Text("Project") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(d.reraRegistration, { vm.editDetails(d.copy(reraRegistration = it)) }, label = { Text("RERA registration") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(d.builder, { vm.editDetails(d.copy(builder = it)) }, label = { Text("Builder") }, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = vm::saveDetails) { Text("Save details") }
        }

        SectionCard {
            Text("Serve the notice", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(state.possessionInput, vm::editPossession, label = { Text("Possession date (yyyy-mm-dd)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(state.servedInput, vm::editServed, label = { Text("Notice date (yyyy-mm-dd)") }, modifier = Modifier.fillMaxWidth())
            state.error?.let { Text(it, color = Verdict.Bad) }
            Button(onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.serveNotice()
            }) { Text("Start the 30-day clock") }
        }

        val claim = state.claim
        val stage = state.stage
        if (claim != null && stage != null) {
            SectionCard {
                val days = state.daysLeft ?: 0
                Text(
                    if (days >= 0) "$days days left for the builder" else "${-days} days past the deadline",
                    style = MaterialTheme.typography.headlineSmall,
                )
                MutedText("Repair due ${claim.claim.repairDueOn}")
                val (label, colour) = stageChip(stage)
                if (colour == Verdict.Bad || colour == Verdict.Neutral) {
                    VerdictChip(label, colour, onColor = Brand.Ink)
                } else {
                    VerdictChip(label, colour)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.rescan(fixed = true) }) { Text("Re-scan: fixed") }
                    OutlinedButton(onClick = { vm.rescan(fixed = false) }) { Text("Re-scan: still there") }
                }
            }
            SectionCard {
                Text(state.letterTitle, style = MaterialTheme.typography.titleMedium)
                if (state.canChooseLanguage) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((lang, label) in listOf(LetterLanguage.ENGLISH to "English", LetterLanguage.KANNADA to "ಕನ್ನಡ")) {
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
                    context.startActivity(Intent.createChooser(send, state.letterTitle))
                }) { Text("Share") }
            }
        }
    }
}
