package com.kattappa.assistant.voice.asr

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.speech.SttError
import com.kattappa.assistant.domain.speech.SttEvent
import com.kattappa.assistant.voice.wakeword.AudioSource
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random

/**
 * Runs the real recognition model through the real engine on the emulator, with spoken commands from two synthetic
 * voices played in as if they came from the microphone. The model is not part of the repo: push its four files to
 * /sdcard/Android/data/com.kattappa.assistant.voice.test/files/asr (the test creates the folder on its first run).
 * The tests are skipped, not failed, while the model is absent.
 */
@RunWith(AndroidJUnit4::class)
class OwnSpeechEngineDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val modelDir = File(instrumentation.context.getExternalFilesDir(null), "asr").apply { mkdirs() }

    private fun modelThere() = AsrModelFiles.downloaded.all { File(modelDir, it).isFile }

    private fun wav(read: () -> ByteArray): FloatArray {
        val bytes = read()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = buffer.getInt(pos + 4)
            if (id == "data") {
                val data = ByteBuffer.wrap(bytes, pos + 8, minOf(size, bytes.size - pos - 8)).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                return FloatArray(data.remaining()) { data.get(it) / 32768f }
            }
            pos += 8 + size + (size and 1)
        }
        error("no data chunk")
    }

    private fun asset(name: String) = wav { instrumentation.context.assets.open("commands/$name").use { it.readBytes() } }

    /** A microphone that plays [audio] once, then the quiet of the room for as long as it is asked. */
    private class PlayedSource(private val audio: FloatArray, private val roomNoise: Float, seed: Long = 1) : AudioSource {
        private var pos = 0
        private val random = Random(seed)
        override val silenced = false
        override fun start() = true
        override fun read(buffer: ShortArray): Int {
            for (i in buffer.indices) {
                val speech = if (pos < audio.size) audio[pos] else 0f
                pos++
                buffer[i] = Math.round((speech + random.nextGaussian().toFloat() * roomNoise) * 32768f).coerceIn(-32768, 32767).toShort()
            }
            return buffer.size
        }
        override fun close() = Unit
    }

    private fun engine(audio: FloatArray, level: Float = 1f, roomNoise: Float = 0.0003f): OwnSpeechEngine {
        // A lead of quiet before the words, as there is when someone starts speaking after the greeting.
        val lead = FloatArray(8_000)
        val played = lead + FloatArray(audio.size) { audio[it] * level }
        return OwnSpeechEngine(
            sourceFactory = { PlayedSource(played, roomNoise) },
            recognizerFactory = ::sherpaStreamingRecognizer,
            modelDir = { modelDir },
            modelInstalled = ::modelThere,
        )
    }

    private fun hear(audio: FloatArray, level: Float = 1f, roomNoise: Float = 0.0003f, engine: OwnSpeechEngine = engine(audio, level, roomNoise)): List<SttEvent> =
        runBlocking { engine.listen(AppLanguage.ENGLISH, false).toList() }

    private fun said(events: List<SttEvent>): String? = (events.lastOrNull() as? SttEvent.Final)?.alternatives?.single()

    private val phrases by lazy { instrumentation.context.assets.open("commands/phrases.txt").bufferedReader().readLines().filter { it.isNotBlank() } }

    private fun commandAccuracy(level: Float, roomNoise: Float): Int {
        var right = 0
        var total = 0
        for (voice in listOf("david", "zira")) for ((n, phrase) in phrases.withIndex()) {
            val got = said(hear(asset("${voice}_$n.wav"), level, roomNoise))
            total++
            if (got == phrase) right++
            Log.i("ASR", "level=$level voice=$voice \"$phrase\" -> \"$got\"")
        }
        Log.i("ASR", "SUMMARY level=$level noise=$roomNoise right=$right/$total")
        return right
    }

    @Test fun spokenCommands_areHeardWord_forWord() {
        assumeTrue("model not pushed to $modelDir", modelThere())
        val right = commandAccuracy(1f, 0.0003f)
        assertTrue("only $right of ${phrases.size * 2} commands were heard exactly", right >= phrases.size * 2 * 3 / 4)
    }

    @Test fun quietCommands_inARoom_areHeardAboutAsWell_becauseTheEngineTurnsThemUp() {
        assumeTrue("model not pushed to $modelDir", modelThere())
        val normal = commandAccuracy(1f, 0.0003f)
        val quiet = commandAccuracy(0.05f, 0.0003f)
        assertTrue("normal $normal, quiet $quiet", quiet >= normal - 3)
    }

    @Test fun aLongSentence_isRecognisedAccurately() {
        assumeTrue("model not pushed to $modelDir", modelThere())
        val file = File(modelDir, "model_test_0.wav")
        assumeTrue("test recording not pushed", file.isFile)
        val got = said(hear(wav { file.readBytes() })) ?: error("nothing heard")
        val expected = "after early nightfall the yellow lamps would light up here and there the squalid quarter of the brothels"
        val e = expected.split(" ")
        val g = got.split(" ")
        // Word error rate by edit distance.
        val d = Array(e.size + 1) { IntArray(g.size + 1) { 0 } }
        for (i in 0..e.size) d[i][0] = i
        for (j in 0..g.size) d[0][j] = j
        for (i in 1..e.size) for (j in 1..g.size) d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (e[i - 1] == g[j - 1]) 0 else 1)
        val wer = d[e.size][g.size].toFloat() / e.size
        Log.i("ASR", "LONG wer=$wer heard=\"$got\"")
        assertTrue("word error rate $wer: $got", wer <= 0.2f)
    }

    @Test fun silence_isNoSpeech_andTheMicrophoneIsHandedBack() {
        assumeTrue("model not pushed to $modelDir", modelThere())
        val events = hear(FloatArray(0))
        assertEquals(SttEvent.Error(SttError.NoSpeech), events.last())
    }

    @Test fun aSteadyNoise_neverHangsTheListener() {
        assumeTrue("model not pushed to $modelDir", modelThere())
        val random = Random(5)
        val noise = FloatArray(16_000 * 8) { random.nextGaussian().toFloat() * 0.02f }
        val events = hear(noise)
        assertTrue(events.last() is SttEvent.Final || events.last() is SttEvent.Error)
    }

    @Test fun theRecogniser_isFastEnoughToKeepUp() {
        assumeTrue("model not pushed to $modelDir", modelThere())
        val audio = asset("david_2.wav")
        val e = engine(audio)
        hear(audio, engine = e) // loads the model
        val started = System.nanoTime()
        hear(audio, engine = e)
        val millis = (System.nanoTime() - started) / 1_000_000
        val audioMillis = (8_000 + audio.size) * 1000L / 16_000
        Log.i("ASR", "SPEED took ${millis}ms for ${audioMillis}ms of audio plus the wait for the end")
        assertTrue("took $millis ms", millis < audioMillis * 3 + 6_000)
    }
}
