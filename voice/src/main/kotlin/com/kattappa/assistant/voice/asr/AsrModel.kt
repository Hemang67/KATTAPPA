package com.kattappa.assistant.voice.asr

import com.kattappa.assistant.voice.wakeword.DownloadState
import com.kattappa.assistant.voice.wakeword.ModelSpec
import com.kattappa.assistant.voice.wakeword.WakeWordModelControl
import com.kattappa.assistant.voice.wakeword.WakeWordModelStore
import java.io.File
import kotlinx.coroutines.flow.StateFlow

/**
 * The recognition model, pinned: the sherpa-onnx streaming zipformer for English (about 70 M parameters, 2023-06-26).
 * It is downloaded from upstream when the owner switches the voice engine on and is never bundled in the app (the
 * licence of its training data is unconfirmed upstream, as for the wake-word model). The download is about 296 MB; only
 * the four int8 files the engine needs are kept, about 71 MB. (A smaller 20 M model was tried first and dropped the
 * first word of most spoken commands, so it is not used.)
 */
object AsrModel {
    val spec = ModelSpec(
        url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-streaming-zipformer-en-2023-06-26.tar.bz2",
        sizeBytes = 310_414_022L,
        sha256 = "639e25b578e9e997131402199419c13a941f8e4e198e2da1ce57dbf5cf401282",
        keep = AsrModelFiles.downloaded,
    )
}

/** Download, check and unpack the recognition model, in its own folder. Same machinery as the wake-word model. */
/** What Settings needs to manage the recognition model (a second kind of model control, so the two are never mixed up). */
interface AsrModelControl : WakeWordModelControl

class AsrModelStore(private val store: WakeWordModelStore) : AsrModelControl {
    override val state: StateFlow<DownloadState> get() = store.state
    override fun isInstalled(): Boolean = store.isInstalled()
    override fun startDownload() = store.startDownload()
    override fun cancel() = store.cancel()
    override fun delete() = store.delete()
    fun modelDir(): File = store.modelDir()
}
