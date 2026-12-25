package com.srijamalhar.thattu.feature.evidencevault

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.evidence.ClockIssueKind
import com.srijamalhar.thattu.core.evidence.VerifiedBoot
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.asString
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.QrCode
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict
import java.io.File
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun EvidenceVaultScreen(onBack: () -> Unit, onBeWitness: () -> Unit = {}) {
    val vm: EvidenceVaultViewModel = viewModel(factory = EvidenceVaultViewModel.factory(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pickWitness = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()?.let(vm::addWitness)
    }

    ScreenFrame(stringResource(R.string.title_vault), onBack) {
        MutedText(stringResource(R.string.vault_intro))

        SectionCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = vm::seal, enabled = state.rows.isNotEmpty()) { Text(stringResource(R.string.vault_seal)) }
                OutlinedButton(onClick = vm::clear) { Text(stringResource(R.string.clear)) }
            }
            if (state.chainIntact) {
                VerdictChip(pluralStringResource(R.plurals.vault_chain_intact, state.rows.size, state.rows.size), Verdict.Good)
            } else {
                VerdictChip(stringResource(R.string.vault_chain_broken), Verdict.Bad, onColor = Brand.OnStrong)
            }
            if (state.clockIssues.isNotEmpty()) {
                VerdictChip(stringResource(R.string.vault_clock_changed), Verdict.Warn)
                for (issue in state.clockIssues) {
                    val hours = issue.by.toHours()
                    val amount = when {
                        hours >= 48 -> stringResource(R.string.duration_days, (hours / 24).toInt())
                        hours >= 1 -> stringResource(R.string.duration_hours, hours.toInt())
                        else -> stringResource(R.string.duration_minutes, issue.by.toMinutes().toInt())
                    }
                    val what = when (issue.kind) {
                        ClockIssueKind.STEPS_BACK -> R.string.vault_steps_back
                        ClockIssueKind.IN_THE_FUTURE -> R.string.vault_in_future
                        ClockIssueKind.WRONG_AT_ANCHOR -> R.string.vault_wrong_at_anchor
                    }
                    MutedText(stringResource(what, issue.index + 1, issue.record.location, amount))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = vm::checkClock) { Text(stringResource(R.string.vault_check_clock)) }
            }
            state.clockOffset?.let { offset ->
                val seconds = offset.toMillis() / 1000.0
                val size = kotlin.math.abs(seconds)
                val text = when {
                    size < 120 -> stringResource(R.string.vault_clock_within, "%.1f".format(Locale.ROOT, size))
                    seconds > 0 -> stringResource(R.string.vault_clock_ahead, "%.0f".format(Locale.ROOT, size))
                    else -> stringResource(R.string.vault_clock_behind, "%.0f".format(Locale.ROOT, size))
                }
                MutedText(text)
            }
            state.clockMessage?.let { MutedText(it.asString()) }
            state.sealError?.let { Text(it.asString(), color = Verdict.Bad) }
            state.sealPayload?.let { payload ->
                QrCode(payload)
                Text(payload, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Brand.Muted)
                when (state.sealValid) {
                    true -> VerdictChip(stringResource(R.string.vault_signature_verified, state.keyLevel.orEmpty()), Verdict.Good)
                    false -> VerdictChip(stringResource(R.string.vault_signature_mismatch), Verdict.Bad, onColor = Brand.OnStrong)
                    null -> Unit
                }
                val shareReport = stringResource(R.string.vault_share_report)
                state.bundle?.let { bundle ->
                    Button(onClick = {
                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                        val file = File(dir, "thattu-report-${LocalDate.now()}.thattu.json").apply { writeText(bundle) }
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("application/json")
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(Intent.createChooser(send, shareReport))
                    }) { Text(stringResource(R.string.vault_share_report_file)) }
                    val sharePdf = stringResource(R.string.vault_share_pdf_chooser)
                    OutlinedButton(onClick = {
                        scope.launch {
                            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                            val pdf = vm.exportPdf(dir) ?: return@launch
                            val json = File(dir, "thattu-report-${LocalDate.now()}.thattu.json").apply { writeText(bundle) }
                            val uris = arrayListOf(pdf, json).map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) }
                            val send = Intent(Intent.ACTION_SEND_MULTIPLE)
                                .setType("*/*")
                                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(send, sharePdf))
                        }
                    }) { Text(stringResource(R.string.vault_share_pdf)) }
                    MutedText(stringResource(R.string.vault_verify_hint))
                }
            }
        }

        SectionCard {
            Text(stringResource(R.string.witness_heading), style = MaterialTheme.typography.titleMedium)
            MutedText(stringResource(R.string.witness_intro))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = vm::askWitness, enabled = state.rows.isNotEmpty()) { Text(stringResource(R.string.witness_ask)) }
                OutlinedButton(onClick = { pickWitness.launch(arrayOf("application/json", "*/*")) }) { Text(stringResource(R.string.witness_add_file)) }
            }
            state.witnessRequest?.let { request ->
                QrCode(request)
                MutedText(stringResource(R.string.witness_scan_hint))
            }
            state.witnessMessage?.let { MutedText(it.asString()) }
            OutlinedButton(onClick = onBeWitness) { Text(stringResource(R.string.witness_be)) }
        }

        state.attestation?.let { a ->
            SectionCard {
                Text(stringResource(R.string.vault_attestation_heading), style = MaterialTheme.typography.titleMedium)
                if (a.trustworthy) {
                    VerdictChip(stringResource(R.string.vault_attested, a.keyLevel.name), Verdict.Good)
                } else {
                    VerdictChip(stringResource(R.string.vault_not_attested), Verdict.Warn)
                }
                MutedText(
                    stringResource(
                        when (a.verifiedBoot) {
                            VerifiedBoot.VERIFIED -> if (a.bootloaderLocked == true) R.string.boot_verified_locked else R.string.boot_verified
                            VerifiedBoot.SELF_SIGNED, VerifiedBoot.UNVERIFIED -> R.string.boot_modified
                            VerifiedBoot.FAILED -> R.string.boot_failed
                            VerifiedBoot.UNKNOWN -> R.string.boot_unknown
                        },
                    ),
                )
                for (p in a.problems) MutedText("• $p")
                if (state.attestationPem.isNotEmpty()) {
                    val shareCerts = stringResource(R.string.vault_share_attestation)
                    OutlinedButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, state.attestationPem)
                        context.startActivity(Intent.createChooser(send, shareCerts))
                    }) { Text(stringResource(R.string.vault_share_certificates)) }
                }
            }
        }

        if (state.rows.isEmpty()) MutedText(stringResource(R.string.vault_empty))
        for (row in state.rows) {
            val r = row.record
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (row.linkHolds) Brand.SurfaceHigh else Verdict.Bad.copy(alpha = 0.25f))
                    .padding(12.dp),
            ) {
                val value = r.measurement?.let { "%.2f %s".format(Locale.ROOT, it.value, it.unit) } ?: ""
                Text("${r.kind.name} · ${r.room} · ${r.location} · $value", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "prev ${r.previousHash.take(12)}… → ${row.hash.take(12)}…",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = Brand.Muted,
                )
            }
        }
    }
}
