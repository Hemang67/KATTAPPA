package com.kattappa.assistant.voice.wakeword

import kotlinx.coroutines.flow.StateFlow

/** What Settings needs from the wake-word model: its state, and the three things the owner can do with it. */
interface WakeWordModelControl {
    val state: StateFlow<DownloadState>
    fun isInstalled(): Boolean

    /** Starts the download in the background (it carries on if the Settings screen is closed); a second call is ignored. */
    fun startDownload()
    fun cancel()
    fun delete()
}

/** Whether a phrase can be listened for. Null means fine; otherwise a sentence the owner can read. */
fun interface PhraseChecker {
    fun problem(phrase: String): String?
}
