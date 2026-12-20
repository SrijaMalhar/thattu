package com.srijamalhar.thattu.feature.tiletest

import android.annotation.SuppressLint
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.acoustic.HollowScorer
import com.srijamalhar.thattu.core.acoustic.SolidReference
import com.srijamalhar.thattu.core.acoustic.TapReason
import com.srijamalhar.thattu.core.acoustic.TapAssessment
import com.srijamalhar.thattu.core.acoustic.TapFeatureExtractor
import com.srijamalhar.thattu.core.acoustic.TapFeatures
import com.srijamalhar.thattu.core.acoustic.TapVerdict
import com.srijamalhar.thattu.core.acoustic.TapWindow
import com.srijamalhar.thattu.core.acoustic.TapWindower
import com.srijamalhar.thattu.core.evidence.EvidenceHash
import com.srijamalhar.thattu.core.evidence.Measurement
import com.srijamalhar.thattu.core.evidence.TestKind
import com.srijamalhar.thattu.core.model.LinearTapModel
import com.srijamalhar.thattu.core.model.ModelScorer
import com.srijamalhar.thattu.data.repository.EvidenceDraft
import com.srijamalhar.thattu.data.repository.EvidenceRepository
import com.srijamalhar.thattu.di.AppContainer
import com.srijamalhar.thattu.platform.audio.MicSource
import com.srijamalhar.thattu.ui.UiText
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val TILE_LABELS = listOf("A", "B", "C").flatMap { row -> (1..3).map { "$row$it" } }

/** [reasons] are empty when the trained model scored the tap, since it has no calibration to compare against. */
data class TileResult(val assessment: TapAssessment, val features: TapFeatures, val reasons: List<TapReason> = emptyList())

data class TileTestState(
    val room: String = "Living room",
    val listening: Boolean = false,
    val calibrating: Boolean = false,
    val referenceTaps: Int = 0,
    val calibrated: Boolean = false,
    val selected: String = TILE_LABELS.first(),
    val results: Map<String, TileResult> = emptyMap(),
    val lastLabel: String? = null,
    val lastWave: FloatArray? = null,
    val lastOnset: Int = 0,
    val message: UiText? = null,
    /** True when a trained model scores the taps; false when the calibrated baseline does. */
    val usingModel: Boolean = false,
)

class TileTestViewModel(
    private val mic: MicSource,
    private val evidence: EvidenceRepository,
    model: LinearTapModel? = null,
    private val onInference: (Double) -> Unit = {},
) : ViewModel() {

    private val modelScorer = model?.let { ModelScorer(it) }
    private val _state = MutableStateFlow(TileTestState(usingModel = modelScorer != null))
    val state: StateFlow<TileTestState> = _state.asStateFlow()

    private var listenJob: Job? = null
    private val referenceTaps = mutableListOf<TapFeatures>()
    private var scorer: HollowScorer? = null

    /** The screen asks for RECORD_AUDIO before calling this. */
    @SuppressLint("MissingPermission")
    fun startListening() {
        if (listenJob != null) return
        val windower = TapWindower(mic.sampleRate)
        listenJob = viewModelScope.launch {
            _state.update { it.copy(listening = true, message = null) }
            try {
                mic.chunks().collect { chunk -> for (w in windower.process(chunk)) onTap(w) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = UiText.res(R.string.mic_unavailable, e.message ?: e.javaClass.simpleName)) }
            } finally {
                _state.update { it.copy(listening = false) }
                listenJob = null
            }
        }
    }

    fun stopListening() {
        listenJob?.cancel()
    }

    fun startCalibration() {
        referenceTaps.clear()
        scorer = null
        _state.update { it.copy(calibrating = true, calibrated = false, referenceTaps = 0, message = null) }
    }

    fun select(label: String) = _state.update { it.copy(selected = label) }

    fun setRoom(room: String) = _state.update { it.copy(room = room) }

    fun clearBoard() = _state.update { it.copy(results = emptyMap(), selected = TILE_LABELS.first(), lastLabel = null) }

    private suspend fun onTap(window: TapWindow) {
        val started = System.nanoTime()
        val features = withContext(Dispatchers.Default) {
            TapFeatureExtractor.extract(window.samples, mic.sampleRate, window.onsetIndex)
        }
        val current = _state.value

        if (current.calibrating) {
            referenceTaps += features
            if (referenceTaps.size >= SolidReference.MIN_TAPS) {
                scorer = HollowScorer(SolidReference(referenceTaps.toList()))
                _state.update { it.copy(calibrating = false, calibrated = true, referenceTaps = referenceTaps.size) }
            } else {
                _state.update { it.copy(referenceTaps = referenceTaps.size) }
            }
            return
        }

        val assessment = scorer?.assess(features) ?: modelScorer?.assess(features) ?: run {
            _state.update { it.copy(message = UiText.res(R.string.tile_calibrate_first)) }
            return
        }
        onInference((System.nanoTime() - started) / 1e6)
        val label = current.selected
        val reasons = scorer?.explain(features).orEmpty()
        val results = current.results + (label to TileResult(assessment, features, reasons))
        val retake = assessment.verdict == TapVerdict.RETAKE
        val next = if (retake) label else TILE_LABELS.firstOrNull { it !in results } ?: label
        _state.update {
            it.copy(
                results = results,
                selected = next,
                lastLabel = label,
                lastWave = window.samples,
                lastOnset = window.onsetIndex,
                message = if (retake) UiText.res(R.string.tile_retake_message, label) else null,
            )
        }
        if (!retake) {
            evidence.append(
                EvidenceDraft(
                    room = current.room,
                    location = "Tile $label",
                    kind = TestKind.TAP,
                    measurement = Measurement(assessment.hollowProbability, "p_hollow"),
                    method = "tap test, ${if (mic.usesUnprocessedSource) "unprocessed" else "voice"} microphone source",
                    calibration = if (scorer != null) "${referenceTaps.size} taps on a solid reference tile" else "trained tap model",
                    measurementConfidence = assessment.measurementConfidence,
                    defectConfidence = assessment.hollowProbability,
                    mediaSha256 = listOf(sha256(window.samples)),
                ),
            )
        }
    }

    override fun onCleared() {
        stopListening()
    }

    companion object {
        fun factory(container: AppContainer) = viewModelFactory {
            initializer {
                TileTestViewModel(container.mic, container.evidence, container.tapModel, container.perf::inference).also { vm -> container.inspection.value?.let { vm.setRoom(it.room.recordName) } }
            }
        }

        private fun sha256(samples: FloatArray): String {
            val bytes = ByteBuffer.allocate(samples.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            samples.forEach { bytes.putFloat(it) }
            return EvidenceHash.sha256Hex(bytes.array())
        }
    }
}
