package com.srijamalhar.thattu.core.evidence

import java.time.Duration
import java.time.Instant

enum class ClockIssueKind { STEPS_BACK, IN_THE_FUTURE }

data class ClockIssue(val index: Int, val record: EvidenceRecord, val kind: ClockIssueKind, val by: Duration)

/**
 * Catches a phone clock that was changed while the evidence was being collected.
 *
 * The chain fixes the order records were captured in, and nobody can reorder them without breaking it.
 * So if a record's time is earlier than a record before it, the clock was set back between the two;
 * and a record stamped later than the moment someone checks it was made on a clock set ahead.
 * A clock that was wrong before the first record and never changed is not caught: that needs a
 * trusted time source, such as attested network time.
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
            if (before == null || r.capturedAt > before) latest = r.capturedAt
        }
        return issues
    }
}
