package com.srijamalhar.thattu.core.rera

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * RERA Section 14(3): defects reported within five years of possession must be fixed by the
 * builder free of charge within 30 days.
 */
object Rera14 {
    const val LIABILITY_YEARS = 5L
    const val REPAIR_DAYS = 30L

    fun liabilityEndsOn(possession: LocalDate): LocalDate = possession.plusYears(LIABILITY_YEARS)

    fun isWithinLiability(possession: LocalDate, reportedOn: LocalDate): Boolean =
        !reportedOn.isBefore(possession) && !reportedOn.isAfter(liabilityEndsOn(possession))

    fun repairDueOn(noticeServedOn: LocalDate): LocalDate = noticeServedOn.plusDays(REPAIR_DAYS)
}

enum class RescanResult { FIXED, NOT_FIXED }

enum class ClaimStage {
    /** Reported after the five-year window: Thattu still documents it, but 14(3) does not apply. */
    OUTSIDE_LIABILITY,
    /** Notice served; the builder still has time. */
    AWAITING_REPAIR,
    /** 30 days are up and the defect has not been re-scanned. */
    RESCAN_DUE,
    /** A re-scan shows the defect is gone. */
    FIXED,
    /** 30 days are up and a re-scan still finds the defect: draft the complaint. */
    ESCALATE,
}

/** Tracks one defect notice from the day it is served. */
data class DefectClaim(
    val possessionOn: LocalDate,
    val noticeServedOn: LocalDate,
    val rescan: RescanResult? = null,
    val rescanOn: LocalDate? = null,
) {
    val repairDueOn: LocalDate get() = Rera14.repairDueOn(noticeServedOn)

    fun stage(today: LocalDate): ClaimStage = when {
        !Rera14.isWithinLiability(possessionOn, noticeServedOn) -> ClaimStage.OUTSIDE_LIABILITY
        rescan == RescanResult.FIXED -> ClaimStage.FIXED
        today.isBefore(repairDueOn) -> ClaimStage.AWAITING_REPAIR
        rescan == RescanResult.NOT_FIXED && rescanOn != null && !rescanOn.isBefore(repairDueOn) -> ClaimStage.ESCALATE
        else -> ClaimStage.RESCAN_DUE
    }

    /** Days until the builder's deadline; negative once it has passed. */
    fun daysLeft(today: LocalDate): Long = ChronoUnit.DAYS.between(today, repairDueOn)

    fun withRescan(result: RescanResult, on: LocalDate): DefectClaim = copy(rescan = result, rescanOn = on)
}
