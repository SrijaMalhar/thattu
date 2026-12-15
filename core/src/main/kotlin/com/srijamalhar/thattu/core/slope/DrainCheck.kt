package com.srijamalhar.thattu.core.slope

enum class DrainVerdict { DRAINS, TOO_FLAT, FALLS_AWAY }

data class DrainCheck(
    val fallTowardDrainMmPerM: Double,
    val minimumMmPerM: Double,
    val verdict: DrainVerdict,
)

/**
 * Checks that a wet-area floor falls toward its drain.
 *
 * The user lays the phone with its top edge pointing at the drain, so the drain bearing is 0°
 * unless the app measured another bearing. The minimum fall defaults to 1 in 100 and can be set
 * to match local guidance.
 */
object DrainFall {
    const val DEFAULT_MINIMUM_MM_PER_M = 10.0

    fun check(
        reading: SlopeReading,
        drainBearingDeg: Double = 0.0,
        minimumMmPerM: Double = DEFAULT_MINIMUM_MM_PER_M,
    ): DrainCheck {
        val fall = reading.fallToward(drainBearingDeg)
        val verdict = when {
            fall < 0.0 -> DrainVerdict.FALLS_AWAY
            fall < minimumMmPerM -> DrainVerdict.TOO_FLAT
            else -> DrainVerdict.DRAINS
        }
        return DrainCheck(fall, minimumMmPerM, verdict)
    }
}
