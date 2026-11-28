package com.kattappa.assistant.voice.wakeword

/** 16 kHz mono audio, the format the keyword model was trained on. */
object WakeWordAudio {
    const val SAMPLE_RATE = 16_000

    /** 100 ms of audio: small enough to react quickly, big enough to keep the per-chunk overhead low. */
    const val CHUNK_SAMPLES = 1_600
}

/**
 * A microphone the listener can open and give back. It is released whenever the listener is paused, so the
 * microphone is free for a conversation, a call or another app.
 */
interface AudioSource : AutoCloseable {
    /** Opens the microphone. False when it cannot be opened (no permission, or something else holds it). */
    fun start(): Boolean

    /** Blocks until [buffer] is filled; returns the number of samples read, or -1 when the source has stopped. */
    fun read(buffer: ShortArray): Int

    /** True once Android has silenced this recording because another app took the microphone. */
    val silenced: Boolean
}
