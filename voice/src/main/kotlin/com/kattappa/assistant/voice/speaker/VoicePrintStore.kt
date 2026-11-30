package com.kattappa.assistant.voice.speaker

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The owner's enrolled voice: one unit-length embedding. Held in memory only while in use. */
class VoicePrint(val values: FloatArray)

/** Encrypts and decrypts the stored print. A blob that cannot be decrypted (any reason) yields null, never an exception. */
interface PrintCipher {
    /** nonce (12 bytes) followed by the ciphertext and its authentication tag. */
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(blob: ByteArray): ByteArray?
}

/** AES-GCM with a fresh random 12-byte nonce for every encryption. */
class AesGcmCipher(private val keyProvider: () -> SecretKey) : PrintCipher {
    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // The cipher picks the nonce itself: the Android Keystore refuses a nonce chosen by the caller.
        cipher.init(Cipher.ENCRYPT_MODE, keyProvider())
        val nonce = cipher.iv
        check(nonce.size == NONCE_BYTES) { "Unexpected nonce length" }
        return nonce + cipher.doFinal(plain)
    }

    override fun decrypt(blob: ByteArray): ByteArray? {
        if (blob.size < NONCE_BYTES + TAG_BITS / 8) return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keyProvider(), GCMParameterSpec(TAG_BITS, blob.copyOfRange(0, NONCE_BYTES)))
            cipher.doFinal(blob, NONCE_BYTES, blob.size - NONCE_BYTES)
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val NONCE_BYTES = 12
        const val TAG_BITS = 128
    }
}

/** An AES-256 key kept in the Android Keystore (created on first use, never leaves it, needs no screen lock). */
fun keystoreCipher(alias: String = "kattappa_voice_print"): PrintCipher = AesGcmCipher {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(alias, null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
        init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        generateKey()
    }
}

interface VoicePrintStore {
    /** Changes every time the print is saved or deleted, so whoever uses it can react at once. */
    val version: StateFlow<Int>

    fun load(): VoicePrint?
    fun save(p: VoicePrint)
    fun delete()

    /** True only when a print is there AND can be read: a damaged file counts as not enrolled. */
    fun exists(): Boolean
}

/** The print as one encrypted file. Loading never throws: anything unreadable is "not enrolled". */
class EncryptedVoicePrintStore(private val file: File, private val cipher: PrintCipher) : VoicePrintStore {
    private val temp = File(file.parentFile, file.name + ".tmp")
    private val versions = MutableStateFlow(0)
    override val version: StateFlow<Int> = versions.asStateFlow()

    override fun load(): VoicePrint? {
        return try {
            if (!file.isFile) return null
            val plain = cipher.decrypt(file.readBytes()) ?: return null
            val buffer = ByteBuffer.wrap(plain)
            if (buffer.remaining() < 4) return null
            val count = buffer.int
            if (count !in 1..MAX_VALUES || buffer.remaining() != count * 4) return null
            VoicePrint(FloatArray(count) { buffer.float })
        } catch (_: Exception) {
            null
        }
    }

    override fun save(p: VoicePrint) {
        file.parentFile?.mkdirs()
        val plain = ByteBuffer.allocate(4 + p.values.size * 4).apply {
            putInt(p.values.size)
            p.values.forEach(::putFloat)
        }.array()
        temp.writeBytes(cipher.encrypt(plain))
        try {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: Exception) {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        versions.update { it + 1 }
    }

    override fun delete() {
        file.delete()
        temp.delete()
        versions.update { it + 1 }
    }

    override fun exists(): Boolean = load() != null

    private companion object {
        const val MAX_VALUES = 4096
    }
}
