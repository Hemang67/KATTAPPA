package com.kattappa.assistant.integration.assistant

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

/**
 * Android lists an app under "Default digital assistant app" only when it also has an ASSIST activity. The entry is
 * exported (the system must be able to start it) but must leave no trace: no window, no history, no recents card.
 */
class AssistEntryManifestTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val entry = manifest.substringAfter("android:name=\".assistant.AssistEntryActivity\"", missingDelimiterValue = "")
        .substringBefore("</activity>")

    @Test fun declaresTheAssistAction() {
        assertThat(entry).contains("android.intent.action.ASSIST")
        assertThat(entry).contains("android.intent.category.DEFAULT")
    }

    @Test fun isExported_butLeavesNoTrace() {
        assertThat(entry).contains("android:exported=\"true\"")
        assertThat(entry).contains("android:excludeFromRecents=\"true\"")
        assertThat(entry).contains("android:noHistory=\"true\"")
        assertThat(entry).contains("android:theme=\"@android:style/Theme.Translucent.NoTitleBar\"")
    }

    @Test fun doesNotNameARecognitionService() {
        val service = File("src/main/res/xml/voice_interaction_service.xml").readText()
        assertThat(service).doesNotContain("recognitionService")
    }
}
