package com.kattappa.assistant.voice.speaker

import com.kattappa.assistant.voice.wakeword.WakeWordModelControl
import com.kattappa.assistant.voice.wakeword.WakeWordModelStore
import java.io.File

/**
 * The downloaded speaker model: the same verified, cancellable download as the wake-word model, but a type of its own
 * so the two can be told apart where they are injected.
 */
class SpeakerModelStore(private val inner: WakeWordModelStore) : WakeWordModelControl by inner {
    /** The model file (it may not exist yet; check [isInstalled]). */
    fun modelFile(): File = File(inner.modelDir(), SpeakerModel.FILE)
}
