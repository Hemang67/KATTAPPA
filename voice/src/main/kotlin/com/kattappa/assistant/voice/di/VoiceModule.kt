package com.kattappa.assistant.voice.di

import android.content.Context
import com.kattappa.assistant.domain.feature.WakeWordModelStatus
import com.kattappa.assistant.domain.feature.WakeWordPause
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.domain.speech.TextToSpeechEngine
import com.kattappa.assistant.voice.stt.AndroidSpeechEngine
import com.kattappa.assistant.voice.tts.AndroidTtsEngine
import com.kattappa.assistant.voice.wakeword.MicArbiter
import com.kattappa.assistant.voice.wakeword.ModelPhraseChecker
import com.kattappa.assistant.voice.wakeword.PhraseChecker
import com.kattappa.assistant.voice.wakeword.PhraseEncoder
import com.kattappa.assistant.voice.wakeword.WakeWordModelControl
import com.kattappa.assistant.voice.wakeword.WakeWordModelStore
import okhttp3.OkHttpClient
import java.io.File
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object VoiceModule {
    @Provides
    @Singleton
    fun speechToText(@ApplicationContext context: Context): SpeechToTextEngine = AndroidSpeechEngine(context)

    @Provides
    @Singleton
    fun textToSpeech(@ApplicationContext context: Context): TextToSpeechEngine = AndroidTtsEngine(context)

    /** One owner of the microphone: conversations pause the wake word through it (the listener attaches itself). */
    @Provides
    @Singleton
    fun micArbiter(): MicArbiter = MicArbiter()

    /** The downloaded wake-word model lives in app-private storage; nothing is fetched until the owner turns the wake word on. */
    @Provides
    @Singleton
    fun wakeWordModelStore(@ApplicationContext context: Context, http: OkHttpClient): WakeWordModelStore =
        WakeWordModelStore(File(context.filesDir, "wakeword"), http)

    @Provides
    fun wakeWordModelControl(store: WakeWordModelStore): WakeWordModelControl = store

    @Provides
    @Singleton
    fun phraseChecker(store: WakeWordModelStore): PhraseChecker {
        val encoder by lazy { PhraseEncoder.load(store.modelDir()) }
        return ModelPhraseChecker(encoder = { encoder }, installed = store::isInstalled)
    }

    @Provides
    fun wakeWordModelStatus(store: WakeWordModelStore): WakeWordModelStatus = WakeWordModelStatus(store::isInstalled)

    @Provides
    fun wakeWordPause(arbiter: MicArbiter): WakeWordPause = arbiter
}
