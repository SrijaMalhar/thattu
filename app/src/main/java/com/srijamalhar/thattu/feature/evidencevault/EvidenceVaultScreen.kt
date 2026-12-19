package com.srijamalhar.thattu.feature.evidencevault

import android.content.Intent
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.srijamalhar.thattu.core.evidence.ClockIssueKind
import com.srijamalhar.thattu.core.evidence.VerifiedBoot
import com.srijamalhar.thattu.ui.appContainer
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

@Composable
fun EvidenceVaultScreen(onBack: () -> Unit) {
    val vm: EvidenceVaultViewModel = viewModel(factory = EvidenceVaultViewModel.factory(appContainer()))
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    ScreenFrame("Evidence vault", onBack) {
        MutedText("Each finding carries the SHA-256 hash of the one before it. Sealing signs the last hash with a key locked in this phone's secure hardware.")

        SectionCard {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = vm::seal, enabled = state.rows.isNotEmpty()) { Text("Seal report") }
                OutlinedButton(onClick = vm::clear) { Text("Clear") }
            }
            if (state.chainIntact) {
                VerdictChip("Chain intact · ${state.rows.size} records", Verdict.Good)
            } else {
                VerdictChip("Chain broken", Verdict.Bad, onColor = Brand.Ink)
            }
            if (state.clockIssues.isNotEmpty()) {
                VerdictChip("Clock changed during inspection", Verdict.Warn)
                for (issue in state.clockIssues) {
                    val hours = issue.by.toHours()
                    val amount = if (hours >= 48) "${hours / 24} days" else if (hours >= 1) "$hours h" else "${issue.by.toMinutes()} min"
                    val what = when (issue.kind) {
                        ClockIssueKind.STEPS_BACK -> "is $amount earlier than a record before it"
                        ClockIssueKind.IN_THE_FUTURE -> "is $amount in the future"
                        ClockIssueKind.WRONG_AT_ANCHOR -> "shows the phone's clock was $amount off trusted time"
                    }
                    MutedText("Record ${issue.index + 1} (${issue.record.location}) $what.")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = vm::checkClock) { Text("Check the clock") }
            }
            state.clockOffset?.let { offset ->
                val seconds = offset.toMillis() / 1000.0
                val text = if (kotlin.math.abs(seconds) < 120) {
                    "Phone clock within ${"%.1f".format(Locale.ROOT, kotlin.math.abs(seconds))} s of trusted time at the last check."
                } else {
                    "Phone clock was ${"%.0f".format(Locale.ROOT, kotlin.math.abs(seconds))} s ${if (seconds > 0) "ahead of" else "behind"} trusted time at the last check."
                }
                MutedText(text)
            }
            state.clockMessage?.let { MutedText(it) }
            state.sealError?.let { Text(it, color = Verdict.Bad) }
            state.sealPayload?.let { payload ->
                QrCode(payload)
                Text(payload, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = Brand.Muted)
                when (state.sealValid) {
                    true -> VerdictChip("Signature verified · key in ${state.keyLevel}", Verdict.Good)
                    false -> VerdictChip("Signature does not match", Verdict.Bad, onColor = Brand.Ink)
                    null -> Unit
                }
                state.bundle?.let { bundle ->
                    Button(onClick = {
                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                        val file = File(dir, "thattu-report-${LocalDate.now()}.thattu.json").apply { writeText(bundle) }
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("application/json")
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(Intent.createChooser(send, "Share report"))
                    }) { Text("Share report file") }
                    MutedText("Anyone can check it at srijamalhar.github.io/thattu/verify.html, in their browser.")
                }
            }
        }

        state.attestation?.let { a ->
            SectionCard {
                Text("Key attestation", style = MaterialTheme.typography.titleMedium)
                if (a.trustworthy) {
                    VerdictChip("Seal key attested by Google · ${a.keyLevel.name}", Verdict.Good)
                } else {
                    VerdictChip("Seal key not attested", Verdict.Warn)
                }
                MutedText(
                    when (a.verifiedBoot) {
                        VerifiedBoot.VERIFIED -> "The phone booted its maker's signed software" + if (a.bootloaderLocked == true) " with a locked bootloader." else "."
                        VerifiedBoot.SELF_SIGNED, VerifiedBoot.UNVERIFIED -> "The phone runs modified system software, so a reviewer may trust its readings less."
                        VerifiedBoot.FAILED -> "The phone's boot check failed."
                        VerifiedBoot.UNKNOWN -> "The phone did not report how it booted."
                    },
                )
                for (p in a.problems) MutedText("• $p")
                if (state.attestationPem.isNotEmpty()) {
                    OutlinedButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, state.attestationPem)
                        context.startActivity(Intent.createChooser(send, "Share attestation certificates"))
                    }) { Text("Share certificates") }
                }
            }
        }

        if (state.rows.isEmpty()) MutedText("No findings yet. Run a tap test or a slope check.")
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
