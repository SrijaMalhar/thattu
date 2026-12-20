package com.srijamalhar.thattu.platform.perf

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import com.srijamalhar.thattu.core.perf.PerfLedger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Feeds [PerfLedger] with what the phone itself reports: the battery charge counter, battery temperature,
 * thermal status and headroom, and heap use, every few seconds while an inspection runs. Read-only, public
 * APIs, no extra permission. The numbers are ours to understand our own cost; they are not the organisers'.
 */
class PerfMonitor(private val context: Context) {

    val ledger = PerfLedger()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private val _report = MutableStateFlow(ledger.report())
    val report: StateFlow<PerfLedger.Report> = _report.asStateFlow()

    private val battery = context.getSystemService(BatteryManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)

    /** Starts a fresh ledger. Calling it again restarts the count. */
    fun start(periodMs: Long = 5_000) {
        job?.cancel()
        ledger.reset()
        job = scope.launch {
            while (isActive) {
                ledger.record(snapshot())
                _report.value = ledger.report()
                delay(periodMs)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        ledger.record(snapshot())
        _report.value = ledger.report()
    }

    /** Called by an instrument after each inference, with the time from samples to verdict. */
    fun inference(ms: Double) {
        ledger.inference(ms)
        _report.value = ledger.report()
    }

    private fun snapshot(): PerfLedger.Snapshot {
        val charge = battery?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            ?.takeIf { it > 0 && it != Long.MIN_VALUE }
        val temp = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?.takeIf { it != Int.MIN_VALUE }
        val headroom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) power?.getThermalHeadroom(10)?.takeIf { !it.isNaN() } else null
        val runtime = Runtime.getRuntime()
        return PerfLedger.Snapshot(
            atMs = SystemClock.elapsedRealtime(),
            chargeUah = charge,
            batteryDeciC = temp,
            thermalStatus = power?.currentThermalStatus ?: 0,
            headroom = headroom,
            heapBytes = runtime.totalMemory() - runtime.freeMemory(),
        )
    }
}
