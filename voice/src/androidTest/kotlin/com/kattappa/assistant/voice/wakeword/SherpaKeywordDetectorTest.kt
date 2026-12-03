package com.kattappa.assistant.voice.wakeword

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kattappa.assistant.domain.feature.WakeWordSensitivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Runs the real native keyword spotter on the emulator against recordings made with speech synthesis.
 * The model is not part of the repo (its weights have no stated licence): before running, push the five model
 * files to /sdcard/Android/data/com.kattappa.assistant.voice.test/files/kws (docs/phase5a-device-check.md).
 * The test is skipped, not failed, when the model is absent.
 */
@RunWith(AndroidJUnit4::class)
class SherpaKeywordDetectorTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    // Created by the test app itself, so the directory belongs to it; files pushed with adb into it stay readable.
    private val modelDir: File = File(instrumentation.context.getExternalFilesDir(null), "kws").apply { mkdirs() }
    private val phrases = listOf("HEY KATTAPPA", "KATTAPPA")
    private val ROOM_NOISE = 0.0003f

    private fun samples(asset: String): FloatArray {
        val bytes = instrumentation.context.assets.open("wakeword/$asset").use { it.readBytes() }
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos = 12 // after "RIFF<size>WAVE"; then a list of chunks (the speech synthesiser writes an 18-byte fmt chunk)
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = buffer.getInt(pos + 4)
            if (id == "data") {
                val data = ByteBuffer.wrap(bytes, pos + 8, minOf(size, bytes.size - pos - 8)).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                return FloatArray(data.remaining()) { data.get(it) / 32768f }
            }
            pos += 8 + size + (size and 1)
        }
        error("no data chunk in $asset")
    }

    /**
     * What a 16-bit microphone would deliver for a faint voice: a second and a half of room noise before it (a real
     * microphone is never perfectly silent, and the listener has always heard the room before anyone speaks).
     */
    private fun farAway(voice: FloatArray, level: Float): FloatArray {
        val random = java.util.Random(1)
        val lead = 24_000
        return FloatArray(lead + voice.size + 16_000) { i ->
            val speech = if (i >= lead && i - lead < voice.size) voice[i - lead] * level else 0f
            Math.round((speech + random.nextGaussian().toFloat() * ROOM_NOISE) * 32768f).coerceIn(-32768, 32767) / 32768f
        }
    }

    /** Feeds the recording in 100 ms chunks like the microphone will, then 1 s of silence; returns every detection. */
    private fun run(asset: String, sensitivity: WakeWordSensitivity = WakeWordSensitivity.High, level: Float = 1f): List<String> {
        assumeTrue("model not pushed to $modelDir", WakeWordModelFiles.downloaded.all { File(modelDir, it).isFile })
        val detector = SherpaKeywordDetectorFactory().create(modelDir, phrases, sensitivity, emptyMap()).getOrThrow()
        val found = mutableListOf<String>()
        detector.use { d ->
            // [level] below 1 plays a far-away voice in a quiet room; the listener's automatic gain is applied as on the phone.
            val audio = if (level < 1f) farAway(samples(asset), level) else samples(asset) + FloatArray(16_000)
            val boost = if (level < 1f) QuietSpeechBoost() else null
            var i = 0
            while (i < audio.size) {
                val end = minOf(i + 1_600, audio.size)
                val chunk = audio.copyOfRange(i, end)
                d.accept(boost?.apply(chunk) ?: chunk, 16_000)?.let { found += it }
                i = end
            }
        }
        return found
    }

    // The model hears a made-up word differently from each listener, so the recordings are of two different synthetic
    // voices saying "Hey Katappa" / "Katappa": each must be found under the phrase's registered spellings.
    @Test fun detects_heyKattappa_zira() = assertDetects("hey_katappa.wav", "HEY KATTAPPA")
    @Test fun detects_heyKattappa_david() = assertDetects("david_hey_katappa.wav", "HEY KATTAPPA")
    @Test fun detects_kattappa_zira() = assertDetects("katappa.wav", "KATTAPPA")
    @Test fun detects_kattappa_david() = assertDetects("david_katappa.wav", "KATTAPPA")

    private fun assertDetects(asset: String, phrase: String) {
        val found = run(asset)
        assertTrue("$asset: expected $phrase, got $found", phrase in found)
    }

    @Test fun detects_atEverySensitivity() {
        for (level in WakeWordSensitivity.entries) {
            assertTrue("$level", run("hey_katappa.wav", level).isNotEmpty())
        }
    }

    @Test fun doesNotFire_onAnotherSentence_atAnySensitivity() {
        for (level in WakeWordSensitivity.entries) assertEquals("$level", emptyList<String>(), run("other_sentence.wav", level))
    }

    @Test fun aQuietVoice_isStillDetected_throughTheAutomaticGain() {
        for ((asset, phrase) in listOf("hey_katappa.wav" to "HEY KATTAPPA", "david_hey_katappa.wav" to "HEY KATTAPPA", "katappa.wav" to "KATTAPPA", "david_katappa.wav" to "KATTAPPA")) {
            assertTrue(asset, run(asset, level = 0.05f).contains(phrase))
        }
    }

    @Test fun theAutomaticGain_doesNotMakeAnotherSentenceFire() {
        for (sensitivity in WakeWordSensitivity.entries) for (level in listOf(0.05f, 0.02f)) {
            assertEquals("$sensitivity $level", emptyList<String>(), run("other_sentence.wav", sensitivity, level))
        }
    }

    @Test fun doesNotFire_onSilence() {
        assumeTrue(WakeWordModelFiles.downloaded.all { File(modelDir, it).isFile })
        SherpaKeywordDetectorFactory().create(modelDir, phrases, WakeWordSensitivity.High, emptyMap()).getOrThrow().use { d ->
            repeat(30) { assertNull(d.accept(FloatArray(1_600), 16_000)) }
        }
    }

    @Test fun anIncompleteModel_isAReadableFailure_notACrash() {
        val empty = File(instrumentation.targetContext.cacheDir, "empty-kws").apply { mkdirs() }
        val result = SherpaKeywordDetectorFactory().create(empty, phrases, WakeWordSensitivity.Medium, emptyMap())
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("incomplete"))
    }

    // "Teach it my pronunciation": the same model files, run as an ordinary recogniser, write down what they hear; that
    // spelling then makes the detector fire on the recording even when no built-in spelling would.
    @Test fun whatTheModelHears_isAUsableSpelling_thatTheDetectorThenFindsInTheSameRecording() {
        assumeTrue("model not pushed to $modelDir", WakeWordModelFiles.downloaded.all { File(modelDir, it).isFile })
        val encoder = PhraseEncoder.load(modelDir)
        val transcriber = SherpaTranscriberFactory { modelDir }.create().getOrThrow()
        val heard = transcriber.use { it.transcribe(samples("david_hey_katappa.wav"), 16_000) }
        assertTrue("the model heard nothing", heard.isNotBlank())
        val spelling = PronunciationRules.spellingFrom(heard, "HEY KATTAPPA", encoder::canSpell)
        assertTrue("'$heard' was not usable as a spelling", spelling != null)
        val detector = SherpaKeywordDetectorFactory()
            .create(modelDir, listOf("HEY KATTAPPA"), WakeWordSensitivity.Medium, mapOf("HEY KATTAPPA" to listOf(spelling!!)))
            .getOrThrow()
        val audio = samples("david_hey_katappa.wav") + FloatArray(16_000)
        val found = mutableListOf<String>()
        detector.use { d ->
            var i = 0
            while (i < audio.size) {
                val end = minOf(i + 1_600, audio.size)
                d.accept(audio.copyOfRange(i, end), 16_000)?.let { found += it }
                i = end
            }
        }
        assertTrue("heard '$heard' -> '$spelling', detector found $found", "HEY KATTAPPA" in found)
    }
}
