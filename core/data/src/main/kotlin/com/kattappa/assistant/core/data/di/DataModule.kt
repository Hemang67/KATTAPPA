package com.kattappa.assistant.core.data.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.kattappa.assistant.core.data.DataStoreSettingsRepository
import com.kattappa.assistant.core.data.alias.AliasDatabase
import com.kattappa.assistant.core.data.alias.RoomAliasStore
import com.kattappa.assistant.domain.command.AliasStore
import com.kattappa.assistant.core.data.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun settingsRepository(@ApplicationContext context: Context): SettingsRepository =
        DataStoreSettingsRepository(
            PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("settings") }),
        )

    @Provides
    @Singleton
    fun aliasStore(@ApplicationContext context: Context): AliasStore =
        RoomAliasStore(Room.databaseBuilder(context, AliasDatabase::class.java, "aliases.db").build().dao())
}
