package com.srijamalhar.thattu.feature.datacollection

import android.annotation.SuppressLint
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.srijamalhar.thattu.R
import com.srijamalhar.thattu.core.acoustic.TapDetector
import com.srijamalhar.thattu.core.dataset.DatasetProgress
import com.srijamalhar.thattu.core.dataset.RecordingInfo
import com.srijamalhar.thattu.core.dataset.TapLabel
import com.srijamalhar.thattu.data.dataset.DatasetStore
import com.srijamalhar.thattu.di.AppContainer
import com.srijamalhar.thattu.platform.audio.MicSource
import com.srijamalhar.thattu.ui.UiText
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecordTapsState(
    val label: TapLabel = TapLabel.SOLID,
    val floor: String = "vitrified",
    val room: String = "",
    val tile: String = "",
    val note: String = "",
    val recording: Boolean = false,
    val seconds: Int = 0,
    val taps: Int = 0,
    val recordings: List<RecordingInfo> = emptyList(),
    val progress: DatasetProgress = DatasetProgress(0, 0, emptySet()),
    val message: UiText? = null,
    /** True when the phone gives raw audio; noise suppression would blur the taps. */
    val unprocessedAudio: Boolean = false,
) {
    val canRecord: Boolean get() = room.isNotBlank() && tile.isNotBlank() && floor.isNotBlank()
}

/**
 * Records labelled taps for the tap model, following docs/data-collection.md: one tile per
 * recording, 5–10 taps, raw 48 kHz audio, saved as WAV under the label's folder.
 */
class RecordTapsViewModel(private val mic: MicSource, private val store: DatasetStore) : ViewModel() {

    private val _state = MutableStateFlow(RecordTapsState(unprocessedAudio = mic.usesUnprocessedSource))
    val state: StateFlow<RecordTapsState> = _state.asStateFlow()

    private var job: Job? = null
    private val chunks = ArrayList<FloatArray>()

    init {
        refresh()
    }

    fun setLabel(label: TapLabel) = _state.update { it.copy(label = label) }
    fun setFloor(text: String) = _state.update { it.copy(floor = text) }
    fun setRoom(text: String) = _state.update { it.copy(room = text) }
    fun setTile(text: String) = _state.update { it.copy(tile = text) }
    fun setNote(text: String) = _state.update { it.copy(note = text) }

    /** The screen asks for RECORD_AUDIO before calling this. */
    @SuppressLint("MissingPermission")
    fun start() {
        if (job != null || !_state.value.canRecord) return
        chunks.clear()
        val detector = TapDetector(mic.sampleRate)
        val limit = mic.sampleRate.toLong() * MAX_SECONDS
        job = viewModelScope.launch {
            _state.update { it.copy(recording = true, seconds = 0, taps = 0, message = null) }
            var samples = 0L
            var taps = 0
            try {
                mic.chunks().collect { chunk ->
                    chunks += chunk
                    samples += chunk.size
                    taps += detector.process(chunk).size
                    _state.update { it.copy(seconds = (samples / mic.sampleRate).toInt(), taps = taps) }
                    if (samples >= limit) throw StopRecording()
                }
            } catch (e: StopRecording) {
                // Reached the time limit: keep what was recorded.
                _state.update { it.copy(recording = false) }
                save()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(message = UiText.res(R.string.mic_unavailable, e.message ?: e.javaClass.simpleName)) }
            } finally {
                _state.update { it.copy(recording = false) }
                job = null
            }
        }
    }

    /** Stops and saves, unless too few taps were heard to be useful. */
    fun stopAndSave() {
        val running = job ?: return
        viewModelScope.launch {
            running.cancel()
            running.join()
            save()
        }
    }

    fun discard() {
        val running = job ?: return
        running.cancel()
        chunks.clear()
        _state.update { it.copy(taps = 0, seconds = 0, message = UiText.res(R.string.taps_discarded)) }
    }

    fun deleteLast() {
        val last = _state.value.recordings.lastOrNull() ?: return
        viewModelScope.launch {
            store.delete(last)
            _state.update { it.copy(message = UiText.res(R.string.taps_deleted, last.path)) }
            refresh()
        }
    }

    suspend fun export(): File = store.exportZip()

    private suspend fun save() {
        val s = _state.value
        if (s.taps < MIN_TAPS) {
            _state.update { it.copy(message = UiText.res(R.string.taps_too_few, s.taps, MIN_TAPS)) }
            chunks.clear()
            return
        }
        val audio = FloatArray(chunks.sumOf { it.size })
        var at = 0
        for (c in chunks) {
            c.copyInto(audio, at)
            at += c.size
        }
        chunks.clear()
        val info = RecordingInfo(s.label, s.floor, s.room, s.tile, LocalDate.now(), s.taps)
        val note = buildString {
            if (s.note.isNotBlank()) appendLine(s.note.trim())
            append("taps heard: ${s.taps}; audio source: ${if (s.unprocessedAudio) "unprocessed" else "voice recognition"}")
        }
        val saved = store.save(info, audio, mic.sampleRate, note)
        _state.update { it.copy(message = UiText.res(R.string.taps_saved, saved.path, s.taps), note = "") }
        refresh()
    }

    private fun refresh() {
        viewModelScope.launch {
            val all = store.list()
            _state.update { it.copy(recordings = all, progress = DatasetProgress.of(all)) }
        }
    }

    private class StopRecording : Exception()

    companion object {
        const val MIN_TAPS = 5
        const val MAX_SECONDS = 30

        fun factory(container: AppContainer) = viewModelFactory {
            initializer { RecordTapsViewModel(container.mic, container.dataset) }
        }
    }
}
