package com.srijamalhar.thattu.core.rera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReraClockTest {

    private val possession = LocalDate.of(2025, 3, 1)
    private val served = LocalDate.of(2026, 12, 20)
    private val claim = DefectClaim(possession, served)

    @Test
    fun liabilityRunsFiveYearsFromPossession() {
        assertTrue(Rera14.isWithinLiability(possession, LocalDate.of(2030, 3, 1)))
        assertFalse(Rera14.isWithinLiability(possession, LocalDate.of(2030, 3, 2)))
        assertFalse(Rera14.isWithinLiability(possession, LocalDate.of(2025, 2, 28)))
    }

    @Test
    fun builderGetsThirtyDays() {
        assertEquals(LocalDate.of(2027, 1, 19), claim.repairDueOn)
        assertEquals(30L, claim.daysLeft(served))
        assertEquals(-1L, claim.daysLeft(LocalDate.of(2027, 1, 20)))
    }

    @Test
    fun stagesFollowTheClock() {
        assertEquals(ClaimStage.AWAITING_REPAIR, claim.stage(LocalDate.of(2027, 1, 5)))
        assertEquals(ClaimStage.RESCAN_DUE, claim.stage(LocalDate.of(2027, 1, 19)))
        val stillBroken = claim.withRescan(RescanResult.NOT_FIXED, LocalDate.of(2027, 1, 20))
        assertEquals(ClaimStage.ESCALATE, stillBroken.stage(LocalDate.of(2027, 1, 20)))
    }

    @Test
    fun earlyFailedRescanDoesNotEscalateYet() {
        val early = claim.withRescan(RescanResult.NOT_FIXED, LocalDate.of(2027, 1, 2))
        assertEquals(ClaimStage.AWAITING_REPAIR, early.stage(LocalDate.of(2027, 1, 2)))
        assertEquals(ClaimStage.RESCAN_DUE, early.stage(LocalDate.of(2027, 1, 25)))
    }

    @Test
    fun verifiedRepairClosesTheClaim() {
        val fixed = claim.withRescan(RescanResult.FIXED, LocalDate.of(2027, 1, 10))
        assertEquals(ClaimStage.FIXED, fixed.stage(LocalDate.of(2027, 2, 1)))
    }

    @Test
    fun noticeAfterFiveYearsIsOutsideLiability() {
        val late = DefectClaim(possession, LocalDate.of(2030, 6, 1))
        assertEquals(ClaimStage.OUTSIDE_LIABILITY, late.stage(LocalDate.of(2030, 6, 2)))
    }
}
