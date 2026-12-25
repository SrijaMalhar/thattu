package com.srijamalhar.thattu.feature.device

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.device.AiPath
import com.srijamalhar.thattu.core.device.DeviceBench
import com.srijamalhar.thattu.core.device.DeviceReadiness
import com.srijamalhar.thattu.core.device.Feature
import com.srijamalhar.thattu.core.device.Iqoo16
import com.srijamalhar.thattu.core.device.Readiness
import com.srijamalhar.thattu.core.device.Reason
import com.srijamalhar.thattu.core.device.SensorKind
import com.srijamalhar.thattu.platform.device.DeviceProbe
import com.srijamalhar.thattu.ui.components.MutedText
import com.srijamalhar.thattu.ui.components.ScreenFrame
import com.srijamalhar.thattu.ui.components.SectionCard
import com.srijamalhar.thattu.ui.components.StatTile
import com.srijamalhar.thattu.ui.components.VerdictChip
import com.srijamalhar.thattu.ui.theme.Brand
import com.srijamalhar.thattu.ui.theme.Verdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private class LiveResult(val motionHz: Int?, val tapsPerSecond: Int, val thermal: Int?)

/**
 * "Built for the iQOO 16": what this phone's chip, sensors, cameras, microphone, key store and haptics
 * bring to each Thattu test, plus live tests that measure the phone instead of trusting its spec sheet.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceReadinessScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val facts = remember { DeviceProbe.read(context) }
    val report = remember(facts) { DeviceReadiness.assess(facts) }
    val scope = rememberCoroutineScope()
    var live by remember { mutableStateOf<LiveResult?>(null) }
    var running by remember { mutableStateOf(false) }

    ScreenFrame(stringResource(R.string.title_device), onBack) {
        MutedText(stringResource(R.string.line_device))
        SectionCard {
            Text(stringResource(R.string.device_this_phone, facts.manufacturer, facts.model), style = MaterialTheme.typography.titleMedium)
            Text(report.chip)
            Text(
                stringResource(R.string.device_score, report.score),
                style = MaterialTheme.typography.headlineSmall,
                color = Brand.Heading,
                fontWeight = FontWeight.Bold,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile(stringResource(R.string.device_ram), stringResource(R.string.device_gb, (facts.ramMb / 1024.0 * 10).roundToInt() / 10.0))
                StatTile(stringResource(R.string.device_android), Build.VERSION.RELEASE ?: facts.sdkInt.toString())
                StatTile(stringResource(R.string.device_sensors), facts.sensors.size.toString())
                StatTile(stringResource(R.string.device_cameras), facts.cameras.size.toString())
            }
        }

        SectionCard {
            Text(stringResource(R.string.device_ai_heading), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(aiName(report.aiPath)), color = Brand.Teal, fontWeight = FontWeight.Bold)
            MutedText(stringResource(R.string.device_ai_note))
        }

        Text(stringResource(R.string.device_features_heading), style = MaterialTheme.typography.titleMedium)
        for (check in report.checks) {
            SectionCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(featureName(check.feature)), fontWeight = FontWeight.Bold)
                    when (check.readiness) {
                        Readiness.READY -> VerdictChip(stringResource(R.string.device_ready), Verdict.Good)
                        Readiness.DEGRADED -> VerdictChip(stringResource(R.string.device_degraded), Verdict.Warn)
                        Readiness.MISSING -> VerdictChip(stringResource(R.string.device_missing), Verdict.Bad, onColor = Brand.OnStrong)
                    }
                }
                MutedText(reasonText(check.reason, check.detail))
            }
        }

        SectionCard {
            Text(stringResource(R.string.device_live_heading), style = MaterialTheme.typography.titleMedium)
            MutedText(stringResource(R.string.device_live_note))
            Button(
                enabled = !running,
                onClick = {
                    running = true
                    scope.launch {
                        val hz = DeviceProbe.measureMotionHz(context)
                        val taps = withContext(Dispatchers.Default) { DeviceBench.tapAnalysesPerSecond(budgetMs = 600) }
                        live = LiveResult(hz?.roundToInt(), taps.roundToInt(), DeviceProbe.thermalStatus(context))
                        running = false
                    }
                },
            ) { Text(stringResource(if (running) R.string.device_live_running else R.string.device_live_run)) }
            live?.let { r ->
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(stringResource(R.string.device_live_motion), r.motionHz?.let { stringResource(R.string.device_hz, it) } ?: "-")
                    StatTile(stringResource(R.string.device_live_taps), r.tapsPerSecond.toString())
                    StatTile(stringResource(R.string.device_live_thermal), r.thermal?.toString() ?: "-")
                }
            }
        }

        SectionCard {
            Text(stringResource(R.string.device_iqoo_heading), style = MaterialTheme.typography.titleMedium)
            MutedText(stringResource(R.string.device_iqoo_body, Iqoo16.CHIP, Iqoo16.MAIN_CAMERA_MP, Iqoo16.TELE_ZOOM.roundToInt(), Iqoo16.BATTERY_MAH))
        }

        val motion = facts.sensors.filter { it.kind != SensorKind.OTHER }.sortedByDescending { it.maxRateHz }
        if (motion.isNotEmpty()) {
            Text(stringResource(R.string.device_sensor_list), style = MaterialTheme.typography.titleMedium)
            for (s in motion) MutedText(stringResource(R.string.device_sensor_line, s.name, s.maxRateHz.roundToInt()))
        }
    }
}

@StringRes
private fun aiName(p: AiPath) = when (p) {
    AiPath.GEMINI_NANO -> R.string.device_ai_nano
    AiPath.NPU -> R.string.device_ai_npu
    AiPath.GPU -> R.string.device_ai_gpu
    AiPath.CPU -> R.string.device_ai_cpu
}

@StringRes
private fun featureName(f: Feature) = when (f) {
    Feature.TAP_TEST -> R.string.title_tile
    Feature.SLOPE -> R.string.title_slope
    Feature.PONDING -> R.string.title_ponding
    Feature.CRACK -> R.string.title_crack
    Feature.SEAL -> R.string.device_feature_seal
    Feature.TRUSTED_TIME -> R.string.device_feature_time
    Feature.HAMMER -> R.string.device_feature_hammer
    Feature.ON_DEVICE_AI -> R.string.device_feature_ai
}

@Composable
private fun reasonText(r: Reason, detail: String?): String = when (r) {
    Reason.MIC_RAW -> stringResource(R.string.reason_mic_raw)
    Reason.MIC_PROCESSED -> stringResource(R.string.reason_mic_processed)
    Reason.MOTION_FAST -> stringResource(R.string.reason_motion_fast, detail.orEmpty())
    Reason.MOTION_SLOW -> stringResource(R.string.reason_motion_slow, detail.orEmpty())
    Reason.MOTION_NONE -> stringResource(R.string.reason_motion_none)
    Reason.CAMERA_LOCKED -> stringResource(R.string.reason_camera_locked)
    Reason.CAMERA_AUTO -> stringResource(R.string.reason_camera_auto)
    Reason.CAMERA_NONE -> stringResource(R.string.reason_camera_none)
    Reason.CRACK_TELE -> stringResource(R.string.reason_crack_tele, detail.orEmpty())
    Reason.CRACK_MAIN -> stringResource(R.string.reason_crack_main, detail.orEmpty())
    Reason.CRACK_LOW_RES -> stringResource(R.string.reason_crack_low_res, detail.orEmpty())
    Reason.KEY_STRONGBOX -> stringResource(R.string.reason_key_strongbox)
    Reason.KEY_TEE -> stringResource(R.string.reason_key_tee)
    Reason.TIME_GNSS -> stringResource(R.string.reason_time_gnss)
    Reason.TIME_NETWORK -> stringResource(R.string.reason_time_network)
    Reason.HAPTIC_AMPLITUDE -> stringResource(R.string.reason_haptic_amplitude)
    Reason.HAPTIC_ON_OFF -> stringResource(R.string.reason_haptic_on_off)
    Reason.HAPTIC_NONE -> stringResource(R.string.reason_haptic_none)
    Reason.AI_NANO -> stringResource(R.string.reason_ai_nano)
    Reason.AI_NPU -> stringResource(R.string.reason_ai_npu)
    Reason.AI_GPU -> stringResource(R.string.reason_ai_gpu)
    Reason.AI_CPU -> stringResource(R.string.reason_ai_cpu)
}
