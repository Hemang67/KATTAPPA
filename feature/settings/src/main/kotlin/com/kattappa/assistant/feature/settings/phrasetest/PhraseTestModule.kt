package com.kattappa.assistant.feature.settings.phrasetest

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PhraseTestModule {
    @Provides
    @Singleton
    fun phraseResultWriter(@ApplicationContext context: Context): PhraseResultWriter =
        CsvPhraseResultWriter(File(context.filesDir, "phrase-tests"))
}
