package com.srijamalhar.thattu.core.perf

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The cost of truth (spec items B5 and E4): what an inspection cost the phone in battery, heat and
 * compute, from readings the app takes itself through public Android APIs. It is for understanding our
 * own trace and for the room card; it never writes to, reads from or imitates the organisers' tracker.
 *
 * Pure: the app feeds it snapshots and latencies, so the arithmetic is tested here.
 */
class PerfLedger {

    /**
     * One reading. Any field a phone does not support is null: many phones report no charge counter,
     * and thermal headroom needs Android 11.
     */
    data class Snapshot(
        val atMs: Long,
        /** BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER, in microamp-hours. */
        val chargeUah: Long?,
        /** Battery temperature from the sticky battery intent, in tenths of a degree Celsius. */
        val batteryDeciC: Int?,
        /** PowerManager.currentThermalStatus, 0 (none) to 6 (shutdown). */
        val thermalStatus: Int,
        /** PowerManager.getThermalHeadroom(10s): 1.0 means throttling is imminent. */
        val headroom: Float?,
        /** Java heap in use, in bytes. */
        val heapBytes: Long,
    )

    data class Report(
        val seconds: Double,
        /** Battery drawn, if the phone reports a charge counter and it fell. */
        val mAh: Double?,
        val peakBatteryC: Double?,
        val peakThermalStatus: Int,
        val minHeadroom: Float?,
        val peakHeapMb: Double,
        val inferences: Int,
        val medianMs: Double?,
        val p95Ms: Double?,
    ) {
        /** One line for the room card and the pitch, numbers only, so it reads the same in any language. */
        fun summary(): String = buildList {
            mAh?.let { add(String.format(Locale.ROOT, "%.1f mAh", it)) }
            peakBatteryC?.let { add(String.format(Locale.ROOT, "%.1f °C", it)) }
            medianMs?.let { add(String.format(Locale.ROOT, "%.1f ms/tap", it)) }
            add("${inferences}×")
        }.joinToString(" · ")

        fun toJson(): String = buildString {
            append('{')
            append("\"seconds\":").append(round2(seconds))
            append(",\"mAh\":").append(mAh?.let(::round2) ?: "null")
            append(",\"peakBatteryC\":").append(peakBatteryC?.let(::round2) ?: "null")
            append(",\"peakThermalStatus\":").append(peakThermalStatus)
            append(",\"minHeadroom\":").append(minHeadroom?.let { round2(it.toDouble()) } ?: "null")
            append(",\"peakHeapMb\":").append(round2(peakHeapMb))
            append(",\"inferences\":").append(inferences)
            append(",\"medianMs\":").append(medianMs?.let(::round2) ?: "null")
            append(",\"p95Ms\":").append(p95Ms?.let(::round2) ?: "null")
            append('}')
        }
    }

    private val snapshots = ArrayList<Snapshot>()
    private val latenciesMs = ArrayList<Double>()

    @Synchronized fun record(s: Snapshot) {
        snapshots += s
    }

    /** Time from a tap's samples to its verdict, for one inference. */
    @Synchronized fun inference(ms: Double) {
        if (ms.isFinite() && ms >= 0) latenciesMs += ms
    }

    @Synchronized fun reset() {
        snapshots.clear()
        latenciesMs.clear()
    }

    @Synchronized fun report(): Report {
        val first = snapshots.firstOrNull()
        val last = snapshots.lastOrNull()
        val charges = snapshots.mapNotNull { it.chargeUah?.takeIf { c -> c > 0 } }
        val drawn = if (charges.size >= 2) (charges.first() - charges.last()).takeIf { it >= 0 }?.div(1000.0) else null
        val sorted = latenciesMs.sorted()
        return Report(
            seconds = if (first != null && last != null) (last.atMs - first.atMs) / 1000.0 else 0.0,
            mAh = drawn,
            peakBatteryC = snapshots.mapNotNull { it.batteryDeciC }.maxOrNull()?.div(10.0),
            peakThermalStatus = snapshots.maxOfOrNull { it.thermalStatus } ?: 0,
            minHeadroom = snapshots.mapNotNull { it.headroom?.takeIf { h -> h.isFinite() && h >= 0f } }.minOrNull(),
            peakHeapMb = (snapshots.maxOfOrNull { it.heapBytes } ?: 0L) / (1024.0 * 1024.0),
            inferences = sorted.size,
            medianMs = percentile(sorted, 0.5),
            p95Ms = percentile(sorted, 0.95),
        )
    }

    companion object {
        /** Nearest-rank percentile of an already sorted list. */
        fun percentile(sorted: List<Double>, p: Double): Double? {
            if (sorted.isEmpty()) return null
            val rank = ceil(p * sorted.size).toInt().coerceIn(1, sorted.size)
            return sorted[rank - 1]
        }

        private fun round2(x: Double): String = ((x * 100).roundToInt() / 100.0).toString()
    }
}
