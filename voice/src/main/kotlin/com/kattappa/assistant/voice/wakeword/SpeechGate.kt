package com.kattappa.assistant.voice.wakeword

import kotlin.math.sqrt

/**
 * Keeps the wake word's detector (the expensive part of listening all day) idle while the room is quiet. It learns how
 * loud the room is, opens when something clearly louder starts, and stays open for a while after it so a pause inside a
 * phrase is not cut. When it opens it first hands over the last moments before, so the start of a word is never lost.
 * A steady noise (a fan, a television) is learned as the room, so it does not hold the gate open for ever.
 */
class SpeechGate {
    private var room = -1f
    private var open = 0
    private val lead = ArrayDeque<FloatArray>()

    /** Forgets the room and the lead-in (a new microphone session). */
    fun reset() {
        room = -1f
        open = 0
        lead.clear()
    }

    /**
     * Decides on the loudness of [raw] and returns the chunks the detector should hear now: none while the gate is
     * closed, the lead-in plus [heard] as it opens, then [heard] alone while it stays open. [heard] is what is handed on
     * (it may be a turned-up copy of [raw]); the decision is always made on [raw].
     */
    fun offer(raw: FloatArray, heard: FloatArray): List<FloatArray> {
        if (raw.isEmpty()) return emptyList()
        var sum = 0.0
        for (s in raw) sum += s * s
        val level = sqrt(sum / raw.size).toFloat()
        val wasQuiet = room < 0f
        if (wasQuiet) room = level
        val loud = !wasQuiet && level > room * OPEN_RATIO + OPEN_MARGIN
        // The room is whatever it settles at: it falls quickly, creeps up in quiet and creeps up faster in a steady noise,
        // so a fan is learned within seconds while a few words barely move it (and it falls back as soon as they stop).
        room = if (level < room) room + (level - room) * 0.5f else room + (level - room) * (if (loud) LOUD_RISE_PER_CHUNK else RISE_PER_CHUNK)
        if (loud) {
            val opening = open == 0
            open = HANGOVER_CHUNKS
            if (opening) {
                val out = ArrayList<FloatArray>(lead.size + 1)
                out.addAll(lead)
                out.add(heard)
                lead.clear()
                return out
            }
            return listOf(heard)
        }
        if (open > 0) {
            open--
            return listOf(heard)
        }
        lead.addLast(heard)
        while (lead.size > PRE_ROLL_CHUNKS) lead.removeFirst()
        return emptyList()
    }

    companion object {
        /** About a second of lead-in (100 ms chunks): the detector keeps some context from before the words. */
        const val PRE_ROLL_CHUNKS = 10

        /** About a second and a half after the last loud chunk. */
        const val HANGOVER_CHUNKS = 15

        private const val OPEN_RATIO = 2f
        private const val OPEN_MARGIN = 0.0002f
        private const val RISE_PER_CHUNK = 0.02f
        private const val LOUD_RISE_PER_CHUNK = 0.03f
    }
}
