package com.srijamalhar.thattu.core.device

import com.srijamalhar.thattu.core.acoustic.TapFeatureExtractor
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * "Built for the iQOO 16": what this phone brings to each Thattu test, decided from facts the app reads
 * off the hardware (chip, sensors and their top rates, cameras, microphone path, key store, haptics).
 * Pure Kotlin so every rule is unit-tested; the app's DeviceProbe only gathers the facts.
 */

enum class SensorKind { ACCELEROMETER, GRAVITY, GYROSCOPE, MAGNETOMETER, BAROMETER, LIGHT, PROXIMITY, OTHER }

data class SensorFact(val kind: SensorKind, val name: String, val vendor: String, val maxRateHz: Double)

enum class Facing { BACK, FRONT, EXTERNAL }

data class CameraFact(
    val id: String,
    val facing: Facing,
    val megapixels: Double,
    /** Shortest focal length the lens reports, in mm. Ratios between back lenses reveal a telephoto. */
    val focalMm: Double?,
    val ois: Boolean,
    /** Camera2 MANUAL_SENSOR: exposure and focus can be locked, so two frames are comparable. */
    val manualSensor: Boolean,
    val raw: Boolean,
)

data class DeviceFacts(
    val manufacturer: String,
    val model: String,
    val socManufacturer: String?,
    val socModel: String?,
    val sdkInt: Int,
    val ramMb: Long,
    val sensors: List<SensorFact>,
    val cameras: List<CameraFact>,
    /** AudioManager reports an UNPROCESSED mic source: no noise suppression flattening the tap. */
    val unprocessedMic: Boolean,
    val hasVibrator: Boolean,
    val amplitudeHaptics: Boolean,
    val strongBox: Boolean,
    val gnss: Boolean,
    /** Google's AICore system service is installed, the runtime behind Gemini Nano. */
    val aiCoreInstalled: Boolean,
)

/** Where Thattu's on-device model runs on this phone, best first. */
enum class AiPath { GEMINI_NANO, NPU, GPU, CPU }

enum class Readiness { READY, DEGRADED, MISSING }

enum class Feature { TAP_TEST, SLOPE, PONDING, CRACK, SEAL, TRUSTED_TIME, HAMMER, ON_DEVICE_AI }

/** Why a feature got its rating. The app turns each into a sentence in the user's language. */
enum class Reason {
    MIC_RAW, MIC_PROCESSED,
    MOTION_FAST, MOTION_SLOW, MOTION_NONE,
    CAMERA_LOCKED, CAMERA_AUTO, CAMERA_NONE,
    CRACK_TELE, CRACK_MAIN, CRACK_LOW_RES,
    KEY_STRONGBOX, KEY_TEE,
    TIME_GNSS, TIME_NETWORK,
    HAPTIC_AMPLITUDE, HAPTIC_ON_OFF, HAPTIC_NONE,
    AI_NANO, AI_NPU, AI_GPU, AI_CPU,
}

data class FeatureCheck(val feature: Feature, val readiness: Readiness, val reason: Reason, val detail: String? = null)

data class ReadinessReport(
    val chip: String,
    val aiPath: AiPath,
    val checks: List<FeatureCheck>,
    val telephotoZoom: Double?,
) {
    /** Ready counts fully, degraded counts half. */
    val score: Int get() = if (checks.isEmpty()) 0 else
        (checks.sumOf { r -> when (r.readiness) { Readiness.READY -> 2.0; Readiness.DEGRADED -> 1.0; Readiness.MISSING -> 0.0 } } * 50.0 / checks.size).roundToInt()
}

object DeviceReadiness {

    /** Motion sensors need this rate for the slope reading to settle inside a second. */
    const val FAST_MOTION_HZ = 100.0

    /** Below this the crack meter cannot resolve a 0.2 mm hairline at arm's length. */
    const val CRACK_MIN_MP = 12.0

    fun assess(f: DeviceFacts): ReadinessReport {
        val back = f.cameras.filter { it.facing == Facing.BACK }
        val zoom = telephotoZoom(back)
        val ai = aiPath(f)
        val checks = listOf(
            tap(f), slope(f), ponding(back), crack(back, zoom), seal(f), time(f), hammer(f),
            FeatureCheck(Feature.ON_DEVICE_AI, if (ai == AiPath.CPU) Readiness.DEGRADED else Readiness.READY, aiReason(ai)),
        )
        return ReadinessReport(chipName(f), ai, checks, zoom)
    }

    fun aiPath(f: DeviceFacts): AiPath = when {
        f.aiCoreInstalled && f.sdkInt >= 34 -> AiPath.GEMINI_NANO
        isSnapdragonFlagship(f) -> AiPath.NPU
        f.ramMb >= 8_000 -> AiPath.GPU
        else -> AiPath.CPU
    }

    /** Qualcomm 8-series parts (SM8xxx) carry the Hexagon NPU that LiteRT's Qualcomm delegate targets. */
    fun isSnapdragonFlagship(f: DeviceFacts): Boolean {
        val maker = f.socManufacturer?.uppercase() ?: return false
        return (maker == "QTI" || maker.contains("QUALCOMM")) && f.socModel?.uppercase()?.startsWith("SM8") == true
    }

    fun chipName(f: DeviceFacts): String {
        val model = f.socModel?.takeIf { it.isNotBlank() } ?: return f.manufacturer + " " + f.model
        return if (isSnapdragonFlagship(f)) "Snapdragon 8-series ($model)" else listOfNotNull(f.socManufacturer, model).joinToString(" ")
    }

