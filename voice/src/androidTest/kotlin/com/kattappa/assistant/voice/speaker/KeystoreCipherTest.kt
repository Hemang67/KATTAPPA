package com.kattappa.assistant.voice.speaker

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The Android Keystore cannot be faked on the JVM, so the real cipher and the encrypted print store are checked here. */
@RunWith(AndroidJUnit4::class)
class KeystoreCipherTest {
    private val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "print-test").apply { mkdirs() }

    @Test fun roundTrips() {
        val cipher = keystoreCipher("kattappa_test_a")
        val plain = ByteArray(300) { it.toByte() }
        val blob = cipher.encrypt(plain)
        assertFalse(blob.contentEquals(plain))
        assertArrayEquals(plain, cipher.decrypt(blob))
    }

    @Test fun aDifferentKeyFailsClosed() {
        val blob = keystoreCipher("kattappa_test_b").encrypt(ByteArray(64) { 7 })
        assertNull(keystoreCipher("kattappa_test_c").decrypt(blob))
    }

    @Test fun aTamperedBlobFailsClosed() {
        val cipher = keystoreCipher("kattappa_test_d")
        val blob = cipher.encrypt(ByteArray(64) { 7 })
        blob[blob.size - 1] = (blob[blob.size - 1].toInt() xor 1).toByte()
        assertNull(cipher.decrypt(blob))
    }

    @Test fun theEncryptedPrintStoreRoundTripsWithTheRealKeystore() {
        val store = EncryptedVoicePrintStore(File(dir, "voice.print"), keystoreCipher("kattappa_test_e"))
        store.delete()
        store.save(VoicePrint(FloatArray(192) { it / 192f }))
        assertTrue(store.exists())
        assertNotNull(store.load())
        assertArrayEquals(FloatArray(192) { it / 192f }, store.load()!!.values, 0f)
        store.delete()
        assertFalse(store.exists())
    }
}
