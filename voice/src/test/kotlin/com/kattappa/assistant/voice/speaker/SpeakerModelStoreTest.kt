package com.kattappa.assistant.voice.speaker

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.voice.wakeword.DownloadState
import com.kattappa.assistant.voice.wakeword.WakeWordModelStore
import okhttp3.OkHttpClient
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SpeakerModelStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun store() = WakeWordModelStore(tmp.newFolder(), OkHttpClient(), SpeakerModel.spec).let { SpeakerModelStore(it, it::modelDir) }

    @Test fun modelFileIsTheSingleFileInsideTheModelFolder() {
        val s = store()
        assertThat(s.modelFile().name).isEqualTo(SpeakerModel.FILE)
        assertThat(s.modelFile().parentFile!!.name).isEqualTo("model")
    }

    @Test fun startsNotInstalled_andIsAnOrdinaryModelControl() {
        val s = store()
        assertThat(s.isInstalled()).isFalse()
        assertThat(s.state.value).isEqualTo(DownloadState.Idle)
        s.delete() // harmless when nothing is there
    }
}
