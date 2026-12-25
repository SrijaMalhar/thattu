package com.srijamalhar.thattu.feature.witness

import android.content.Intent
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.evidence.Witness
import com.srijamalhar.thattu.core.vision.GrayImage
import com.srijamalhar.thattu.platform.camera.CameraFrames
import com.srijamalhar.thattu.ui.appContainer
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.components.WithCameraPermission
import com.srijamalhar.thattu.ui.theme.Verdict
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The witness's side of a co-sign (spec A3). Scan the owner's QR, say who you are, and this phone signs
 * the chain head with its own hardware key. The signed file goes back to the owner by any share route.
 * Nothing about the flat is sent to this phone: only a 64-character hash.
 */
@Composable
fun WitnessScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val container = appContainer()
    val scope = rememberCoroutineScope()
    var head by remember { mutableStateOf<String?>(null) }
    var role by remember { mutableStateOf("") }
    var signing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    ScreenFrame(stringResource(R.string.witness_title), onBack) {
        MutedText(stringResource(R.string.witness_be_intro))
        val scanned = head
        if (scanned == null) {
            WithCameraPermission {
                CameraFrames(
                    Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)),
                    maxWidth = 960,
                ) { frame -> if (head == null) decodeRequest(frame)?.let { head = it } }
            }
            MutedText(stringResource(R.string.witness_point_camera))
        } else {
            SectionCard {
                VerdictChip(stringResource(R.string.witness_scanned), Verdict.Good)
                Text(scanned.take(16) + "…", fontFamily = FontFamily.Monospace)
                MutedText(stringResource(R.string.witness_what_you_sign))
                OutlinedTextField(role, { role = it }, label = { Text(stringResource(R.string.witness_role)) }, modifier = Modifier.fillMaxWidth())
                val chooser = stringResource(R.string.witness_send_chooser)
                Button(
                    enabled = role.isNotBlank() && !signing,
                    onClick = {
                        signing = true
                        scope.launch {
                            val file = runCatching {
                                withContext(Dispatchers.Default) {
                                    val signer = container.signer
                                    val statement = Witness.sign(scanned, role, signer, signer.attestationChain)
                                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                    File(dir, "thattu-witness-${scanned.take(8)}.json").apply { writeText(Witness.encode(statement)) }
                                }
                            }.getOrNull()
                            signing = false
                            error = file == null
                            file ?: return@launch
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                            val send = Intent(Intent.ACTION_SEND)
                                .setType("application/json")
                                .putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(send, chooser))
                        }
                    },
                ) { Text(stringResource(R.string.witness_sign)) }
                if (error) Text(stringResource(R.string.witness_sign_failed), color = Verdict.Bad)
            }
        }
    }
}

private val reader = QRCodeReader()
private val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true)

/** The head in a witness request QR, or null when this frame holds none. */
private fun decodeRequest(frame: GrayImage): String? = runCatching {
    val source = PlanarYUVLuminanceSource(frame.pixels, frame.width, frame.height, 0, 0, frame.width, frame.height, false)
    val text = synchronized(reader) { reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text.also { reader.reset() } }
    Witness.parseRequest(text)
}.getOrNull()
