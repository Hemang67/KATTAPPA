package com.kattappa.assistant

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

/** The overlay's lock-screen behaviour is declared in the manifest; this keeps it from being lost by accident. */
class AssistantOverlayManifestTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()
    private val overlay = manifest.substringAfter("android:name=\".AssistantOverlayActivity\"").substringBefore("/>")

    @Test fun showsOverTheLockScreen_andTurnsTheScreenOn() {
        assertThat(overlay).contains("android:showWhenLocked=\"true\"")
        assertThat(overlay).contains("android:turnScreenOn=\"true\"")
    }

    @Test fun isNotExported_andStaysOutOfRecents_inItsOwnTask() {
        assertThat(overlay).contains("android:exported=\"false\"")
        assertThat(overlay).contains("android:excludeFromRecents=\"true\"")
        assertThat(overlay).contains("android:launchMode=\"singleTask\"")
        assertThat(overlay).contains("android:taskAffinity=")
    }

    @Test fun homeNoLongerAcceptsTheListenAction_fromOtherApps() {
        assertThat(manifest).doesNotContain("com.kattappa.assistant.LISTEN")
    }

    @Test fun theOverlayClassNameMatchesWhatTheRouterTargets() {
        assertThat("com.kattappa.assistant" + ".AssistantOverlayActivity")
            .isEqualTo(com.kattappa.assistant.integration.assistant.OVERLAY_ACTIVITY_CLASS)
    }
}
