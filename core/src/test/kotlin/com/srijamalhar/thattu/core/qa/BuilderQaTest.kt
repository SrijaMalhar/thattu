package com.srijamalhar.thattu.core.qa

import com.srijamalhar.thattu.core.evidence.EvidenceChain
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.TestKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class BuilderQaTest {

    private fun records(vararg taps: Pair<String, Double>, rescanFirst: Double? = null): List<EvidenceRecord> {
        val c = EvidenceChain()
        var t = Instant.parse("2026-12-24T09:00:00Z")
        fun add(loc: String, p: Double) {
            t = t.plusSeconds(60)
            c.append(EvidenceRecord("r${c.records.size}", t, "Bathroom", loc, TestKind.TAP, Measurement(p, "p_hollow"), "tap", null, 0.9, p, emptyList(), "iQOO 16", "0.2.0", c.head))
        }
        taps.forEach { (loc, p) -> add(loc, p) }
        rescanFirst?.let { add(taps.first().first, it) }
        return c.records
    }

    private val notes = listOf(
        "", "plain", "comma, inside", "quote \"here\"", "two\nlines", "ಕನ್ನಡ ಟಿಪ್ಪಣಿ", "=SUM(A1:A9)", "  padded  ", "-5 mm low", "@builder",
    )

    private fun batch(): List<QaUnit> = (1..10).map { n ->
        val rec = when (n % 4) {
            0 -> emptyList()
            1 -> records("B1" to 0.1, "B2" to 0.2)
            2 -> records("B1" to 0.9, "B2" to 0.1)
            else -> records("B1" to 0.9, "B2" to 0.1, rescanFirst = 0.8)
        }
        BuilderQa.summarise("U-$n", if (n <= 5) "Tower A" else "Tower B", "${n}0${n}", rec, notes[n - 1])
    }

    @Test
    fun tenUnitsExportAndReimportWithoutLoss() {
        val units = batch()
        val csv = BuilderQa.toCsv(units)
        assertEquals(units, BuilderQa.fromCsv(csv))
    }

    @Test
    fun statusFollowsTheEvidence() {
        val byId = batch().associateBy { it.id }
        assertEquals(UnitStatus.READY, byId["U-1"]!!.status)
        assertEquals(UnitStatus.IN_PROGRESS, byId["U-2"]!!.status)
        assertEquals(UnitStatus.REWORK, byId["U-3"]!!.status) // re-scanned and still hollow
        assertEquals(UnitStatus.NOT_STARTED, byId["U-4"]!!.status)
        assertEquals("Bathroom", byId["U-2"]!!.worstRoom)
        assertNull(byId["U-4"]!!.evidenceHead)
        val fixed = BuilderQa.summarise("U-x", "A", "1", records("B1" to 0.9, "B2" to 0.1, rescanFirst = 0.05))
        assertEquals(UnitStatus.READY, fixed.status) // the repair re-scan replaced the defect
    }

    @Test
    fun aSpreadsheetEditedCopyStillReads() {
        val edited = "\uFEFFnotes,status,unit_id,tower,flat,site_engineer\n" +
            "\"grout, recheck\",rework,U-9,Tower B,909,Ravi\n" +
            "ok,READY,U-10,Tower B,1010,Asha\n"
        val units = BuilderQa.fromCsv(edited)
        assertEquals(2, units.size)
        assertEquals(UnitStatus.REWORK, units[0].status)
        assertEquals("grout, recheck", units[0].notes)
        assertEquals(0, units[1].defects)
    }

    @Test
    fun formulasAreDefusedForSpreadsheets() {
        val csv = BuilderQa.toCsv(batch())
        assertEquals(true, csv.contains("\"'=SUM(A1:A9)\""))
        assertEquals(false, csv.contains(",=SUM"))
    }

    @Test
    fun progressCountsTheBatch() {
        val p = BuilderQa.progress(batch())
        assertEquals(10, p.total)
        assertEquals(3, p.ready)
        assertEquals(2, p.notStarted)
        assertEquals(2, p.rework)
    }
}
