package com.kattappa.assistant

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** "Only my voice" is gone, so a voice print and speaker model saved by an earlier version must not stay on the phone. */
class LegacyVoiceDataTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun anEarlierVoicePrintAndModel_areDeleted() {
        val files = folder.newFolder("files")
        File(files, "speaker").mkdirs()
        File(files, "speaker/voice.print").writeText("secret")
        File(files, "speaker/model.onnx").writeText("model")
        LegacyVoiceData.removeFrom(files)
        assertThat(File(files, "speaker").exists()).isFalse()
    }

    @Test fun otherFiles_areLeftAlone() {
        val files = folder.newFolder("files")
        File(files, "wakeword").mkdirs()
        File(files, "wakeword/keep.txt").writeText("x")
        LegacyVoiceData.removeFrom(files)
        assertThat(File(files, "wakeword/keep.txt").exists()).isTrue()
    }

    @Test fun nothingToDelete_isFine() {
        LegacyVoiceData.removeFrom(folder.newFolder("empty"))
    }
}
