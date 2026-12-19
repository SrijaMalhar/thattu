package com.srijamalhar.thattu.platform.time

import android.os.Build
import android.os.SystemClock
import java.time.Instant

/**
 * Time the user cannot set: Android's network time (NTP, Android 13+) or satellite time (GNSS,
 * Android 12+). Neither needs a permission, and changing the clock in Settings does not move them.
 */
object TrustedClock {

    data class Reading(val trusted: Instant, val phone: Instant, val source: String)

    /** Null when the phone has no trusted time right now (offline, no satellite fix, or older Android). */
    fun read(): Reading? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { SystemClock.currentNetworkTimeClock().instant() }.getOrNull()
                ?.let { return Reading(it, Instant.now(), "network time") }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { SystemClock.currentGnssTimeClock().instant() }.getOrNull()
                ?.let { return Reading(it, Instant.now(), "satellite time") }
        }
        return null
    }
}
