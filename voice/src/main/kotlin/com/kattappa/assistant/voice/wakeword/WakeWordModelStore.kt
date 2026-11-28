package com.kattappa.assistant.voice.wakeword

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/** Where the wake-word model comes from and what is kept of it. */
/**
 * Where a model comes from and what is kept of it. A tar.bz2 archive by default (only the [keep] files are
 * unpacked); with [singleFile] set the download is that one plain file, verified and installed under that name.
 */
data class ModelSpec(val url: String, val sizeBytes: Long, val sha256: String, val keep: Set<String>, val singleFile: String? = null)

/**
 * The model, pinned: the sherpa-onnx keyword-spotting zipformer (English, 3.3 M parameters). It is downloaded from
 * upstream when the owner turns the wake word on and is never bundled in the app (its training-data licence is
 * unconfirmed upstream, see docs). Only the five files the detector needs are kept, about 5.5 MB.
 */
object WakeWordModel {
    val spec = ModelSpec(
        url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/kws-models/sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01.tar.bz2",
        sizeBytes = 17_626_723L,
        sha256 = "f170013b4716e41b62b9bfd809687c207cef798ef9bc6534d524e17af9b6561a",
        keep = WakeWordModelFiles.downloaded,
    )
}

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Downloading(val fraction: Float) : DownloadState
    data object Verifying : DownloadState
    data object Installed : DownloadState
    data class Failed(val reason: String) : DownloadState
}

/**
 * Downloads, verifies and unpacks the wake-word model into [dir]. The archive is checked against the pinned size
 * and SHA-256 before anything is unpacked, and only the files in [ModelSpec.keep] are kept (by file name, so an
 * archive entry can never write outside the model folder). The model counts as installed only after everything
 * succeeded; any failure or cancel removes every partial file.
 */
