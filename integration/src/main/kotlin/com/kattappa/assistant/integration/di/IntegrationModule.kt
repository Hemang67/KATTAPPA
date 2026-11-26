package com.kattappa.assistant.integration.di

import android.content.Context
import com.kattappa.assistant.integration.system.AndroidPackageChecker
import com.kattappa.assistant.integration.system.AndroidSystemStatusReader
import com.kattappa.assistant.integration.system.PackageChecker
import com.kattappa.assistant.integration.system.SystemStatusReader
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object IntegrationModule {
    @Provides
    @Singleton
    fun systemStatusReader(@ApplicationContext context: Context): SystemStatusReader = AndroidSystemStatusReader(context)

    @Provides
    @Singleton
    fun packageChecker(@ApplicationContext context: Context): PackageChecker = AndroidPackageChecker(context)
}
