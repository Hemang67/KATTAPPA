package com.kattappa.assistant.updater

import java.io.File
import java.security.MessageDigest

object Sha256 {
    private val HASH = Regex("""(?<![0-9a-fA-F])[0-9a-fA-F]{64}(?![0-9a-fA-F])""")

    /** Lowercase hex SHA-256 of [file], streamed so large APKs don't load into memory. */
    fun hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Extracts the hash from a checksum file: a bare hash, or `sha256sum` output
     * ("<hash>  <filename>"), in any case. Returns lowercase hex, or null if none.
     */
    fun parseChecksumFile(content: String): String? = HASH.find(content)?.value?.lowercase()
}
