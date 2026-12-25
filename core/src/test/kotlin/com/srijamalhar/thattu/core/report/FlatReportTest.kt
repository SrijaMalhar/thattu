package com.srijamalhar.thattu.core.report

import com.srijamalhar.thattu.core.evidence.EvidenceChain
import com.srijamalhar.thattu.core.evidence.EvidenceRecord
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.inspection.Severity
import com.srijamalhar.thattu.core.rera.FlatDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class FlatReportTest {

    private val chain = EvidenceChain(emptyList()).apply {
        var n = 0
        fun add(room: String, kind: TestKind, m: Measurement?, defect: Double, day: String = "2026-12-18") {
            n++
            append(
                EvidenceRecord(
                    id = "r$n", capturedAt = Instant.parse("${day}T10:0$n:00Z"), room = room, location = "Spot $n", kind = kind,
                    measurement = m, method = "test", calibration = null, measurementConfidence = 0.9, defectConfidence = defect,
                    mediaSha256 = emptyList(), device = "iQOO 16", appVersion = "0.2.0", previousHash = head,
                ),
            )
        }
        add("Bedroom", TestKind.TAP, Measurement(0.1, "p_hollow"), 0.1)
        add("Bathroom", TestKind.TAP, Measurement(0.93, "p_hollow"), 0.93)
        add("Bathroom", TestKind.DRAIN, Measurement(-4.2, "mm/m"), 0.8)
        add("Bathroom", TestKind.CRACK, Measurement(0.4, "mm"), 0.5)
        add("Report", TestKind.NOTE, Measurement(2.0, "s"), 0.0, day = "2026-12-19")
    }

    private val report = FlatReport.build(chain.records, "thattu1:payload", FlatDetails(ownerName = "A. Buyer", flat = "B-1204"))

    @Test
    fun worstRoomFirstAndWorstFindingFirstWithinIt() {
        assertEquals(listOf("Bathroom", "Bedroom"), report.rooms.map { it.name })
        assertEquals(listOf(Severity.DEFECT, Severity.DEFECT, Severity.CHECK), report.rooms.first().items.map { it.severity })
        assertEquals(2, report.defects)
        assertEquals(1, report.checks)
        assertEquals(1, report.fine)
    }

    @Test
    fun timeAnchorsAreEvidenceNotSnags() {
        assertTrue(report.rooms.none { it.name == "Report" })
        assertTrue(report.trust.any { it.contains("trusted time 1 time") })
        assertTrue(report.details.contains("Inspected" to "2026-12-18 to 2026-12-19"))
    }

    @Test
    fun readingsAreInWordsABuilderUnderstands() {
        val items = report.rooms.first().items
        assertEquals("93% likely hollow", items[0].reading)
        assertEquals("falls 4.2 mm/m AWAY from the drain", items[1].reading)
        assertEquals("0.4 mm wide", items[2].reading)
    }

    @Test
    fun trustSectionCarriesTheHeadAndHowToVerify() {
        assertTrue(report.trust.first().startsWith("Evidence chain intact: 5 records"))
        assertTrue(report.trust.any { it == "Chain head: ${chain.head}" })
        assertTrue(report.trust.last().contains(FlatReport.VERIFY_URL))
        assertEquals(listOf("Owner" to "A. Buyer", "Flat" to "B-1204"), report.details.take(2))
    }

    @Test
    fun anEditedChainIsReportedAsBroken() {
        val edited = chain.records.toMutableList().also { it[1] = it[1].copy(defectConfidence = 0.05) }
        val r = FlatReport.build(edited, "thattu1:payload")
        assertTrue(r.trust.first(), r.trust.first().startsWith("Evidence chain BROKEN at record 3"))
    }
}
