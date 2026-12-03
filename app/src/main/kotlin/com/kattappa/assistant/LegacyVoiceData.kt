package com.kattappa.assistant

import java.io.File

/** Versions before 1.1.1 could keep a voice print and a speaker model ("Only my voice", now removed): delete them. */
object LegacyVoiceData {
    fun removeFrom(filesDir: File) {
        runCatching { File(filesDir, "speaker").deleteRecursively() }
    }
}
