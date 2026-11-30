package com.kattappa.assistant.voice.speaker

import com.kattappa.assistant.voice.wakeword.WakeWordModelControl
import java.io.File

/**
 * The downloaded speaker model: the same verified, cancellable download as the wake-word model, but a type of its own
 * so the two can be told apart where they are injected. [modelDir] is the folder the model is installed into.
 */
class SpeakerModelStore(
    private val inner: WakeWordModelControl,
    private val modelDir: () -> File,
) : WakeWordModelControl by inner {
    /** The model file (it may not exist yet; check [isInstalled]). */
    fun modelFile(): File = File(modelDir(), SpeakerModel.FILE)
}
