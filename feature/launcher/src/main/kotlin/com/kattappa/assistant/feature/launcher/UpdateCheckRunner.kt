package com.kattappa.assistant.feature.launcher

/** "Check for updates" said aloud: starts the same check as the button in Settings. */
fun interface UpdateCheckRunner {
    suspend fun checkNow()
}
