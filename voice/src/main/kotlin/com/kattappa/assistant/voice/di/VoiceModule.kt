package com.kattappa.assistant.voice.di

import android.content.Context
import com.kattappa.assistant.domain.speech.SpeechToTextEngine
import com.kattappa.assistant.voice.stt.AndroidSpeechEngine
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
}
