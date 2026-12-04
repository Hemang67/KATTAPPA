package com.kattappa.assistant.voice.asr

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.SttError
import com.kattappa.assistant.domain.speech.SttEvent
import com.kattappa.assistant.voice.wakeword.AudioSource
import com.kattappa.assistant.voice.wakeword.QuietSpeechBoost
import com.kattappa.assistant.voice.wakeword.WakeWordAudio
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.sqrt

/**
 * KATTAPPA's own command listener: it opens the microphone itself, turns a quiet voice up, and streams the audio
 * through an on-device recogniser, so the words appear as they are said and nothing depends on the phone's speech
 * service. English only. Audio is read, recognised and dropped; nothing is saved or sent anywhere.
 *
 * The loaded recogniser is kept between commands (loading takes a moment), and wiped clean before each one.
 */
class OwnSpeechEngine(
    private val sourceFactory: () -> AudioSource,
    private val recognizerFactory: (File) -> Result<StreamingRecognizer>,
    private val modelDir: () -> File,
    private val modelInstalled: () -> Boolean,
    /** Where the blocking microphone read runs. */
    private val readContext: CoroutineContext = EmptyCoroutineContext,
    /** Where the recognising runs (a background dispatcher in the app, so the screen never waits for it). */
    private val workContext: CoroutineContext = EmptyCoroutineContext,
    private val clock: () -> Long = System::currentTimeMillis,
) : SpeechToTextEngine {
    private val lock = Any()
    private var recognizer: StreamingRecognizer? = null
    private var lastUsed = 0L
    private var listening = 0

    override fun isAvailable(): Boolean = modelInstalled()

    override fun hasOnDeviceRecognizer(): Boolean = true

    override suspend fun availability(language: AppLanguage): SpeechAvailability =
        if (modelInstalled()) SpeechAvailability.InstalledOffline else SpeechAvailability.DownloadableOffline

    override fun requestOfflineDownload(language: AppLanguage) = Unit

    /** Lets go of the loaded recogniser (memory) unless it is listening right now; the next command loads it again. */
    fun release() = releaseIfIdle(0)

    /** Lets go of the loaded recogniser if nobody has used it for [maxIdleMillis] (and nothing is listening right now). */
    fun releaseIfIdle(maxIdleMillis: Long) {
        synchronized(lock) {
            if (recognizer != null && listening == 0 && clock() - lastUsed >= maxIdleMillis) {
                recognizer?.close()
                recognizer = null
            }
        }
    }

    private fun acquire(): StreamingRecognizer? = synchronized(lock) {
        (recognizer ?: recognizerFactory(modelDir()).getOrNull()?.also { recognizer = it })?.also {
            listening++
            lastUsed = clock()
        }
    }

    private fun finished() = synchronized(lock) {
        listening = (listening - 1).coerceAtLeast(0)
        lastUsed = clock()
    }

    override fun listen(language: AppLanguage, online: Boolean): Flow<SttEvent> = flow {
        if (!modelInstalled()) {
            emit(SttEvent.Error(SttError.ServiceMissing))
            return@flow
        }
        val rec = acquire()
        if (rec == null) {
            emit(SttEvent.Error(SttError.ServiceMissing))
            return@flow
        }
        val source = sourceFactory()
        try {
            if (!source.start()) {
                emit(SttEvent.Error(SttError.Busy))
                return@flow
            }
            rec.reset()
            emit(SttEvent.Ready)
            val boost = QuietSpeechBoost()
            val buffer = ShortArray(WakeWordAudio.CHUNK_SAMPLES)
            var last = ""
            var chunks = 0
            var unchanged = 0
            while (true) {
                val read = withContext(readContext) { source.read(buffer) }
                if (read < 0) {
                    emit(SttEvent.Error(SttError.Busy)) // Android took the microphone away
                    return@flow
                }
                if (read == 0) continue
                chunks++
                val raw = FloatArray(read) { buffer[it] / PCM_SCALE }
                emit(SttEvent.Level(levelOf(raw)))
                rec.accept(boost.apply(raw), WakeWordAudio.SAMPLE_RATE)

                val text = rec.text().trim()
                if (text != last) {
                    last = text
                    unchanged = 0
                    if (text.isNotEmpty()) emit(SttEvent.Partial(text.lowercase()))
                } else if (text.isNotEmpty()) {
                    unchanged++
                }

                val finished = when {
                    rec.isEndpoint() -> if (text.isNotEmpty()) true else { rec.reset(); last = ""; false }
                    text.isNotEmpty() && unchanged >= STALL_CHUNKS -> true
                    else -> false
                }
                if (finished) {
                    emit(SttEvent.Final(listOf(text.lowercase()), null))
                    return@flow
                }
                if (text.isEmpty() && chunks >= NO_SPEECH_CHUNKS) {
                    emit(SttEvent.Error(SttError.NoSpeech))
                    return@flow
                }
                if (chunks >= MAX_CHUNKS) {
                    emit(if (text.isNotEmpty()) SttEvent.Final(listOf(text.lowercase()), null) else SttEvent.Error(SttError.NoSpeech))
                    return@flow
                }
            }
        } finally {
            source.close()
            finished()
        }
    }.flowOn(workContext)

    private fun levelOf(samples: FloatArray): Float {
        var sum = 0.0
        for (s in samples) sum += s * s
        return (sqrt(sum / samples.size).toFloat() * LEVEL_GAIN).coerceIn(0f, 1f)
    }

    companion object {
        /** Chunks are 100 ms. Six seconds with no words at all is "I didn't hear anything". */
        const val NO_SPEECH_CHUNKS = 60

        /** A command that goes on for fifteen seconds is cut there, keeping what was heard. */
        const val MAX_CHUNKS = 150

        /** Words that have not changed for 1.8 s are finished (a noise can stop the recogniser seeing silence). */
        const val STALL_CHUNKS = 18

        /** A recogniser nobody has used for this long (five minutes) is let go of, to give the memory back. */
        const val IDLE_RELEASE_MILLIS = 5 * 60_000L

        private const val PCM_SCALE = 32768f
        private const val LEVEL_GAIN = 10f
    }
}
