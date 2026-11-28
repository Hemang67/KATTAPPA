package com.kattappa.assistant.wakeword

/** What happens when the wake word is heard (open KATTAPPA and listen). Never receives audio, only the phrase. */
fun interface WakeDetections {
    fun onDetected(phrase: String)
}
