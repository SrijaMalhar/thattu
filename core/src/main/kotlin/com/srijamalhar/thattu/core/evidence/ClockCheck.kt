package com.srijamalhar.thattu.core.evidence

import java.time.Duration
import java.time.Instant

enum class ClockIssueKind { STEPS_BACK, IN_THE_FUTURE, WRONG_AT_ANCHOR }

data class ClockIssue(val index: Int, val record: EvidenceRecord, val kind: ClockIssueKind, val by: Duration)

/**
 * Catches a phone clock that was changed while the evidence was being collected.
 *
 * The chain fixes the order records were captured in, and nobody can reorder them without breaking it.
 * So if a record's time is earlier than a record before it, the clock was set back between the two;
 * and a record stamped later than the moment someone checks it was made on a clock set ahead.
 * A clock that was wrong from the start and never changed is caught by a [TimeAnchor] record, which
 * compares the phone's clock with network or satellite time the user cannot set.
 */
object ClockCheck {

    /** Network time corrections move the clock by seconds; anything beyond this is not an accident. */
    val TOLERANCE: Duration = Duration.ofMinutes(2)

    fun inspect(records: List<EvidenceRecord>, now: Instant, tolerance: Duration = TOLERANCE): List<ClockIssue> {
        val issues = ArrayList<ClockIssue>()
        var latest: Instant? = null
        for ((i, r) in records.withIndex()) {
            val before = latest
            if (before != null && r.capturedAt < before - tolerance) {
                issues += ClockIssue(i, r, ClockIssueKind.STEPS_BACK, Duration.between(r.capturedAt, before))
            }
            if (r.capturedAt > now + tolerance) {
                issues += ClockIssue(i, r, ClockIssueKind.IN_THE_FUTURE, Duration.between(now, r.capturedAt))
            }
            val offset = TimeAnchor.offsetOf(r)
            if (offset != null && offset.abs() > tolerance) {
                issues += ClockIssue(i, r, ClockIssueKind.WRONG_AT_ANCHOR, offset.abs())
            }
            if (before == null || r.capturedAt > before) latest = r.capturedAt
        }
        return issues
    }
}

/**
 * A record that pins the evidence to time the user cannot change. When the phone has network time (NTP,
 * Android 13+) or satellite time (GNSS, Android 12+), the app appends one of these: its measurement is how
 * far the phone's clock is from that source, in seconds (positive when the phone runs ahead). Because it
 * sits in the chain, nobody can remove or edit it without breaking the seal.
 */
object TimeAnchor {
    const val UNIT = "clock_offset_s"
    const val LOCATION = "Phone clock"

    fun isAnchor(r: EvidenceRecord) = r.kind == TestKind.NOTE && r.measurement?.unit == UNIT

    /** Phone clock minus trusted time, or null when the record is not an anchor. */
    fun offsetOf(r: EvidenceRecord): Duration? =
        if (isAnchor(r)) Duration.ofMillis(Math.round(r.measurement!!.value * 1000)) else null

    /** Seconds the phone's clock is ahead of the trusted source (negative when behind). */
    fun offsetSeconds(phoneNow: Instant, trustedNow: Instant): Double = Duration.between(trustedNow, phoneNow).toMillis() / 1000.0

    /** The latest anchor's index and offset, if the evidence has one. */
    fun latest(records: List<EvidenceRecord>): Pair<Int, Duration>? =
        records.indices.reversed().firstNotNullOfOrNull { i -> offsetOf(records[i])?.let { i to it } }
}
