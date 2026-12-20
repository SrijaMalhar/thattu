package com.srijamalhar.thattu.core.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceReadinessTest {

    /** A Snapdragon 8-series flagship shaped like the iQOO 16: 50 MP main, ultra-wide, 3x periscope. */
    private val flagship = DeviceFacts(
        manufacturer = "vivo", model = "flagship", socManufacturer = "QTI", socModel = "SM8850",
        sdkInt = 36, ramMb = 12_000,
        sensors = listOf(
            SensorFact(SensorKind.ACCELEROMETER, "accel", "x", 500.0),
            SensorFact(SensorKind.GRAVITY, "gravity", "x", 200.0),
            SensorFact(SensorKind.GYROSCOPE, "gyro", "x", 500.0),
        ),
        cameras = listOf(
            CameraFact("0", Facing.BACK, 50.0, 6.9, ois = true, manualSensor = true, raw = true),
            CameraFact("2", Facing.BACK, 50.0, 2.2, ois = false, manualSensor = true, raw = true),
            CameraFact("3", Facing.BACK, 50.0, 20.7, ois = true, manualSensor = true, raw = false),
            CameraFact("1", Facing.FRONT, 32.0, 3.5, ois = false, manualSensor = false, raw = false),
        ),
        unprocessedMic = true, hasVibrator = true, amplitudeHaptics = true, strongBox = true, gnss = true,
        aiCoreInstalled = false,
    )

    private val budget = DeviceFacts(
        manufacturer = "acme", model = "budget", socManufacturer = "Mediatek", socModel = "MT6769",
        sdkInt = 30, ramMb = 4_000,
        sensors = listOf(SensorFact(SensorKind.ACCELEROMETER, "accel", "y", 50.0)),
        cameras = listOf(CameraFact("0", Facing.BACK, 8.0, 3.9, ois = false, manualSensor = false, raw = false)),
        unprocessedMic = false, hasVibrator = true, amplitudeHaptics = false, strongBox = false, gnss = false,
        aiCoreInstalled = false,
    )

    @Test
    fun aSnapdragonFlagshipIsReadyForEveryTest() {
        val r = DeviceReadiness.assess(flagship)
        assertEquals(AiPath.NPU, r.aiPath)
        assertTrue(r.checks.all { it.readiness == Readiness.READY })
        assertEquals(100, r.score)
        assertEquals("Snapdragon 8-series (SM8850)", r.chip)
    }

    @Test
    fun thePeriscopeIsFoundFromFocalLengthsAndUsedForCracks() {
        val r = DeviceReadiness.assess(flagship)
        assertEquals(3.0, r.telephotoZoom!!, 0.01)
        val crack = r.checks.first { it.feature == Feature.CRACK }
        assertEquals(Reason.CRACK_TELE, crack.reason)
        assertEquals("3.0", crack.detail)
    }

    @Test
    fun anUltraWideIsNotMistakenForATelephoto() {
        val noTele = flagship.cameras.filterNot { it.id == "3" }
        assertNull(DeviceReadiness.telephotoZoom(noTele.filter { it.facing == Facing.BACK }))
    }

    @Test
    fun aBudgetPhoneStillWorksButSaysWhereItFallsShort() {
        val r = DeviceReadiness.assess(budget)
        assertEquals(AiPath.CPU, r.aiPath)
        val byFeature = r.checks.associateBy { it.feature }
        assertEquals(Reason.MIC_PROCESSED, byFeature[Feature.TAP_TEST]!!.reason)
        assertEquals(Reason.MOTION_SLOW, byFeature[Feature.SLOPE]!!.reason)
        assertEquals("50", byFeature[Feature.SLOPE]!!.detail)
        assertEquals(Reason.CRACK_LOW_RES, byFeature[Feature.CRACK]!!.reason)
        assertEquals(Reason.HAPTIC_ON_OFF, byFeature[Feature.HAMMER]!!.reason)
        assertTrue(r.checks.none { it.readiness == Readiness.MISSING })
        assertEquals(50, r.score)
    }

    @Test
    fun geminiNanoWinsWhenAiCoreIsThere() {
        assertEquals(AiPath.GEMINI_NANO, DeviceReadiness.aiPath(flagship.copy(aiCoreInstalled = true)))
        // AICore on an old Android is not enough.
        assertEquals(AiPath.NPU, DeviceReadiness.aiPath(flagship.copy(aiCoreInstalled = true, sdkInt = 33)))
        assertEquals(AiPath.GPU, DeviceReadiness.aiPath(budget.copy(ramMb = 8_000)))
    }

    @Test
    fun missingHardwareIsReportedAsMissing() {
        val bare = budget.copy(sensors = emptyList(), cameras = emptyList(), hasVibrator = false)
        val byFeature = DeviceReadiness.assess(bare).checks.associateBy { it.feature }
        listOf(Feature.SLOPE, Feature.PONDING, Feature.CRACK, Feature.HAMMER).forEach {
            assertEquals(it.name, Readiness.MISSING, byFeature[it]!!.readiness)
        }
    }

    @Test
    fun theBenchRunsTheRealTapAnalysis() {
        assertTrue(DeviceBench.tapAnalysesPerSecond(budgetMs = 100) > 1.0)
    }
}
