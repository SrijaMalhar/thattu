package com.srijamalhar.thattu.core.timeline

import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.rera.ReraLetters
import com.srijamalhar.thattu.core.slope.DrainFall

enum class Change { OK, NEW_DEFECT, STILL_DEFECTIVE, WORSENED, FIXED }

/** Every reading of one spot, oldest first, and what changed between the last two. */
data class SpotHistory(
    val room: String,
    val location: String,
    val kind: TestKind,
    val readings: List<EvidenceRecord>,
    val change: Change,
) {
    val latest: EvidenceRecord get() = readings.last()
}

enum class TenancyStatus { PRE_EXISTING, NEW_DURING_TENANCY }

data class TenancyFinding(val location: String, val room: String, val kind: TestKind, val status: TenancyStatus, val moveOut: EvidenceRecord)

/**
 * The property's health over time. Records are never edited, so a re-scan is a new record at the
 * same room and location; comparing them shows repairs, growing cracks and new defects.
 */
object HealthTimeline {

    /** A crack must widen by more than this to count as growth, above the measurement's own noise. */
    const val CRACK_GROWTH_MM = 0.2

    fun isDefect(r: EvidenceRecord): Boolean {
        val v = r.measurement?.value ?: return false
        return when (r.kind) {
            TestKind.TAP -> v >= ReraLetters.HOLLOW_THRESHOLD
            TestKind.DRAIN -> v < DrainFall.DEFAULT_MINIMUM_MM_PER_M
            TestKind.CRACK -> v >= 0.1
            else -> r.defectConfidence >= 0.7
        }
    }

    fun spots(records: List<EvidenceRecord>): List<SpotHistory> =
        records.groupBy { Triple(it.room, it.location, it.kind) }
            .map { (key, group) ->
                val sorted = group.sortedBy { it.capturedAt }
                SpotHistory(key.first, key.second, key.third, sorted, change(sorted))
            }
            .sortedWith(compareBy({ it.change.ordinal == 0 }, { it.room }, { it.location }))

    private fun change(readings: List<EvidenceRecord>): Change {
        val now = readings.last()
        val before = readings.getOrNull(readings.size - 2)
        val defectNow = isDefect(now)
        if (before == null) return if (defectNow) Change.NEW_DEFECT else Change.OK
        val defectBefore = isDefect(before)
        return when {
            defectBefore && !defectNow -> Change.FIXED
            !defectBefore && defectNow -> Change.NEW_DEFECT
            defectNow && now.kind == TestKind.CRACK && grew(before, now) -> Change.WORSENED
            defectNow -> Change.STILL_DEFECTIVE
            else -> Change.OK
        }
    }

    private fun grew(before: EvidenceRecord, now: EvidenceRecord): Boolean {
        val a = before.measurement?.value ?: return false
        val b = now.measurement?.value ?: return false
        return b - a > CRACK_GROWTH_MM
    }

    /** For tenants: which defects at move-out were already recorded at move-in. */
    fun tenancy(moveIn: List<EvidenceRecord>, moveOut: List<EvidenceRecord>): List<TenancyFinding> {
        val known = moveIn.filter(::isDefect).map { Triple(it.room, it.location, it.kind) }.toSet()
        return moveOut.filter(::isDefect).map {
            val status = if (Triple(it.room, it.location, it.kind) in known) TenancyStatus.PRE_EXISTING else TenancyStatus.NEW_DURING_TENANCY
            TenancyFinding(it.location, it.room, it.kind, status, it)
        }
    }
}
