package com.kattappa.assistant.voice.wakeword

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.AudioRecordingConfiguration

/** The real microphone: an [AudioRecord] tuned for speech recognition. Nothing is recorded anywhere. */
class AndroidAudioSource(private val context: Context) : AudioSource {
    @Volatile private var record: AudioRecord? = null
    @Volatile private var callback: AudioManager.AudioRecordingCallback? = null

    @Volatile override var silenced: Boolean = false
        private set

    @Suppress("MissingPermission") // checked just below
    override fun start(): Boolean {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false
        val minimum = AudioRecord.getMinBufferSize(
            WakeWordAudio.SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minimum <= 0) return false
        val recorder = try {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(WakeWordAudio.SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                        .build(),
                )
                // Room for about a second, so a slow detector pass never makes the recorder drop audio.
                .setBufferSizeInBytes(maxOf(minimum, WakeWordAudio.SAMPLE_RATE * 2))
                .build()
        } catch (_: SecurityException) {
            return false
        } catch (_: IllegalArgumentException) {
            return false
        } catch (_: UnsupportedOperationException) {
            return false
        }
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return false
        }
        val watcher = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
                val mine = configs.firstOrNull { it.clientAudioSessionId == recorder.audioSessionId }
                silenced = mine?.isClientSilenced == true
            }
        }
        try {
            recorder.registerAudioRecordingCallback({ it.run() }, watcher)
            recorder.startRecording()
        } catch (_: IllegalStateException) {
            recorder.release()
            return false
        } catch (_: SecurityException) {
            recorder.release()
            return false
        }
        if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            recorder.unregisterAudioRecordingCallback(watcher)
            recorder.release()
            return false
        }
        callback = watcher
        record = recorder
        return true
    }

    override fun read(buffer: ShortArray): Int {
        val recorder = record ?: return -1
        return try {
            recorder.read(buffer, 0, buffer.size)
        } catch (_: IllegalStateException) {
            -1
        }
    }

    override fun close() {
        val recorder = record ?: return
        record = null
        try {
            callback?.let { recorder.unregisterAudioRecordingCallback(it) }
            callback = null
            recorder.stop()
        } catch (_: IllegalStateException) {
            // Already stopped: nothing to undo.
        } finally {
            recorder.release()
        }
    }
}