    /** Longest back focal length over the shortest non-ultra-wide one: about 3.0 on a 3x periscope phone. */
    fun telephotoZoom(back: List<CameraFact>): Double? {
        val focals = back.mapNotNull { it.focalMm }.sorted()
        if (focals.size < 2) return null
        // The main lens is the one with most pixels; zoom is measured against it, not the ultra-wide.
        val main = back.filter { it.focalMm != null }.maxByOrNull { it.megapixels }?.focalMm ?: return null
        val ratio = focals.last() / main
        return if (ratio >= 1.8) (ratio * 10).roundToInt() / 10.0 else null
    }

    private fun tap(f: DeviceFacts) =
        if (f.unprocessedMic) FeatureCheck(Feature.TAP_TEST, Readiness.READY, Reason.MIC_RAW)
        else FeatureCheck(Feature.TAP_TEST, Readiness.DEGRADED, Reason.MIC_PROCESSED)

    private fun slope(f: DeviceFacts): FeatureCheck {
        val motion = f.sensors.filter { it.kind == SensorKind.GRAVITY || it.kind == SensorKind.ACCELEROMETER }
        val best = motion.maxOfOrNull { it.maxRateHz } ?: return FeatureCheck(Feature.SLOPE, Readiness.MISSING, Reason.MOTION_NONE)
        val hz = best.roundToInt().toString()
        return if (best >= FAST_MOTION_HZ) FeatureCheck(Feature.SLOPE, Readiness.READY, Reason.MOTION_FAST, hz)
        else FeatureCheck(Feature.SLOPE, Readiness.DEGRADED, Reason.MOTION_SLOW, hz)
    }

    private fun ponding(back: List<CameraFact>) = when {
        back.isEmpty() -> FeatureCheck(Feature.PONDING, Readiness.MISSING, Reason.CAMERA_NONE)
        back.any { it.manualSensor } -> FeatureCheck(Feature.PONDING, Readiness.READY, Reason.CAMERA_LOCKED)
        else -> FeatureCheck(Feature.PONDING, Readiness.DEGRADED, Reason.CAMERA_AUTO)
    }

    private fun crack(back: List<CameraFact>, zoom: Double?): FeatureCheck {
        val best = back.maxOfOrNull { it.megapixels } ?: return FeatureCheck(Feature.CRACK, Readiness.MISSING, Reason.CAMERA_NONE)
        val mp = best.roundToInt().toString()
        return when {
            best < CRACK_MIN_MP -> FeatureCheck(Feature.CRACK, Readiness.DEGRADED, Reason.CRACK_LOW_RES, mp)
            zoom != null -> FeatureCheck(Feature.CRACK, Readiness.READY, Reason.CRACK_TELE, zoom.toString())
            else -> FeatureCheck(Feature.CRACK, Readiness.READY, Reason.CRACK_MAIN, mp)
        }
    }

    private fun seal(f: DeviceFacts) =
        if (f.strongBox) FeatureCheck(Feature.SEAL, Readiness.READY, Reason.KEY_STRONGBOX)
        else FeatureCheck(Feature.SEAL, Readiness.DEGRADED, Reason.KEY_TEE)

    private fun time(f: DeviceFacts) =
        if (f.gnss) FeatureCheck(Feature.TRUSTED_TIME, Readiness.READY, Reason.TIME_GNSS)
        else FeatureCheck(Feature.TRUSTED_TIME, Readiness.DEGRADED, Reason.TIME_NETWORK)

    private fun hammer(f: DeviceFacts) = when {
        !f.hasVibrator -> FeatureCheck(Feature.HAMMER, Readiness.MISSING, Reason.HAPTIC_NONE)
        f.amplitudeHaptics -> FeatureCheck(Feature.HAMMER, Readiness.READY, Reason.HAPTIC_AMPLITUDE)
        else -> FeatureCheck(Feature.HAMMER, Readiness.DEGRADED, Reason.HAPTIC_ON_OFF)
    }

    private fun aiReason(p: AiPath) = when (p) {
        AiPath.GEMINI_NANO -> Reason.AI_NANO
        AiPath.NPU -> Reason.AI_NPU
        AiPath.GPU -> Reason.AI_GPU
        AiPath.CPU -> Reason.AI_CPU
    }
}

/** A quick, honest speed test of the phone's own number crunching, using Thattu's real tap analysis. */
object DeviceBench {

    private const val RATE = 48_000

    /** A synthetic tile knock: a 1.8 kHz ring decaying over about 20 ms, with a sharp onset. */
    fun syntheticTap(): FloatArray = FloatArray(RATE / 10) { i ->
        val t = i.toDouble() / RATE
        (0.8 * exp(-t / 0.02) * sin(2 * PI * 1_800 * t) + 0.2 * exp(-t / 0.006) * sin(2 * PI * 5_200 * t)).toFloat()
    }

    /** Full tap analyses (onset to features) per second, measured for about [budgetMs]. */
    fun tapAnalysesPerSecond(budgetMs: Long = 300, clock: () -> Long = System::nanoTime): Double {
        val tap = syntheticTap()
        repeat(5) { TapFeatureExtractor.extract(tap, RATE) } // let the JIT settle
        val start = clock()
        val budgetNs = budgetMs * 1_000_000
        var n = 0
        while (clock() - start < budgetNs) {
            TapFeatureExtractor.extract(tap, RATE)
            n++
        }
        val elapsed = (clock() - start).coerceAtLeast(1)
        return n * 1e9 / elapsed
    }
}

/**
 * What the iQOO 16 brings, from its launch specifications (China launch, 2026): used on the readiness
 * screen to show which Thattu test each part of the phone powers.
 */
object Iqoo16 {
    const val CHIP = "Snapdragon 8 Elite Extreme Gen 6"
    const val MAIN_CAMERA_MP = 50
    const val TELE_ZOOM = 3.0
    const val BATTERY_MAH = 8_400
    const val DISPLAY_HZ = 165
}
