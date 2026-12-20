package com.srijamalhar.thattu.platform.device

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import android.os.Vibrator
import android.os.VibratorManager
import com.srijamalhar.thattu.core.device.CameraFact
import com.srijamalhar.thattu.core.device.DeviceFacts
import com.srijamalhar.thattu.core.device.Facing
import com.srijamalhar.thattu.core.device.SensorFact
import com.srijamalhar.thattu.core.device.SensorKind
import kotlinx.coroutines.delay

/** Reads the facts DeviceReadiness needs straight off the hardware. No permissions, nothing leaves the phone. */
object DeviceProbe {

    fun read(context: Context): DeviceFacts {
        val pm = context.packageManager
        val am = context.getSystemService(ActivityManager::class.java)
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val audio = context.getSystemService(AudioManager::class.java)
        val vibrator = vibrator(context)
        return DeviceFacts(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            socManufacturer = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MANUFACTURER else null,
            socModel = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else Build.HARDWARE,
            sdkInt = Build.VERSION.SDK_INT,
            ramMb = mem.totalMem / (1024 * 1024),
            sensors = sensors(context),
            cameras = runCatching { cameras(context) }.getOrDefault(emptyList()),
            unprocessedMic = audio.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true",
            hasVibrator = vibrator?.hasVibrator() == true,
            amplitudeHaptics = vibrator?.hasAmplitudeControl() == true,
            strongBox = pm.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE),
            gnss = pm.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS),
            aiCoreInstalled = installed(pm, AICORE_PACKAGE),
        )
    }

    /** Thermal headroom right now, 0 (none) to 6 (shutdown), or null on phones that do not say. */
    fun thermalStatus(context: Context): Int? =
        if (Build.VERSION.SDK_INT >= 29) context.getSystemService(PowerManager::class.java)?.currentThermalStatus else null

    /**
     * How fast the accelerometer really delivers, not what it promises: listen at the fastest rate for
     * [windowMs] and count. A slope reading settles faster the more samples it averages.
     */
    suspend fun measureMotionHz(context: Context, windowMs: Long = 1_500): Double? {
        val sm = context.getSystemService(SensorManager::class.java) ?: return null
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return null
        var first = 0L
        var last = 0L
        var count = 0
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (count == 0) first = e.timestamp
                last = e.timestamp
                count++
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_FASTEST)
        try {
            delay(windowMs)
        } finally {
            sm.unregisterListener(listener)
        }
        if (count < 2 || last <= first) return null
        return (count - 1) * 1e9 / (last - first)
    }

    private fun sensors(context: Context): List<SensorFact> {
        val sm = context.getSystemService(SensorManager::class.java) ?: return emptyList()
        return sm.getSensorList(Sensor.TYPE_ALL).map { s ->
            SensorFact(
                kind = when (s.type) {
                    Sensor.TYPE_ACCELEROMETER -> SensorKind.ACCELEROMETER
                    Sensor.TYPE_GRAVITY -> SensorKind.GRAVITY
                    Sensor.TYPE_GYROSCOPE -> SensorKind.GYROSCOPE
                    Sensor.TYPE_MAGNETIC_FIELD -> SensorKind.MAGNETOMETER
                    Sensor.TYPE_PRESSURE -> SensorKind.BAROMETER
                    Sensor.TYPE_LIGHT -> SensorKind.LIGHT
                    Sensor.TYPE_PROXIMITY -> SensorKind.PROXIMITY
                    else -> SensorKind.OTHER
                },
                name = s.name,
                vendor = s.vendor,
                maxRateHz = if (s.minDelay > 0) 1e6 / s.minDelay else 0.0,
            )
        }
    }

    private fun cameras(context: Context): List<CameraFact> {
        val cm = context.getSystemService(CameraManager::class.java) ?: return emptyList()
        return cm.cameraIdList.map { id ->
            val c = cm.getCameraCharacteristics(id)
            val pixels = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            val caps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toSet() ?: emptySet()
            val ois = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
            CameraFact(
                id = id,
                facing = when (c.get(CameraCharacteristics.LENS_FACING)) {
                    CameraCharacteristics.LENS_FACING_BACK -> Facing.BACK
                    CameraCharacteristics.LENS_FACING_FRONT -> Facing.FRONT
                    else -> Facing.EXTERNAL
                },
                megapixels = if (pixels == null) 0.0 else pixels.width.toDouble() * pixels.height / 1e6,
                focalMm = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.minOrNull()?.toDouble(),
                ois = ois?.any { it == CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON } == true,
                manualSensor = CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR in caps,
                raw = CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW in caps,
            )
        }
    }

    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)

    private fun installed(pm: PackageManager, pkg: String): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0)) else @Suppress("DEPRECATION") pm.getPackageInfo(pkg, 0)
        true
    }.getOrDefault(false)

    /** Google's on-device AI system service; Gemini Nano runs inside it. */
    const val AICORE_PACKAGE = "com.google.android.aicore"
}
