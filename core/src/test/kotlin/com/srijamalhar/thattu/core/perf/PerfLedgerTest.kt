package com.srijamalhar.thattu.core.perf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerfLedgerTest {

    private fun snap(atS: Long, uah: Long?, deciC: Int?, status: Int = 0, headroom: Float? = 0.4f, heapMb: Long = 40) =
        PerfLedger.Snapshot(atS * 1000, uah, deciC, status, headroom, heapMb * 1024 * 1024)

    @Test
    fun batteryHeatAndLatencyAddUp() {
        val ledger = PerfLedger()
        ledger.record(snap(0, 4_000_000, 312))
        ledger.record(snap(60, 3_998_500, 335, status = 1, headroom = 0.55f, heapMb = 62))
        ledger.record(snap(120, 3_996_800, 329, headroom = 0.5f))
        listOf(4.0, 6.0, 5.0, 9.0, 5.5).forEach(ledger::inference)
        val r = ledger.report()
        assertEquals(120.0, r.seconds, 1e-9)
        assertEquals(3.2, r.mAh!!, 1e-9)
        assertEquals(33.5, r.peakBatteryC!!, 1e-9)
        assertEquals(1, r.peakThermalStatus)
        assertEquals(0.4f, r.minHeadroom!!, 1e-6f)
        assertEquals(62.0, r.peakHeapMb, 1e-9)
        assertEquals(5, r.inferences)
        assertEquals(5.5, r.medianMs!!, 1e-9)
        assertEquals(9.0, r.p95Ms!!, 1e-9)
        assertEquals("3.2 mAh · 33.5 °C · 5.5 ms/tap · 5×", r.summary())
    }

    @Test
    fun unsupportedReadingsStayNullInsteadOfInventingNumbers() {
        val ledger = PerfLedger()
        ledger.record(snap(0, null, null, headroom = Float.NaN))
        ledger.record(snap(30, 0, null, headroom = null))
        val r = ledger.report()
        assertNull("no charge counter means no mAh, never a guess", r.mAh)
        assertNull(r.peakBatteryC)
        assertNull(r.minHeadroom)
        assertNull(r.medianMs)
        assertTrue(r.toJson().contains("\"mAh\":null"))
    }

    @Test
    fun chargingDuringTheInspectionIsNotReportedAsNegativeDrain() {
        val ledger = PerfLedger()
        ledger.record(snap(0, 3_000_000, 300))
        ledger.record(snap(60, 3_100_000, 300))
        assertNull(ledger.report().mAh)
    }

    @Test
    fun percentileIsNearestRank() {
        val xs = (1..20).map { it.toDouble() }
        assertEquals(10.0, PerfLedger.percentile(xs, 0.5)!!, 0.0)
        assertEquals(19.0, PerfLedger.percentile(xs, 0.95)!!, 0.0)
        assertEquals(1.0, PerfLedger.percentile(listOf(1.0), 0.95)!!, 0.0)
        assertNull(PerfLedger.percentile(emptyList(), 0.5))
    }

    @Test
    fun jsonExportIsStableAndComplete() {
        val ledger = PerfLedger()
        ledger.record(snap(0, 2_000_000, 300))
        ledger.record(snap(10, 1_999_000, 301))
        ledger.inference(3.333)
        assertEquals(
            "{\"seconds\":10.0,\"mAh\":1.0,\"peakBatteryC\":30.1,\"peakThermalStatus\":0,\"minHeadroom\":0.4," +
                "\"peakHeapMb\":40.0,\"inferences\":1,\"medianMs\":3.33,\"p95Ms\":3.33}",
            ledger.report().toJson(),
        )
    }
}
