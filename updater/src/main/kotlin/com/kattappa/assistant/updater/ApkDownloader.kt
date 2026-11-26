package com.kattappa.assistant.updater

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

sealed interface DownloadResult {
    data class Ok(val file: File) : DownloadResult
    data class Failed(val reason: String) : DownloadResult
}

interface Downloader {
    suspend fun download(url: String, dest: File, expectedSize: Long, onProgress: (Float) -> Unit): DownloadResult
    /** Small text file (the .sha256), or null on any failure. */
    suspend fun fetchText(url: String): String?
}

/**
 * Streams a release asset to `<dest>.tmp`, then renames it to [dest]. Any failure or a size
 * different from the release's declared size deletes the temp file: no half-written APK survives.
 */
class ApkDownloader(
    private val http: OkHttpClient,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : Downloader {

    override suspend fun download(
        url: String,
        dest: File,
        expectedSize: Long,
        onProgress: (Float) -> Unit,
    ): DownloadResult = withContext(io) {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.path + ".tmp")
        try {
            http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext DownloadResult.Failed("Download failed (HTTP ${response.code}).")
                val total = if (expectedSize > 0) expectedSize else response.body.contentLength()
                var written = 0L
                response.body.byteStream().use { input ->
                    tmp.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            written += read
                            if (total > 0) onProgress((written.toFloat() / total).coerceAtMost(1f))
                        }
                    }
                }
                if (expectedSize > 0 && written != expectedSize) {
                    tmp.delete()
                    return@withContext DownloadResult.Failed("Download was incomplete.")
                }
                dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.delete()
                    return@withContext DownloadResult.Failed("Could not save the download.")
                }
                onProgress(1f)
                DownloadResult.Ok(dest)
            }
        } catch (_: IOException) {
            tmp.delete()
            DownloadResult.Failed("Download was interrupted.")
        }
    }

    override suspend fun fetchText(url: String): String? = withContext(io) {
        try {
            http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (response.isSuccessful) response.body.string() else null
            }
        } catch (_: IOException) {
            null
        }
    }
}
