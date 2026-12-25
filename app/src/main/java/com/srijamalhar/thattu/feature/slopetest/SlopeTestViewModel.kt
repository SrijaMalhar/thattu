package com.srijamalhar.thattu.feature.slopetest

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.slope.DrainCheck
import com.srijamalhar.thattu.core.slope.DrainFall
import com.srijamalhar.thattu.core.slope.DrainVerdict
import com.srijamalhar.thattu.core.slope.SlopeEstimator
import com.srijamalhar.thattu.core.slope.SlopeReading
import com.srijamalhar.thattu.core.slope.Vec3
import com.srijamalhar.thattu.data.repository.EvidenceDraft
import com.srijamalhar.thattu.data.repository.EvidenceRepository
import com.srijamalhar.thattu.di.AppContainer
import com.srijamalhar.thattu.platform.sensors.GravitySensor
import com.srijamalhar.thattu.ui.UiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SlopeStep { FIRST, TURN, DONE }

data class SlopeState(
    val room: String = "Bathroom",
    val step: SlopeStep = SlopeStep.FIRST,
    val measuring: Boolean = false,
    val liveTiltDeg: Double? = null,
    val result: SlopeReading? = null,
    val naiveFallMmPerM: Double? = null,
    val drain: DrainCheck? = null,
    val sensorAvailable: Boolean = true,
    val message: UiText? = null,
)

class SlopeTestViewModel(
    private val gravity: GravitySensor,
    private val evidence: EvidenceRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(SlopeState(sensorAvailable = gravity.available))
    val state: StateFlow<SlopeState> = _state.asStateFlow()

    private var first: List<Vec3> = emptyList()
    private var liveJob: Job? = null

    /** Live tilt while the screen is open, so the user can see the phone settle. */
    fun startLive() {
        if (liveJob != null || !gravity.available) return
        liveJob = viewModelScope.launch {
            try {
                gravity.readings().collect { g -> _state.update { it.copy(liveTiltDeg = SlopeEstimator.fromGravity(listOf(g)).tiltDeg) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = UiText.res(R.string.slope_sensor_stopped, e.message ?: e.javaClass.simpleName)) }
            }
        }
    }

    fun stopLive() {
        liveJob?.cancel()
        liveJob = null
    }

    fun setRoom(room: String) = _state.update { it.copy(room = room) }

    fun measure() {
        if (_state.value.measuring) return
        viewModelScope.launch {
            _state.update { it.copy(measuring = true, message = null) }
            val samples = try {
                gravity.sample()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            if (samples.isEmpty()) {
                _state.update { it.copy(measuring = false, message = UiText.res(R.string.slope_no_readings)) }
                return@launch
            }
            when (_state.value.step) {
                SlopeStep.FIRST -> {
                    first = samples
                    _state.update { it.copy(step = SlopeStep.TURN, measuring = false) }
                }
                SlopeStep.TURN -> finish(samples)
                SlopeStep.DONE -> _state.update { it.copy(measuring = false) }
            }
        }
    }

    fun restart() {
        first = emptyList()
        _state.update { it.copy(step = SlopeStep.FIRST, result = null, drain = null, naiveFallMmPerM = null) }
    }

    private suspend fun finish(turned: List<Vec3>) {
        val reading = SlopeEstimator.fromReversal(first, turned)
        val naive = SlopeEstimator.fromGravity(first)
        val drain = DrainFall.check(reading)
        _state.update {
            it.copy(step = SlopeStep.DONE, measuring = false, result = reading, drain = drain, naiveFallMmPerM = naive.fallMmPerM)
        }
        evidence.append(
            EvidenceDraft(
                room = _state.value.room,
                location = "Floor by the drain",
                kind = TestKind.DRAIN,
                measurement = Measurement(drain.fallTowardDrainMmPerM, "mm/m"),
                method = "gravity sensor, two readings with a 180-degree turn",
                calibration = "180-degree reversal",
                measurementConfidence = reading.stability,
                defectConfidence = when (drain.verdict) {
                    DrainVerdict.DRAINS -> 0.1
                    DrainVerdict.TOO_FLAT -> 0.6
                    DrainVerdict.FALLS_AWAY -> 0.9
                },
            ),
        )
    }

    override fun onCleared() = stopLive()

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                SlopeTestViewModel(container.gravity, container.evidence).also { vm -> container.inspection.value?.let { vm.setRoom(it.room.recordName) } }
            }
        }
    }
}
