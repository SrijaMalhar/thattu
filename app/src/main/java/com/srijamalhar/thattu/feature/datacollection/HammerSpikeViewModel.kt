package com.srijamalhar.thattu.feature.datacollection

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.srijamalhar.thattu.core.acoustic.HammerSpike
import com.srijamalhar.thattu.core.acoustic.TapFeatureExtractor
import com.srijamalhar.thattu.core.acoustic.TapFeatures
import com.srijamalhar.thattu.core.acoustic.TapWindower
import com.srijamalhar.thattu.core.dataset.TapLabel
import com.srijamalhar.thattu.di.AppContainer
import com.srijamalhar.thattu.platform.audio.MicSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HammerState(
    val label: TapLabel = TapLabel.SOLID,
    val listening: Boolean = false,
    val firing: Boolean = false,
    val result: HammerSpike.Result = HammerSpike.evaluate(emptyList(), emptyList()),
    val error: String? = null,
)

/**
 * Drives the Haptic Hammer spike: the vibration motor strikes the tile under a face-down phone, the
 * microphone hears the response, and every response heard while the motor is firing is filed under the
 * tile's known label. Only responses inside a firing window count, so a footstep cannot sneak in.
 */
class HammerSpikeViewModel(private val mic: MicSource, private val vibrator: Vibrator?) : ViewModel() {

    private val _state = MutableStateFlow(HammerState())
    val state: StateFlow<HammerState> = _state.asStateFlow()

    private val solid = ArrayList<TapFeatures>()
    private val hollow = ArrayList<TapFeatures>()
    private var listenJob: Job? = null
    @Volatile private var firingLabel: TapLabel? = null

    fun setLabel(label: TapLabel) = _state.update { it.copy(label = label) }

    /** The screen asks for RECORD_AUDIO before calling this. */
    @SuppressLint("MissingPermission")
    fun startListening() {
        if (listenJob != null) return
        val windower = TapWindower(mic.sampleRate)
        listenJob = viewModelScope.launch {
            _state.update { it.copy(listening = true, error = null) }
            try {
                mic.chunks().collect { chunk ->
                    for (w in windower.process(chunk)) {
                        val label = firingLabel ?: continue
                        val f = TapFeatureExtractor.extract(w.samples, mic.sampleRate, w.onsetIndex)
                        if (label == TapLabel.SOLID) solid += f else hollow += f
                        publish()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: e.javaClass.simpleName) }
            } finally {
                _state.update { it.copy(listening = false) }
                listenJob = null
            }
        }
    }

    /** Fires [PULSES] identical strikes, a little apart so each response can ring out. */
    fun fire() {
        if (_state.value.firing) return
        startListening()
        viewModelScope.launch {
            _state.update { it.copy(firing = true) }
            delay(400)
            firingLabel = _state.value.label
            repeat(PULSES) {
                strike()
                delay(GAP_MS)
            }
            delay(400)
            firingLabel = null
            _state.update { it.copy(firing = false) }
            publish()
        }
    }

    fun reset() {
        solid.clear()
        hollow.clear()
        publish()
    }

    private fun strike() {
        val v = vibrator ?: return
        // A predefined heavy click is the sharpest, most repeatable transient the motor offers.
        v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
    }

    private fun publish() = _state.update { it.copy(result = HammerSpike.evaluate(solid.toList(), hollow.toList())) }

    override fun onCleared() {
        listenJob?.cancel()
    }

    companion object {
        const val PULSES = 12
        const val GAP_MS = 650L

        fun factory(container: AppContainer) = viewModelFactory {
            initializer { HammerSpikeViewModel(container.mic, vibrator(container.context)) }
        }

        private fun vibrator(context: Context): Vibrator? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }?.takeIf { it.hasVibrator() }
    }
}
