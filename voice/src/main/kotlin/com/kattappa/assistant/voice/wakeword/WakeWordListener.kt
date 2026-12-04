package com.kattappa.assistant.voice.wakeword

import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

enum class PauseReason { Conversation, Call, Silenced, NoPermission, NoModel, DetectorError }

sealed interface ListenerState {
    data object Stopped : ListenerState
    data object Listening : ListenerState
    data class Paused(val reason: PauseReason) : ListenerState
}

data class WakeWordStats(
    val detections: Int = 0,
    val lastDetectionMillis: Long? = null,
)

/**
 * Listens for the wake phrases. The microphone is held only while it is actually listening: any pause (a
 * conversation, a call, another app recording, a missing permission or model) releases it, and the listener
 * retries on its own where the cause can go away by itself.
 *
 * Audio never leaves this class: each chunk is read, handed to the detector and dropped. A detection is ignored
 * while paused, and for [COOLDOWN_MILLIS] after the previous one, so a TV or an echo cannot trigger it in a loop.
 */
class WakeWordListener(
    private val sourceFactory: () -> AudioSource,
    private val detectorFactory: KeywordDetectorFactory,
    private val modelDir: () -> File,
    private val phrases: () -> List<String>,
    private val sensitivity: () -> WakeWordSensitivity,
    private val callGuard: () -> Boolean,
    private val clock: () -> Long,
    private val onDetected: (String) -> Unit,
    private val modelPresent: () -> Boolean = { true },
    /** The owner's own pronunciations, by phrase; a change rebuilds the detector. */
    private val learned: () -> Map<String, List<String>> = { emptyMap() },
    /** Where the blocking microphone read runs (an IO dispatcher in the app, nothing special in tests). */
    private val readContext: CoroutineContext = EmptyCoroutineContext,
    /** Extra wait after each chunk; zero for a real microphone (its read already takes 100 ms), set in tests. */
    private val chunkDelayMillis: Long = 0,
    private val retryMillis: Long = RETRY_MILLIS,
    /** Keeps the detector idle in a quiet room (null: it hears every chunk). */
    private val gate: SpeechGate? = null,
) : PausableListener {
    private val mutableState = MutableStateFlow<ListenerState>(ListenerState.Stopped)
    override val state: StateFlow<ListenerState> = mutableState.asStateFlow()

    private val mutableStats = MutableStateFlow(WakeWordStats())
    val stats: StateFlow<WakeWordStats> = mutableStats.asStateFlow()

    @Volatile private var conversationPause = false
    @Volatile private var retryDetector = false
    private val wake = Channel<Unit>(Channel.CONFLATED)

    private var source: AudioSource? = null
    private val boost = QuietSpeechBoost()
    private var detector: KeywordDetector? = null
    private var detectorKey: Triple<List<String>, WakeWordSensitivity, Map<String, List<String>>>? = null
    private var failedKey: Triple<List<String>, WakeWordSensitivity, Map<String, List<String>>>? = null
    @Volatile private var lastDetection: Long? = null

    /** A conversation (or anything else that needs the microphone) takes over. Safe from any thread. */
    override fun pause() {
        conversationPause = true
        wake.trySend(Unit)
    }

    /** The microphone is free again. Also gives a failed detector one more try. */
    override fun resume() {
        conversationPause = false
        retryDetector = true
        wake.trySend(Unit)
    }

    /** Runs until cancelled; releases the microphone and the detector on the way out. */
    suspend fun run() {
        val buffer = ShortArray(WakeWordAudio.CHUNK_SAMPLES)
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                if (conversationPause) {
                    park(ListenerState.Paused(PauseReason.Conversation), IDLE_MILLIS)
                    continue
                }
                if (!modelPresent()) {
                    park(ListenerState.Paused(PauseReason.NoModel), retryMillis)
                    continue
                }
                if (callGuard()) {
                    park(ListenerState.Paused(PauseReason.Call), retryMillis)
                    continue
                }
                val active = ensureDetector()
                if (active == null) {
                    park(ListenerState.Paused(PauseReason.DetectorError), IDLE_MILLIS)
                    continue
                }
                val mic = ensureSource()
                if (mic == null) {
                    park(ListenerState.Paused(PauseReason.NoPermission), retryMillis)
                    continue
                }
                if (mic.silenced) {
                    park(ListenerState.Paused(PauseReason.Silenced), retryMillis)
                    continue
                }
                mutableState.value = ListenerState.Listening

                val read = withContext(readContext) { mic.read(buffer) }
                if (chunkDelayMillis > 0) delay(chunkDelayMillis)
                if (read < 0) {
                    // The recorder died under us (Android took the microphone away): start again from scratch.
                    park(ListenerState.Paused(PauseReason.Silenced), retryMillis)
                    continue
                }
                if (read == 0) continue
                // Anything that happened while the chunk was being read wins: the audio is simply dropped.
                if (conversationPause || callGuard() || mic.silenced) continue

                val raw = FloatArray(read) { buffer[it] / PCM_SCALE }
                val louder = boost.apply(raw)
                val chunks = gate?.offer(raw, louder) ?: listOf(louder)
                for (chunk in chunks) {
                    val heard = active.accept(chunk, WakeWordAudio.SAMPLE_RATE)
                    if (heard != null && !conversationPause) {
                        register(heard)
                        break
                    }
                }
            }
        } finally {
            releaseSource()
            closeDetector()
            mutableState.value = ListenerState.Stopped
        }
    }

    private fun inCooldown(): Boolean {
        val previous = lastDetection
        return previous != null && clock() - previous < COOLDOWN_MILLIS
    }

    private fun register(phrase: String) {
        if (inCooldown()) return
        val now = clock()
        lastDetection = now
        mutableStats.update { it.copy(detections = it.detections + 1, lastDetectionMillis = now) }
        onDetected(phrase)
    }

    /** Gives the microphone back, shows [state], and waits for [millis] or until pause/resume is called. */
    private suspend fun park(state: ListenerState, millis: Long) {
        releaseSource()
        boost.reset()
        gate?.reset()
        mutableState.value = state
        withTimeoutOrNull(millis) { wake.receive() }
    }

    /** The detector for the current phrases and sensitivity; null when it cannot be built (and not worth retrying yet). */
    private fun ensureDetector(): KeywordDetector? {
        val key = Triple(phrases(), sensitivity(), learned())
        val current = detector
        if (current != null && detectorKey == key) {
            retryDetector = false
            return current
        }
        closeDetector()
        if (failedKey == key && !retryDetector) return null
        retryDetector = false
        val built = detectorFactory.create(modelDir(), key.first, key.second, key.third)
        val created = built.getOrNull()
        if (created == null) {
            failedKey = key
            return null
        }
        failedKey = null
        detector = created
        detectorKey = key
        return created
    }

    private fun ensureSource(): AudioSource? {
        source?.let { return it }
        val fresh = sourceFactory()
        if (!fresh.start()) {
            fresh.close()
            return null
        }
        source = fresh
        return fresh
    }

    private fun releaseSource() {
        source?.close()
        source = null
    }

    private fun closeDetector() {
        detector?.close()
        detector = null
        detectorKey = null
    }

    companion object {
        const val COOLDOWN_MILLIS = 3_000L
        const val RETRY_MILLIS = 3_000L
        private const val IDLE_MILLIS = 1_000L
        private const val PCM_SCALE = 32768f
    }
}
