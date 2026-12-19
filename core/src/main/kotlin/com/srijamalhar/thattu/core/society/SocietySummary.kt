package com.srijamalhar.thattu.core.society

import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.timeline.HealthTimeline
import com.srijamalhar.thattu.core.vision.CrackCategory

/** One flat's current state: only the latest reading of each spot counts, so a verified repair drops out. */
data class FlatSummary(
    val flat: String,
    val spotsTested: Int,
    val defects: List<EvidenceRecord>,
    /** A crack in BRE 251 category 3 or worse. */
    val needsEngineer: Boolean,
    /** The flat's report passed the chain and seal checks. */
    val intact: Boolean,
) {
    val defectKinds: Set<TestKind> get() = defects.map { it.kind }.toSet()
}

/** A defect found in so many flats that it is more likely the building's workmanship than bad luck. */
data class BuildingPattern(val kind: TestKind, val flatsWithDefect: Int, val flatsTested: Int) {
    val share: Double get() = flatsWithDefect.toDouble() / flatsTested
}

/**
 * For a housing society: many flats' sealed reports in one view. Shows which flats are worst, which
 * need an engineer, and which defects repeat across the building, which the society can raise with the
 * builder as one complaint instead of one per flat.
 */
data class SocietySummary(val flats: List<FlatSummary>, val patterns: List<BuildingPattern>) {

    /** Open defects in reports that passed their checks; a tampered report's numbers can't be counted on. */
    val totalDefects: Int get() = flats.filter { it.intact }.sumOf { it.defects.size }

    companion object {
        /** Defects in at least half the flats that tested for them, and in at least this many flats. */
        const val PATTERN_MIN_FLATS = 3
        const val PATTERN_MIN_SHARE = 0.5

        fun of(reports: Map<String, List<EvidenceRecord>>, intact: Map<String, Boolean> = emptyMap()): SocietySummary {
            val flats = reports.map { (flat, records) ->
                val latest = HealthTimeline.spots(records).map { it.latest }
                val defects = latest.filter(HealthTimeline::isDefect)
                FlatSummary(
                    flat = flat,
                    spotsTested = latest.size,
                    defects = defects,
                    needsEngineer = defects.any { it.kind == TestKind.CRACK && CrackCategory.of(it.measurement!!.value).needsEngineer },
                    intact = intact[flat] ?: true,
                )
            }.sortedWith(compareByDescending<FlatSummary> { it.needsEngineer }.thenByDescending { it.defects.size }.thenBy { it.flat })

            // Patterns are built from intact reports only.
            val trusted = reports.filterKeys { intact[it] ?: true }
            val kinds = trusted.values.flatten().map { it.kind }.toSet()
            val patterns = kinds.mapNotNull { kind ->
                val tested = trusted.count { (_, records) -> records.any { it.kind == kind } }
                val withDefect = flats.count { it.intact && kind in it.defectKinds }
                BuildingPattern(kind, withDefect, tested).takeIf { withDefect >= PATTERN_MIN_FLATS && it.share >= PATTERN_MIN_SHARE }
            }.sortedByDescending { it.share }
            return SocietySummary(flats, patterns)
        }
    }
}
