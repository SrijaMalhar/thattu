package com.srijamalhar.thattu.feature.ponding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.vision.GrayImage
import com.srijamalhar.thattu.core.vision.Mask
import com.srijamalhar.thattu.core.vision.PondingState
import com.srijamalhar.thattu.core.vision.PondingTracker
import com.srijamalhar.thattu.core.vision.PondingVerdict
import com.srijamalhar.thattu.data.repository.EvidenceDraft
import com.srijamalhar.thattu.data.repository.EvidenceRepository
import com.srijamalhar.thattu.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

enum class PondingPhase { AIM, TRACKING, DONE }

data class PondingUiState(
    val room: String = "Bathroom",
    val location: String = "Floor by the drain",
    val phase: PondingPhase = PondingPhase.AIM,
    val reading: PondingState? = null,
    val wet: Mask? = null,
    val saved: Boolean = false,
    val message: String? = null,
)

class PondingViewModel(private val evidence: EvidenceRepository) : ViewModel() {

    private val _state = MutableStateFlow(PondingUiState())
    val state: StateFlow<PondingUiState> = _state.asStateFlow()
    private val latest = AtomicReference<GrayImage?>(null)
    @Volatile private var tracker: PondingTracker? = null

    /** Camera thread: keep the newest frame and, while tracking, follow the water in it. */
    fun onFrame(frame: GrayImage) {
        latest.set(frame)
        val t = tracker ?: return
        val reading = t.update(frame)
        val finished = reading.verdict != PondingVerdict.SPREADING
        if (finished) tracker = null
        _state.update {
            it.copy(reading = reading, wet = t.wetMask, phase = if (finished) PondingPhase.DONE else PondingPhase.TRACKING)
        }
    }

    /** The drain sits under the crosshair, which is the centre of the frame. */
    fun recordDryFloor() {
        val dry = latest.get() ?: return _state.update { it.copy(message = "The camera hasn't delivered a frame yet.") }
        tracker = PondingTracker(dry, dry.width / 2, dry.height / 2, drainRadiusPx = dry.width * 0.06)
        _state.update { it.copy(phase = PondingPhase.TRACKING, reading = null, wet = null, saved = false, message = "Pour a mug of water now and hold the phone still.") }
    }

    fun stop() {
        tracker = null
        _state.update { it.copy(phase = PondingPhase.DONE) }
    }

    fun restart() {
        tracker = null
        _state.update { PondingUiState(room = it.room, location = it.location) }
    }

    fun save() {
        val s = _state.value
        val r = s.reading ?: return
        val ponds = r.verdict == PondingVerdict.PONDS_AWAY
        viewModelScope.launch {
            evidence.append(
                EvidenceDraft(
                    room = s.room,
                    location = s.location,
                    kind = TestKind.PONDING,
                    measurement = Measurement(if (ponds) 1.0 else 0.0, "ponds"),
                    method = "camera, wet-area tracking against a dry-floor frame, ${r.frames} frames",
                    calibration = "dry floor reference frame",
                    measurementConfidence = r.measurementConfidence,
                    defectConfidence = if (ponds) 0.85 else 0.1,
                ),
            )
            _state.update { it.copy(saved = true) }
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer { PondingViewModel(container.evidence) }
        }
    }
}
