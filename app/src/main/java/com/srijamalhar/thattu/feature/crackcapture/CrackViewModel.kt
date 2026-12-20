package com.srijamalhar.thattu.feature.crackcapture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.evidence.EvidenceHash
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.vision.CrackCategory
import com.srijamalhar.thattu.core.vision.CrackMeasurement
import com.srijamalhar.thattu.core.vision.CrackMeter
import com.srijamalhar.thattu.core.vision.GrayImage
import com.srijamalhar.thattu.core.vision.Mask
import com.srijamalhar.thattu.core.vision.ScaleReference
import com.srijamalhar.thattu.data.repository.EvidenceDraft
import com.srijamalhar.thattu.data.repository.EvidenceRepository
import com.srijamalhar.thattu.di.AppContainer
import com.srijamalhar.thattu.ui.UiText
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CrackState(
    val room: String = "Living room",
    val location: String = "Wall",
    val captured: GrayImage? = null,
    /** Ends of the reference, in image pixels. */
    val refPoints: List<Pair<Float, Float>> = emptyList(),
    val refMm: String = "25",
    val mask: Mask? = null,
    val result: CrackMeasurement? = null,
    val busy: Boolean = false,
    val saved: Boolean = false,
    val message: UiText? = null,
)

class CrackViewModel(private val evidence: EvidenceRepository) : ViewModel() {

    private val _state = MutableStateFlow(CrackState())
    val state: StateFlow<CrackState> = _state.asStateFlow()
    private val latest = AtomicReference<GrayImage?>(null)

    /** Called on the camera thread for every frame; only the newest one is kept. */
    fun onFrame(frame: GrayImage) = latest.set(frame)

    fun capture() {
        val frame = latest.get() ?: return _state.update { it.copy(message = UiText.res(R.string.camera_no_frame)) }
        _state.update { CrackState(room = it.room, location = it.location, refMm = it.refMm, captured = frame) }
    }

    fun retake() = _state.update { CrackState(room = it.room, location = it.location, refMm = it.refMm) }

    fun setRoom(room: String) = _state.update { it.copy(room = room) }
    fun setLocation(location: String) = _state.update { it.copy(location = location) }
    fun setRefMm(text: String) = _state.update { it.copy(refMm = text, message = null) }

    /** Two taps mark the reference; a third starts again. */
    fun tapImage(x: Float, y: Float) = _state.update {
        val points = if (it.refPoints.size >= 2) listOf(x to y) else it.refPoints + (x to y)
        it.copy(refPoints = points, result = null, mask = null, saved = false)
    }

    fun measure() {
        val s = _state.value
        val image = s.captured ?: return
        val mm = s.refMm.toDoubleOrNull()
        if (s.refPoints.size < 2 || mm == null || mm <= 0) {
            return _state.update { it.copy(message = UiText.res(R.string.crack_tap_reference)) }
        }
        val (a, b) = s.refPoints
        val px = hypot((a.first - b.first).toDouble(), (a.second - b.second).toDouble())
        if (px < 10) return _state.update { it.copy(message = UiText.res(R.string.crack_reference_too_close)) }
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            val (mask, result) = withContext(Dispatchers.Default) {
                val crack = CrackMeter.segment(image)
                crack to crack?.let { CrackMeter.measure(it, ScaleReference.fromLength(px, mm)) }
            }
            _state.update {
                it.copy(
                    busy = false,
                    mask = mask,
                    result = result,
                    message = if (result == null) UiText.res(R.string.crack_not_found) else null,
                )
            }
        }
    }

    fun save() {
        val s = _state.value
        val result = s.result ?: return
        val image = s.captured ?: return
        val (a, b) = s.refPoints
        val px = hypot((a.first - b.first).toDouble(), (a.second - b.second).toDouble())
        viewModelScope.launch {
            evidence.append(
                EvidenceDraft(
                    room = s.room,
                    location = s.location,
                    kind = TestKind.CRACK,
                    measurement = Measurement(result.maxWidthMm, "mm"),
                    method = "camera photo, local-contrast crack segmentation, two-point reference",
                    calibration = "reference ${s.refMm} mm across ${px.toInt()} px",
                    measurementConfidence = result.measurementConfidence,
                    defectConfidence = when {
                        result.category.needsEngineer -> 0.9
                        result.category == CrackCategory.SLIGHT -> 0.6
                        result.category == CrackCategory.VERY_SLIGHT -> 0.4
                        else -> 0.2
                    },
                    mediaSha256 = listOf(EvidenceHash.sha256Hex(image.pixels)),
                ),
            )
            _state.update { it.copy(saved = true) }
        }
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                CrackViewModel(container.evidence).also { vm -> container.inspection.value?.let { vm.setRoom(it.room.recordName) } }
            }
        }
    }
}
