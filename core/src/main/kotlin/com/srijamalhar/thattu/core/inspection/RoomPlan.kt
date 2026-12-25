package com.srijamalhar.thattu.core.inspection

import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.TestKind
import java.time.Instant

/**
 * The guided "Inspect a room" flow (spec item A1), as pure rules: which tests a room needs, which of
 * them the evidence chain already holds, and the room card a buyer ends on. The app only draws it.
 */
enum class RoomType(val recordName: String) {
    BATHROOM("Bathroom"),
    BALCONY("Balcony"),
    KITCHEN("Kitchen"),
    BEDROOM("Bedroom"),
    LIVING("Living room"),
}

/** One checklist step and the record kinds that complete it. */
enum class InspectionStep(val completes: Set<TestKind>) {
    TAP_TILES(setOf(TestKind.TAP)),
    SLOPE_TO_DRAIN(setOf(TestKind.DRAIN, TestKind.SLOPE)),
    PONDING(setOf(TestKind.PONDING)),
    WALL_CRACKS(setOf(TestKind.CRACK)),
}

/** What a finding means to a buyer, from the record's defect confidence. */
enum class Severity { DEFECT, CHECK, OK }

data class StepStatus(val step: InspectionStep, val records: Int) {
    val done: Boolean get() = records > 0
}

data class Finding(val record: EvidenceRecord, val severity: Severity)

data class RoomCard(
    val room: RoomType,
    val steps: List<StepStatus>,
    /** Worst first, then newest first. */
    val findings: List<Finding>,
) {
    val complete: Boolean get() = steps.all { it.done }
    val defects: Int get() = findings.count { it.severity == Severity.DEFECT }
    val checks: Int get() = findings.count { it.severity == Severity.CHECK }
    val next: InspectionStep? get() = steps.firstOrNull { !it.done }?.step
}

object RoomPlan {
    const val DEFECT_AT = 0.7
    const val CHECK_AT = 0.3

    /**
     * The tests each room needs, in the order a person kneeling on the floor would do them. Wet rooms
     * get slope and ponding because water that does not reach the drain is the most common snag there.
     */
    fun steps(room: RoomType): List<InspectionStep> = when (room) {
        RoomType.BATHROOM, RoomType.BALCONY ->
            listOf(InspectionStep.TAP_TILES, InspectionStep.SLOPE_TO_DRAIN, InspectionStep.PONDING, InspectionStep.WALL_CRACKS)
        RoomType.KITCHEN -> listOf(InspectionStep.TAP_TILES, InspectionStep.SLOPE_TO_DRAIN, InspectionStep.WALL_CRACKS)
        RoomType.BEDROOM, RoomType.LIVING -> listOf(InspectionStep.TAP_TILES, InspectionStep.WALL_CRACKS)
    }

    fun severity(record: EvidenceRecord): Severity = when {
        record.defectConfidence >= DEFECT_AT -> Severity.DEFECT
        record.defectConfidence >= CHECK_AT -> Severity.CHECK
        else -> Severity.OK
    }

    /**
     * Builds the room card from the evidence chain. Only records for this room, captured at or after
     * [since] (when this inspection started), count, so last month's scan does not tick today's boxes.
     */
    fun card(room: RoomType, records: List<EvidenceRecord>, since: Instant = Instant.EPOCH): RoomCard {
        val steps = steps(room)
        val wanted = steps.flatMap { it.completes }.toSet()
        val mine = records.filter { it.room == room.recordName && !it.capturedAt.isBefore(since) && it.kind in wanted }
        return RoomCard(
            room = room,
            steps = steps.map { step -> StepStatus(step, mine.count { it.kind in step.completes }) },
            findings = mine.map { Finding(it, severity(it)) }
                .sortedWith(compareBy<Finding> { it.severity.ordinal }.thenByDescending { it.record.capturedAt }),
        )
    }
}
