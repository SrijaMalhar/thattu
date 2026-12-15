package com.srijamalhar.thattu.core.slope

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.tan

class DrainCheckTest {

    private fun reading(fallDeg: Double, downhillDeg: Double) =
        SlopeReading(fallDeg, tan(Math.toRadians(fallDeg)) * 1000, downhillDeg, stability = 1.0)

    @Test
    fun floorFallingToDrainPasses() {
        val c = DrainFall.check(reading(1.0, 0.0))
        assertEquals(DrainVerdict.DRAINS, c.verdict)
        assertEquals(17.455, c.fallTowardDrainMmPerM, 0.01)
    }

    @Test
    fun nearlyFlatFloorIsTooFlat() {
        assertEquals(DrainVerdict.TOO_FLAT, DrainFall.check(reading(0.3, 0.0)).verdict)
    }

    @Test
    fun floorFallingAwayFromDrainFails() {
        assertEquals(DrainVerdict.FALLS_AWAY, DrainFall.check(reading(1.0, 180.0)).verdict)
    }

    @Test
    fun customMinimumIsRespected() {
        val c = DrainFall.check(reading(1.0, 0.0), minimumMmPerM = 20.0)
        assertEquals(DrainVerdict.TOO_FLAT, c.verdict)
    }
}