class WakeWordModelStore(
    private val dir: File,
    private val http: OkHttpClient,
    private val spec: ModelSpec = WakeWordModel.spec,
) : WakeWordModelControl {
    private val temp = File(dir, "download.tmp")
    private val model = File(dir, "model")
    private val marker = File(dir, "installed.marker")

    private val mutable = MutableStateFlow<DownloadState>(if (isInstalled()) DownloadState.Installed else DownloadState.Idle)
    override val state: StateFlow<DownloadState> = mutable.asStateFlow()

    private val running = AtomicBoolean(false)
    @Volatile private var active: Job? = null

    fun modelDir(): File = model

    /** Every kept file is there with the size it had when it was installed. */
    override fun isInstalled(): Boolean {
        val recorded = readMarker() ?: return false
        if (recorded.keys != spec.keep) return false
        return recorded.all { (name, size) -> File(model, name).let { it.isFile && it.length() == size } }
    }

    override fun cancel() {
        active?.cancel()
    }

    override fun delete() {
        cancel()
        clear()
        mutable.value = DownloadState.Idle
    }

    /** Lives as long as the app, so a download is not lost when the owner leaves Settings. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun startDownload() {
        scope.launch { download() }
    }

    /** Downloads the model; returns at once if it is already installed or a download is already running. */
    suspend fun download() {
        if (isInstalled()) {
            mutable.value = DownloadState.Installed
            return
        }
        if (!running.compareAndSet(false, true)) return
        val caller = currentCoroutineContext()[Job]
        try {
            withContext(Dispatchers.IO) {
                active = currentCoroutineContext()[Job]
                try {
                    fetchAndInstall()
                    mutable.value = DownloadState.Installed
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    clear()
                    mutable.value = DownloadState.Failed(reasonOf(e))
                }
            }
        } catch (e: CancellationException) {
            clear()
            // cancel() stops only the download; the owner's own coroutine being cancelled must still propagate.
            if (caller?.isActive == false) {
                mutable.value = DownloadState.Idle
                throw e
            }
            mutable.value = DownloadState.Idle
        } finally {
            active = null
            running.set(false)
        }
    }

    // ---- the work

    private suspend fun fetchAndInstall() {
        dir.mkdirs()
        clear()
        mutable.value = DownloadState.Downloading(0f)
        fetch(temp)
        mutable.value = DownloadState.Verifying
        if (temp.length() != spec.sizeBytes) throw IOException("The download was cut short. Please try again.")
        if (!sha256(temp).equals(spec.sha256, ignoreCase = true)) {
            throw IOException("The downloaded file could not be verified, so it was discarded.")
        }
        if (spec.singleFile != null) installSingleFile(spec.singleFile) else extract()
        temp.delete()
        writeMarker()
    }

    /**
     * The blocking read is not interrupted by a coroutine cancel, so a guard coroutine cancels the HTTP call the
     * moment this download is cancelled (by [cancel], or because the owner's own coroutine was cancelled).
     */
    private suspend fun fetch(target: File) = coroutineScope {
        val call = http.newCall(Request.Builder().url(spec.url).build())
        val guard = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                call.cancel()
            }
        }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) throw IOException("The download failed (server error ${response.code}).")
                val total = response.body.contentLength().takeIf { it > 0 } ?: spec.sizeBytes
                var read = 0L
                var lastShown = -1f
                response.body.byteStream().use { input ->
                    target.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            read += n
                            val fraction = (read.toFloat() / total).coerceIn(0f, 0.99f)
                            if (fraction - lastShown >= 0.01f) {
                                lastShown = fraction
                                mutable.value = DownloadState.Downloading(fraction)
                            }
                        }
                    }
                }
            }
        } catch (e: IOException) {
            // A cancel closes the connection from under us: report it as a cancel, not as a failed download.
            if (!guard.isActive) throw CancellationException("cancelled")
            throw if (e.message?.startsWith("The download") == true) e else IOException("The download failed. Check your connection and try again.", e)
        } finally {
            guard.cancel()
        }
    }

    private fun extract() {
        model.mkdirs()
        // The file stream is opened on its own so it is always closed, even when the decompressor rejects the bytes
        // while it is being constructed (an open file cannot be deleted on Windows).
        temp.inputStream().use { file ->
            BZip2CompressorInputStream(BufferedInputStream(file)).use { bz ->
                TarArchiveInputStream(bz).use { tar ->
                    while (true) {
                        val entry = tar.nextEntry ?: break
                        if (!entry.isFile) continue
                        // By file name only: whatever folders (or "../") the entry names are ignored.
                        val name = entry.name.substringAfterLast('/').substringAfterLast('\\')
                        if (name !in spec.keep) continue
                        val out = File(model, name)
                        val partial = File(model, "$name.part")
                        partial.outputStream().buffered().use { tar.copyTo(it) }
                        if (!partial.renameTo(out)) {
                            partial.copyTo(out, overwrite = true)
                            partial.delete()
                        }
                    }
                }
            }
        }
        val missing = spec.keep.filterNot { File(model, it).isFile }
        if (missing.isNotEmpty()) throw IOException("The model file is incomplete. Please try again.")
    }

    /** The verified download is the model itself: move it into place under its own name. */
    private fun installSingleFile(name: String) {
        model.mkdirs()
        val target = File(model, name)
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        if (!target.isFile) throw IOException("The model file is incomplete. Please try again.")
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun writeMarker() {
        marker.writeText(spec.keep.sorted().joinToString("\n") { "$it=${File(model, it).length()}" } + "\n")
    }

    private fun readMarker(): Map<String, Long>? = try {
        if (!marker.isFile) null else marker.readLines().filter { it.isNotBlank() }.associate { line ->
            val (name, size) = line.split('=', limit = 2)
            name to size.toLong()
        }
    } catch (_: Exception) {
        null
    }

    /** Removes the partial download, the unpacked files and the marker. */
    private fun clear() {
        temp.delete()
        marker.delete()
        model.deleteRecursively()
    }

    private fun reasonOf(e: Exception): String = e.message?.takeIf { it.isNotBlank() } ?: "The download failed. Please try again."
}
