package com.srijamalhar.thattu.platform.audio

import android.Manifest
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.annotation.RequiresPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

/**
 * Raw microphone audio as float chunks. Recording runs only while the flow is collected,
 * so the microphone is off the moment a test screen stops listening.
 */
class MicSource(private val context: Context) {

    val sampleRate = 48_000

    /** Noise suppression and gain control blur a tap's ring, so prefer the unprocessed source. */
    val usesUnprocessedSource: Boolean
        get() = context.getSystemService(AudioManager::class.java)
            ?.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    fun chunks(chunkSize: Int = 1024): Flow<FloatArray> = flow {
        val source = if (usesUnprocessedSource) {
            MediaRecorder.AudioSource.UNPROCESSED
        } else {
            MediaRecorder.AudioSource.VOICE_RECOGNITION
        }
        val minBytes = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val record = AudioRecord(
            source,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_FLOAT,
            maxOf(minBytes, chunkSize * Float.SIZE_BYTES * 4),
        )
        check(record.state == AudioRecord.STATE_INITIALIZED) { "microphone could not be opened" }
        try {
            record.startRecording()
            while (currentCoroutineContext().isActive) {
                val buffer = FloatArray(chunkSize)
                val read = record.read(buffer, 0, chunkSize, AudioRecord.READ_BLOCKING)
                when {
                    read == chunkSize -> emit(buffer)
                    read > 0 -> emit(buffer.copyOf(read))
                    read < 0 -> break
                }
            }
        } finally {
            record.stop()
            record.release()
        }
    }.flowOn(Dispatchers.IO)
}
