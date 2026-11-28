package com.kattappa.assistant.voice.wakeword

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.Buffer
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class WakeWordModelStoreTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private lateinit var dir: File

    private val keep = setOf("encoder.int8.onnx", "decoder.int8.onnx", "joiner.int8.onnx", "tokens.txt", "bpe.model")

    @Before fun setUp() {
        server.start()
        dir = tmp.newFolder("wakeword")
    }

    @After fun tearDown() = server.close()

    /** A model archive like upstream's: everything inside one folder, with files we do not keep as well as the ones we do. */
    private fun archive(extra: Map<String, ByteArray> = emptyMap(), without: Set<String> = emptySet()): ByteArray {
        val files = linkedMapOf<String, ByteArray>()
        for (name in keep) if (name !in without) files["model-folder/$name"] = "content of $name".repeat(200).toByteArray()
        files["model-folder/encoder.onnx"] = ByteArray(5_000) { 7 } // fp32 variant: not kept
        files["model-folder/README.md"] = "hello".toByteArray()
        files += extra
        val out = ByteArrayOutputStream()
        TarArchiveOutputStream(BZip2CompressorOutputStream(out)).use { tar ->
            for ((name, data) in files) {
                tar.putArchiveEntry(TarArchiveEntry(name).apply { size = data.size.toLong() })
                tar.write(data)
                tar.closeArchiveEntry()
            }
        }
        return out.toByteArray()
    }

    /** Random bytes do not compress, so a download of this size really takes the time the throttle says. */
    private fun noise(n: Int) = ByteArray(n).also { java.util.Random(n.toLong()).nextBytes(it) }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun spec(bytes: ByteArray, sizeOverride: Long? = null, shaOverride: String? = null) = ModelSpec(
        url = server.url("/model.tar.bz2").toString(),
        sizeBytes = sizeOverride ?: bytes.size.toLong(),
        sha256 = shaOverride ?: sha256(bytes),
        keep = keep,
    )

    private fun store(spec: ModelSpec) = WakeWordModelStore(dir, OkHttpClient(), spec)

    private fun serve(bytes: ByteArray) = server.enqueue(MockResponse.Builder().body(Buffer().write(bytes)).build())

    private fun leftovers() = dir.walkTopDown().filter { it.isFile }.map { it.relativeTo(dir).path.replace('\\', '/') }.toList()

    // ---- the happy path

    @Test fun happyPath_downloadsVerifiesExtractsOnlyTheKeptFiles_andIsInstalled() = runBlocking<Unit> {
        val bytes = archive()
        serve(bytes)
        val store = store(spec(bytes))
        assertThat(store.isInstalled()).isFalse()
        store.download()
        assertThat(store.state.value).isEqualTo(DownloadState.Installed)
        assertThat(store.isInstalled()).isTrue()
        val model = store.modelDir().listFiles()!!.map { it.name }
        assertThat(model).containsExactlyElementsIn(keep)
        assertThat(File(store.modelDir(), "tokens.txt").readText()).startsWith("content of tokens.txt")
        assertThat(leftovers().none { it.endsWith(".tmp") }).isTrue()
    }

    @Test fun aSecondStoreOnTheSameFolder_seesTheInstalledModel() = runBlocking<Unit> {
        val bytes = archive()
        serve(bytes)
        store(spec(bytes)).download()
        assertThat(store(spec(bytes)).isInstalled()).isTrue()
        assertThat(store(spec(bytes)).state.value).isEqualTo(DownloadState.Installed)
    }

    @Test fun downloadingWhenAlreadyInstalled_makesNoRequest() = runBlocking<Unit> {
        val bytes = archive()
        serve(bytes)
        val store = store(spec(bytes))
        store.download()
        store.download()
        assertThat(server.requestCount).isEqualTo(1)
    }

    // ---- bad downloads leave nothing usable behind (Review Focus 5)

    @Test fun wrongHash_isRejected_andNothingIsLeftBehind() = runBlocking<Unit> {
        val bytes = archive()
        serve(bytes)
        val store = store(spec(bytes, shaOverride = "0".repeat(64)))
        store.download()
        assertThat(store.state.value).isInstanceOf(DownloadState.Failed::class.java)
        assertThat((store.state.value as DownloadState.Failed).reason).contains("verif")
        assertThat(store.isInstalled()).isFalse()
        assertThat(leftovers()).isEmpty()
    }

    @Test fun aHashThatIsUpperCase_stillMatches() = runBlocking<Unit> {
        val bytes = archive()
        serve(bytes)
        val store = store(spec(bytes, shaOverride = sha256(bytes).uppercase()))
        store.download()
        assertThat(store.state.value).isEqualTo(DownloadState.Installed)
    }

    @Test fun truncatedDownload_failsCleanly() = runBlocking<Unit> {
        val bytes = archive()
        serve(bytes.copyOf(bytes.size / 2)) // a valid response that is simply too short
        val store = store(spec(bytes))
        store.download()
        assertThat(store.state.value).isInstanceOf(DownloadState.Failed::class.java)
        assertThat((store.state.value as DownloadState.Failed).reason).contains("short")
        assertThat(leftovers()).isEmpty()
    }

    @Test fun anArchiveMissingAKeptFile_failsAsIncomplete_andLeavesNothing() = runBlocking<Unit> {
        val bytes = archive(without = setOf("bpe.model"))
        serve(bytes)
        val store = store(spec(bytes))
        store.download()
        assertThat((store.state.value as DownloadState.Failed).reason).contains("incomplete")
        assertThat(store.isInstalled()).isFalse()
        assertThat(leftovers()).isEmpty()
    }

    @Test fun anArchiveThatIsNotAnArchive_failsCleanly() = runBlocking<Unit> {
        val junk = ByteArray(2_000) { (it % 251).toByte() }
        serve(junk)
        val store = store(spec(junk))
        store.download()
        assertThat(store.state.value).isInstanceOf(DownloadState.Failed::class.java)
        assertThat(leftovers()).isEmpty()
    }

    @Test fun serverError_failsWithAReadableReason() = runBlocking<Unit> {
        server.enqueue(MockResponse.Builder().code(500).build())
        val store = store(spec(archive()))
        store.download()
        assertThat((store.state.value as DownloadState.Failed).reason).contains("500")
        assertThat(leftovers()).isEmpty()
    }

    @Test fun noNetwork_failsWithAReadableReason() = runBlocking<Unit> {
        val s = spec(archive())
        server.close()
        val store = store(s)
        store.download()
        assertThat((store.state.value as DownloadState.Failed).reason).isNotEmpty()
        assertThat(leftovers()).isEmpty()
    }

    @Test fun aFailureCanBeRetried() = runBlocking<Unit> {
        val bytes = archive()
        server.enqueue(MockResponse.Builder().code(503).build())
        serve(bytes)
        val store = store(spec(bytes))
        store.download()
        assertThat(store.state.value).isInstanceOf(DownloadState.Failed::class.java)
        store.download()
        assertThat(store.state.value).isEqualTo(DownloadState.Installed)
        assertThat(store.isInstalled()).isTrue()
    }

    // ---- what is extracted

    @Test fun extraFilesInTheArchive_areNotExtracted() = runBlocking<Unit> {
        val bytes = archive(extra = mapOf("model-folder/huge.bin" to ByteArray(10_000)))
        serve(bytes)
        val store = store(spec(bytes))
        store.download()
        assertThat(store.modelDir().listFiles()!!.map { it.name }).containsExactlyElementsIn(keep)
    }

    @Test fun pathTraversalEntries_cannotWriteOutsideTheModelFolder() = runBlocking<Unit> {
        val bytes = archive(extra = mapOf("../../escape.txt" to "x".toByteArray(), "../../../tokens.txt" to "evil".toByteArray()))
        serve(bytes)
        val store = store(spec(bytes))
        store.download()
        assertThat(File(dir.parentFile, "escape.txt").exists()).isFalse()
        assertThat(File(dir.parentFile.parentFile, "tokens.txt").exists()).isFalse()
        assertThat(store.state.value).isEqualTo(DownloadState.Installed)
        // Only the model folder ever holds anything.
        assertThat(leftovers().all { it.startsWith("model/") || it == "installed.marker" }).isTrue()
    }

    // ---- is it really installed?

    @Test fun isInstalled_isFalse_ifAKeptFileIsMissingOrTheWrongSize() = runBlocking<Unit> {
        val bytes = archive()
        serve(bytes)
        val store = store(spec(bytes))
        store.download()
        assertThat(store.isInstalled()).isTrue()
        File(store.modelDir(), "tokens.txt").appendText("tampered")
        assertThat(store.isInstalled()).isFalse()
        store.delete()
        serve(bytes)
        store.download()
        File(store.modelDir(), "bpe.model").delete()
        assertThat(store.isInstalled()).isFalse()
    }

    @Test fun delete_removesEverything_andAllowsADownloadAgain() = runBlocking<Unit> {
        val bytes = archive()
        serve(bytes)
        val store = store(spec(bytes))
        store.download()
        store.delete()
        assertThat(store.state.value).isEqualTo(DownloadState.Idle)
        assertThat(store.isInstalled()).isFalse()
        assertThat(leftovers()).isEmpty()
        serve(bytes)
        store.download()
        assertThat(store.isInstalled()).isTrue()
    }

    // ---- progress, concurrency, cancel

    @Test fun progressFractionsIncrease_andEndAtInstalled() = runBlocking<Unit> {
        val bytes = archive(extra = mapOf("model-folder/pad.bin" to noise(300_000)))
        server.enqueue(MockResponse.Builder().body(Buffer().write(bytes)).throttleBody(100_000, 100, TimeUnit.MILLISECONDS).build())
        val store = store(spec(bytes))
        val seen = mutableListOf<DownloadState>()
        val watcher = CoroutineScope(Dispatchers.Default).launch { store.state.collect { seen += it } }
        store.download()
        delay(100)
        watcher.cancel()
        val fractions = seen.filterIsInstance<DownloadState.Downloading>().map { it.fraction }
        assertThat(fractions).isNotEmpty()
        assertThat(fractions).isInOrder()
        assertThat(fractions.all { it in 0f..1f }).isTrue()
        assertThat(seen).contains(DownloadState.Verifying)
        assertThat(seen.last()).isEqualTo(DownloadState.Installed)
    }

    @Test fun aSecondDownloadWhileOneRuns_doesNotStartAnother() = runBlocking<Unit> {
        val bytes = archive(extra = mapOf("model-folder/pad.bin" to noise(300_000)))
        server.enqueue(MockResponse.Builder().body(Buffer().write(bytes)).throttleBody(100_000, 100, TimeUnit.MILLISECONDS).build())
        val store = store(spec(bytes))
        val first = CoroutineScope(Dispatchers.Default).async { store.download() }
        withTimeout(10_000) { store.state.first { it is DownloadState.Downloading } }
        store.download() // returns at once, without a second request
        first.await()
        assertThat(server.requestCount).isEqualTo(1)
        assertThat(store.state.value).isEqualTo(DownloadState.Installed)
    }

    @Test fun cancel_midDownload_leavesNoPartialModel_andALaterRetryWorks() = runBlocking<Unit> {
        val bytes = archive(extra = mapOf("model-folder/pad.bin" to noise(400_000)))
        server.enqueue(MockResponse.Builder().body(Buffer().write(bytes)).throttleBody(1_000, 100, TimeUnit.MILLISECONDS).build())
        val store = store(spec(bytes))
        val running = CoroutineScope(Dispatchers.Default).launch { store.download() }
        withTimeout(10_000) { store.state.first { it is DownloadState.Downloading } }
        store.cancel()
        withTimeout(10_000) { running.join() }
        assertThat(store.state.value).isEqualTo(DownloadState.Idle)
        assertThat(store.isInstalled()).isFalse()
        assertThat(leftovers()).isEmpty()
        serve(bytes)
        store.download()
        assertThat(store.state.value).isEqualTo(DownloadState.Installed)
    }

    @Test fun theOwnersCoroutineBeingCancelled_alsoCleansUp() = runBlocking<Unit> {
        val bytes = archive(extra = mapOf("model-folder/pad.bin" to noise(400_000)))
        server.enqueue(MockResponse.Builder().body(Buffer().write(bytes)).throttleBody(1_000, 100, TimeUnit.MILLISECONDS).build())
        val store = store(spec(bytes))
        val running = CoroutineScope(Dispatchers.Default).launch { store.download() }
        withTimeout(10_000) { store.state.first { it is DownloadState.Downloading } }
        running.cancel()
        withTimeout(10_000) { running.join() }
        assertThat(leftovers()).isEmpty()
        assertThat(store.isInstalled()).isFalse()
        assertThat(store.state.value).isNotInstanceOf(DownloadState.Installed::class.java)
    }

    @Test fun thePinnedSpec_namesTheFiveFilesTheDetectorNeeds() {
        assertThat(WakeWordModel.spec.keep).containsExactlyElementsIn(WakeWordModelFiles.downloaded)
        assertThat(WakeWordModel.spec.sha256).hasLength(64)
        assertThat(WakeWordModel.spec.url).startsWith("https://github.com/k2-fsa/sherpa-onnx/releases/download/")
    }

    // ---- a model that is one plain file (the speaker model), not an archive

    private val onnx = "speaker.onnx"

    private fun singleSpec(bytes: ByteArray, sizeOverride: Long? = null, shaOverride: String? = null) = ModelSpec(
        url = server.url("/speaker.onnx").toString(),
        sizeBytes = sizeOverride ?: bytes.size.toLong(),
        sha256 = shaOverride ?: sha256(bytes),
        keep = setOf(onnx),
        singleFile = onnx,
    )

    @Test fun singleFileSpec_isDownloadedVerifiedAndInstalledAsThatFile() = runBlocking<Unit> {
        val bytes = noise(40_000)
        serve(bytes)
        val store = store(singleSpec(bytes))
        store.download()
        assertThat(store.state.value).isEqualTo(DownloadState.Installed)
        assertThat(store.isInstalled()).isTrue()
        assertThat(File(store.modelDir(), onnx).readBytes()).isEqualTo(bytes)
        assertThat(store.modelDir().listFiles()!!.map { it.name }).containsExactly(onnx)
        assertThat(leftovers().none { it.endsWith(".tmp") }).isTrue()
    }

    @Test fun singleFileSpec_wrongHash_installsNothing() = runBlocking<Unit> {
        val bytes = noise(40_000)
        serve(bytes)
        val store = store(singleSpec(bytes, shaOverride = "0".repeat(64)))
        store.download()
        assertThat(store.state.value).isInstanceOf(DownloadState.Failed::class.java)
        assertThat(store.isInstalled()).isFalse()
        assertThat(leftovers()).isEmpty()
    }

    @Test fun singleFileSpec_truncated_installsNothing() = runBlocking<Unit> {
        val bytes = noise(40_000)
        serve(bytes.copyOf(30_000))
        val store = store(singleSpec(bytes))
        store.download()
        assertThat(store.state.value).isInstanceOf(DownloadState.Failed::class.java)
        assertThat(store.isInstalled()).isFalse()
        assertThat(leftovers()).isEmpty()
    }

    @Test fun singleFileSpec_cancel_leavesNothing() = runBlocking<Unit> {
        val bytes = noise(400_000)
        server.enqueue(MockResponse.Builder().body(Buffer().write(bytes)).throttleBody(20_000, 100, TimeUnit.MILLISECONDS).build())
        val store = store(singleSpec(bytes))
        val job = CoroutineScope(Dispatchers.Default).launch { store.download() }
        withTimeout(5_000) { while (store.state.value !is DownloadState.Downloading) delay(10) }
        store.cancel()
        job.join()
        assertThat(store.isInstalled()).isFalse()
        assertThat(leftovers()).isEmpty()
    }

    @Test fun singleFileSpec_installedFileMissing_isNotInstalled() = runBlocking<Unit> {
        val bytes = noise(40_000)
        serve(bytes)
        val store = store(singleSpec(bytes))
        store.download()
        File(store.modelDir(), onnx).delete()
        assertThat(store.isInstalled()).isFalse()
    }
}
