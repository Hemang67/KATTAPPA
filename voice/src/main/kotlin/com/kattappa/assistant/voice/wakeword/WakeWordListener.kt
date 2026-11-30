package com.kattappa.assistant.voice.wakeword

import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import com.kattappa.assistant.voice.speaker.AudioRing
import com.kattappa.assistant.voice.speaker.DetectionVerifier
import com.kattappa.assistant.voice.speaker.VerifyResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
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
import java.util.concurrent.atomic.AtomicInteger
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
    /** Detections the voice check turned away ("Only my voice"). */
    val rejected: Int = 0,
    /** Voice checks that failed or ran out of time (the detection was ignored). */
    val verifyErrors: Int = 0,
    /** The similarity of the last check, a number only. */
    val lastScore: Float? = null,
)

/**
 * Listens for the wake phrases. The microphone is held only while it is actually listening: any pause (a
 * conversation, a call, another app recording, a missing permission or model) releases it, and the listener
 * retries on its own where the cause can go away by itself.
 *
 * Audio never leaves this class: each chunk is read, handed to the detector and dropped. A detection is ignored
 * while paused, and for [COOLDOWN_MILLIS] after the previous one, so a TV or an echo cannot trigger it in a loop.
 *
 * With a [verifier] ("Only my voice") the listener also keeps the last few seconds of audio in memory, and a
 * detection counts only if the verifier accepts that audio; the check runs beside the read loop, a rejected or
 * failed one fires nothing and does not start the cooldown, and a result that arrives after a pause, a stop or a
 * change of verifier is dropped. Without a verifier nothing extra is allocated or kept.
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
    /** The voice check, or null for "anyone" (re-read every loop, so switching it on or off takes effect at once). */
    private val verifier: () -> DetectionVerifier? = { null },
    private val verifyTimeoutMillis: Long = VERIFY_TIMEOUT_MILLIS,
    /** How much audio is kept while a verifier is active (about 3 s at 16 kHz). */
    private val ringSamples: Int = 48_000,
    /** How much of the end of it is checked (about 2 s). */
    private val verifyWindowSamples: Int = 32_000,
    private val verifyContext: CoroutineContext = EmptyCoroutineContext,
) : PausableListener {
    private val mutableState = MutableStateFlow<ListenerState>(ListenerState.Stopped)
    override val state: StateFlow<ListenerState> = mutableState.asStateFlow()

    private val mutableStats = MutableStateFlow(WakeWordStats())
    val stats: StateFlow<WakeWordStats> = mutableStats.asStateFlow()

    @Volatile private var conversationPause = false
    @Volatile private var retryDetector = false
    private val wake = Channel<Unit>(Channel.CONFLATED)

    private var source: AudioSource? = null
    private var detector: KeywordDetector? = null
    private var detectorKey: Triple<List<String>, WakeWordSensitivity, Map<String, List<String>>>? = null
    private var failedKey: Triple<List<String>, WakeWordSensitivity, Map<String, List<String>>>? = null
    @Volatile private var lastDetection: Long? = null

    // The voice check: the verifier in use, the audio kept for it, and which "moment" a running check belongs to.
    private var activeVerifier: DetectionVerifier? = null
    private var ring: AudioRing? = null
    private var verifying: Job? = null
    private var checkScope: CoroutineScope? = null
    private val epoch = AtomicInteger()

    /** How many times the ring buffer was allocated: zero for as long as no verifier has been active. */
    @Volatile internal var ringAllocations = 0
        private set

    /** A conversation (or anything else that needs the microphone) takes over. Safe from any thread. */
    override fun pause() {
        conversationPause = true
        epoch.incrementAndGet() // a check that is still running belongs to a moment that is over
        wake.trySend(Unit)
    }

    /** The microphone is free again. Also gives a failed detector one more try. */
    override fun resume() {
        conversationPause = false
        retryDetector = true
        wake.trySend(Unit)
    }

    /** Runs until cancelled; releases the microphone and the detector on the way out. */
    suspend fun run() = coroutineScope {
        checkScope = this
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

                syncVerifier()
                val samples = FloatArray(read) { buffer[it] / PCM_SCALE }
                ring?.append(samples)
                val heard = active.accept(samples, WakeWordAudio.SAMPLE_RATE)
                if (heard != null && !conversationPause) onKeyword(heard)
            }
        } finally {
            epoch.incrementAndGet()
            ring = null
            activeVerifier = null
            checkScope = null
            releaseSource()
            closeDetector()
            mutableState.value = ListenerState.Stopped
        }
    }

    /** The detector heard a phrase: anyone is accepted when there is no voice check, otherwise the owner's voice must match. */
    private fun onKeyword(phrase: String) {
        val v = activeVerifier
        val audio = ring
        if (v == null || audio == null) {
            register(phrase)
            return
        }
        if (inCooldown() || verifying?.isActive == true) return
        val window = audio.last(verifyWindowSamples)
        val moment = epoch.get()
        verifying = checkScope?.launch(verifyContext) {
            val started = clock()
            val result = try {
                withTimeoutOrNull(verifyTimeoutMillis) { v.verify(window) } ?: VerifyResult.Error
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                VerifyResult.Error
            }
            // The microphone was handed over, the wake word stopped or the verifier changed meanwhile: that moment is over.
            if (epoch.get() != moment || conversationPause) return@launch
            // A blocking call cannot be interrupted by the timeout, so what it took is measured: late means ignored.
            val checked = if (result !is VerifyResult.Error && clock() - started > verifyTimeoutMillis) VerifyResult.Error else result
            when (checked) {
                is VerifyResult.Accepted -> {
                    mutableStats.update { it.copy(lastScore = checked.score) }
                    register(phrase)
                }
                is VerifyResult.Rejected -> mutableStats.update { it.copy(rejected = it.rejected + 1, lastScore = checked.score) }
                VerifyResult.Error -> mutableStats.update { it.copy(verifyErrors = it.verifyErrors + 1) }
            }
        }
    }

    /** Follows the verifier: a new one gets a fresh window and drops any check belonging to the old one; none frees the ring. */
    private fun syncVerifier() {
        val current = verifier()
        if (current === activeVerifier) return
        activeVerifier = current
        epoch.incrementAndGet()
        verifying?.cancel()
        ring = if (current == null) null else AudioRing(ringSamples).also { ringAllocations++ }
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
        epoch.incrementAndGet()
        ring?.clear()
        releaseSource()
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
        const val VERIFY_TIMEOUT_MILLIS = 1_000L
        private const val IDLE_MILLIS = 1_000L
        private const val PCM_SCALE = 32768f
    }
}
