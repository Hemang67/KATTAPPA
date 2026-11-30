package com.kattappa.assistant.voice.speaker

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import javax.crypto.spec.SecretKeySpec

class VoicePrintStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun cipher(seed: Int = 1) = AesGcmCipher { SecretKeySpec(ByteArray(32) { (it + seed).toByte() }, "AES") }
    private fun file(): File = File(tmp.root, "voice.print")
    private fun store(seed: Int = 1) = EncryptedVoicePrintStore(file(), cipher(seed))
    private val print = VoicePrint(FloatArray(192) { (it % 17) / 17f - 0.4f })

    @Test fun saveThenLoadRoundTrips() {
        store().save(print)
        assertThat(store().load()!!.values.toList()).isEqualTo(print.values.toList())
    }

    @Test fun fileDoesNotContainThePlainFloats() {
        store().save(print)
        val plain = ByteBuffer.allocate(print.values.size * 4).also { b -> print.values.forEach { b.putFloat(it) } }.array()
        val bytes = file().readBytes()
        val found = (0..bytes.size - 16).any { i -> (0 until 16).all { bytes[i + it] == plain[it] } }
        assertThat(found).isFalse()
    }

    @Test fun twoSavesUseDifferentNonces() {
        val s = store()
        s.save(print)
        val first = file().readBytes().copyOfRange(0, 12)
        s.save(print)
        val second = file().readBytes().copyOfRange(0, 12)
        assertThat(first).isNotEqualTo(second)
    }

    @Test fun truncatedFileLoadsNull() {
        store().save(print)
        file().writeBytes(file().readBytes().copyOf(40))
        assertThat(store().load()).isNull()
    }

    @Test fun flippedByteLoadsNull() {
        store().save(print)
        val b = file().readBytes()
        b[b.size / 2] = (b[b.size / 2].toInt() xor 0x01).toByte()
        file().writeBytes(b)
        assertThat(store().load()).isNull()
    }

    @Test fun fileFromAnotherKeyLoadsNull() {
        store(seed = 1).save(print)
        assertThat(store(seed = 2).load()).isNull()
    }

    @Test fun emptyFileLoadsNull() {
        file().writeBytes(ByteArray(0))
        assertThat(store().load()).isNull()
    }

    @Test fun garbageFileLoadsNull() {
        file().writeBytes(ByteArray(300) { it.toByte() })
        assertThat(store().load()).isNull()
    }

    @Test fun missingFileLoadsNull_andIsNotEnrolled() {
        assertThat(store().load()).isNull()
        assertThat(store().exists()).isFalse()
    }

    @Test fun existsMeansReadable_notJustPresent() {
        store().save(print)
        assertThat(store().exists()).isTrue()
        file().writeBytes(ByteArray(80) { 9 })
        assertThat(store().exists()).isFalse()
    }

    @Test fun deleteRemovesTheFile_andExistsIsFalse() {
        val s = store()
        s.save(print)
        s.delete()
        assertThat(file().exists()).isFalse()
        assertThat(s.exists()).isFalse()
    }

    @Test fun deleteWhenMissingIsFine() {
        store().delete()
        store().delete()
    }

    @Test fun saveReplacesAtomically_neverLeavingATempFile_andTheNewPrintWins() {
        val s = store()
        s.save(print)
        val other = VoicePrint(FloatArray(192) { 0.5f })
        s.save(other)
        assertThat(s.load()!!.values.toList()).isEqualTo(other.values.toList())
        assertThat(tmp.root.listFiles()!!.map { it.name }).containsExactly("voice.print")
    }

    @Test fun versionChangesOnSaveAndDelete_soTheServiceCanReact() {
        val s = store()
        val v0 = s.version.value
        s.save(print)
        val v1 = s.version.value
        assertThat(v1).isGreaterThan(v0)
        s.delete()
        assertThat(s.version.value).isGreaterThan(v1)
    }
}
