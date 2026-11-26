package com.kattappa.assistant.updater.di

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import com.kattappa.assistant.updater.AndroidApkInfoReader
import com.kattappa.assistant.updater.AndroidInstallerGateway
import com.kattappa.assistant.updater.ApkDownloader
import com.kattappa.assistant.updater.ApkVerifier
import com.kattappa.assistant.updater.DataStoreEtagStore
import com.kattappa.assistant.updater.EtagStore
import com.kattappa.assistant.updater.ReleaseClient
import com.kattappa.assistant.updater.UpdateChecker
import com.kattappa.assistant.updater.UpdateConfig
import com.kattappa.assistant.updater.UpdateController
import com.kattappa.assistant.updater.UpdateManager
import com.kattappa.assistant.updater.UpdateNotifier
import com.kattappa.assistant.updater.readInstalledApp
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/** Wires the updater. [UpdateConfig] itself comes from :app (it reads BuildConfig). */
@Module
@InstallIn(SingletonComponent::class)
object UpdaterModule {

    @Provides
    @Singleton
    fun okHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun etagStore(@ApplicationContext context: Context): EtagStore =
        DataStoreEtagStore(PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("updater") }))

    @Provides
    @Singleton
    fun updateManager(
        @ApplicationContext context: Context,
        http: OkHttpClient,
        config: UpdateConfig,
        store: EtagStore,
    ): UpdateManager {
        val checker = UpdateChecker(ReleaseClient(http, config), config, store)
        return UpdateManager(
            checker = checker::check,
            downloader = ApkDownloader(http),
            verifier = ApkVerifier(AndroidApkInfoReader(context)),
            installer = AndroidInstallerGateway(context),
            installedApp = { readInstalledApp(context) },
            canInstall = { context.packageManager.canRequestPackageInstalls() },
            cacheDir = File(context.cacheDir, "updates"),
            config = config,
            store = store,
            clock = System::currentTimeMillis,
        )
    }

    @Provides
    fun updateController(manager: UpdateManager): UpdateController = manager

    @Provides
    @Singleton
    fun updateNotifier(@ApplicationContext context: Context): UpdateNotifier = UpdateNotifier(context)
}
