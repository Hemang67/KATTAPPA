package com.kattappa.assistant.voice.speaker

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Runs the real speaker model on the emulator: voice "Zira" is enrolled from her recordings; her other recording must be
 * accepted and the other voice ("David") and a different sentence rejected. The model is not in the repo (it is
 * downloaded in the app): push it to /sdcard/Android/data/com.kattappa.assistant.voice.test/files/speaker first.
 * Skipped, not failed, when it is absent.
 */
@RunWith(AndroidJUnit4::class)
class SherpaSpeakerVerifierTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val modelFile = File(File(instrumentation.context.getExternalFilesDir(null), "speaker").apply { mkdirs() }, SpeakerModel.FILE)

    private fun samples(asset: String): FloatArray {
        val bytes = instrumentation.context.assets.open("wakeword/$asset").use { it.readBytes() }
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
        error("no data chunk in $asset")
    }

    private fun window(asset: String): FloatArray = VoiceEnrollerWindow.loudest(samples(asset))

    private fun embedder(): SpeakerEmbedder {
        assumeTrue("speaker model not pushed to $modelFile", modelFile.isFile)
        return SherpaSpeakerEmbedder.create(modelFile).getOrThrow()
    }

    private fun verifier(embedder: SpeakerEmbedder, strictness: Strictness = Strictness.Medium): EmbeddingVerifier {
        val print = VoicePrint(VoiceMatch.normalise(embedder.embed(window("hey_katappa.wav"), 16_000)!!))
        return EmbeddingVerifier(embedder, print) { strictness }
    }

    private fun score(v: DetectionVerifier, asset: String): Float = when (val r = runBlocking { v.verify(window(asset)) }) {
        is VerifyResult.Accepted -> r.score
        is VerifyResult.Rejected -> r.score
        VerifyResult.Error -> error("verification failed for $asset")
    }

    @Test fun theSameVoice_isAccepted() {
        verifier(embedder()).use { v ->
            val r = runBlocking { v.verify(window("katappa.wav")) }
            assertTrue("same voice, other phrase: $r (score ${score(v, "katappa.wav")})", r is VerifyResult.Accepted)
        }
    }

    @Test fun anotherVoice_isRejected_atMedium() {
        verifier(embedder()).use { v ->
            for (asset in listOf("david_hey_katappa.wav", "david_katappa.wav")) {
                val r = runBlocking { v.verify(window(asset)) }
                assertTrue("$asset should be rejected, got $r", r is VerifyResult.Rejected)
            }
        }
    }

    @Test fun theScoresSeparateTheVoices_withAClearGap() {
        verifier(embedder()).use { v ->
            val same = score(v, "katappa.wav")
            val other = maxOf(score(v, "david_hey_katappa.wav"), score(v, "david_katappa.wav"))
            assertTrue("same $same must beat other $other by a clear margin", same - other > 0.15f)
            android.util.Log.i("SpeakerTest", "same=$same other=$other")
        }
    }

    @Test fun theEmbeddingHasAStableLength() {
        val e = embedder()
        e.use {
            assertEquals(it.embed(window("hey_katappa.wav"), 16_000)!!.size, it.embed(window("david_katappa.wav"), 16_000)!!.size)
        }
    }

    @Test fun aClosedEmbedder_returnsNothing_notACrash() {
        val e = embedder()
        e.close()
        assertEquals(null, e.embed(window("hey_katappa.wav"), 16_000))
    }
}

/** The same "loudest 2 s" the enrolment uses, so the test hears what the app would. */
private object VoiceEnrollerWindow {
    fun loudest(x: FloatArray): FloatArray {
        val n = 2 * 16_000
        if (x.size <= n) return x
        val prefix = DoubleArray(x.size + 1)
        for (i in x.indices) prefix[i + 1] = prefix[i] + x[i] * x[i]
        var best = 0
        var energy = -1.0
        for (s in 0..x.size - n) {
            val e = prefix[s + n] - prefix[s]
            if (e > energy) { energy = e; best = s }
        }
        return x.copyOfRange(best, best + n)
    }
}
