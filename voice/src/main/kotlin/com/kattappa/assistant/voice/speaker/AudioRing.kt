package com.kattappa.assistant.voice.speaker

/**
 * The last few seconds of audio, in memory only, so a wake-word detection can be checked against the owner's voice.
 * It never holds more than [capacity] samples and is never written anywhere. Used from the listener's loop only.
 */
class AudioRing(private val capacity: Int) {
    private val data = FloatArray(capacity)
    private var next = 0
    private var held = 0

    fun append(chunk: FloatArray) {
        // A chunk longer than the ring only leaves its tail.
        val start = if (chunk.size > capacity) chunk.size - capacity else 0
        for (i in start until chunk.size) {
            data[next] = chunk[i]
            next = (next + 1) % capacity
        }
        held = minOf(capacity, held + (chunk.size - start))
    }

    /** The newest [n] samples (fewer when fewer are held), oldest first. */
    fun last(n: Int): FloatArray {
        val count = minOf(maxOf(n, 0), held)
        return FloatArray(count) { i -> data[(next - count + i + capacity * 2) % capacity] }
    }

    fun clear() {
        data.fill(0f)
        next = 0
        held = 0
    }
}
