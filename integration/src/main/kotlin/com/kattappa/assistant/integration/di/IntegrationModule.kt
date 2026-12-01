package com.kattappa.assistant.integration.di

import android.content.Context
import com.kattappa.assistant.domain.ActionExecutor
import com.kattappa.assistant.domain.feature.WakeWordModelStatus
import com.kattappa.assistant.domain.command.AppCatalog
import com.kattappa.assistant.domain.command.ContactDirectory
import com.kattappa.assistant.domain.text.Transliterator
import com.kattappa.assistant.integration.actions.AndroidActionExecutor
import com.kattappa.assistant.integration.apps.AndroidAppIconLoader
import com.kattappa.assistant.integration.apps.AppIconLoader
import com.kattappa.assistant.integration.apps.LauncherAppCatalog
import com.kattappa.assistant.integration.contacts.AndroidContactDirectory
import com.kattappa.assistant.domain.feature.CalendarSource
import com.kattappa.assistant.domain.feature.DeviceLock
import com.kattappa.assistant.integration.calendar.AndroidCalendarSource
import com.kattappa.assistant.integration.system.AndroidDeviceLock
import com.kattappa.assistant.integration.system.FeatureRequirementsReader
import com.kattappa.assistant.domain.feature.FeatureGate
import com.kattappa.assistant.integration.assistant.AssistRouter
import com.kattappa.assistant.integration.system.AndroidHaptics
import com.kattappa.assistant.integration.system.Haptics
import com.kattappa.assistant.integration.notifications.NotificationRecorder
import com.kattappa.assistant.integration.notifications.NotificationStore
import com.kattappa.assistant.integration.system.AndroidPackageChecker
import com.kattappa.assistant.integration.weather.AndroidDeviceLocation
import com.kattappa.assistant.integration.weather.CityGeocoder
import com.kattappa.assistant.integration.weather.PlaceSearch
import com.kattappa.assistant.integration.weather.DeviceLocation
import okhttp3.OkHttpClient
import com.kattappa.assistant.integration.system.AndroidSystemStatusReader
import com.kattappa.assistant.integration.system.PackageChecker
import com.kattappa.assistant.integration.system.SystemStatusReader
import com.kattappa.assistant.integration.text.IcuTransliterator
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

    @Provides
    @Singleton
    fun transliterator(): Transliterator = IcuTransliterator()

    @Provides
    @Singleton
    fun appCatalog(@ApplicationContext context: Context): AppCatalog = LauncherAppCatalog(context)

    @Provides
    @Singleton
    fun appIconLoader(@ApplicationContext context: Context): AppIconLoader = AndroidAppIconLoader(context)

    @Provides
    @Singleton
    fun contactDirectory(@ApplicationContext context: Context): ContactDirectory = AndroidContactDirectory(context)

    @Provides
    @Singleton
    fun calendarSource(@ApplicationContext context: Context): CalendarSource =
        AndroidCalendarSource(context, clock = System::currentTimeMillis, zone = { java.time.ZoneId.systemDefault() })

    @Provides
    @Singleton
    fun deviceLock(@ApplicationContext context: Context): DeviceLock = AndroidDeviceLock(context)

    @Provides
    @Singleton
    fun featureRequirements(@ApplicationContext context: Context, model: WakeWordModelStatus): FeatureRequirementsReader =
        FeatureRequirementsReader(context, modelInstalled = model::isInstalled)

    @Provides
    @Singleton
    fun notificationRecorder(@ApplicationContext context: Context, store: NotificationStore, gate: FeatureGate): NotificationRecorder =
        NotificationRecorder(store, gate, ownPackage = context.packageName)

    @Provides
    @Singleton
    fun assistRouter(@ApplicationContext context: Context, gate: FeatureGate): AssistRouter = AssistRouter(gate, context.packageName)

    @Provides
    @Singleton
    fun haptics(@ApplicationContext context: Context): Haptics = AndroidHaptics(context)

    @Provides
    @Singleton
    fun phoneControl(): com.kattappa.assistant.integration.phone.PhoneControl = com.kattappa.assistant.integration.phone.PhoneControlRegistry

    @Provides
    @Singleton
    fun deviceLocation(@ApplicationContext context: Context): DeviceLocation = AndroidDeviceLocation(context)

    @Provides
    @Singleton
    fun placeSearch(http: OkHttpClient): PlaceSearch = CityGeocoder(http)

    @Provides
    @Singleton
    fun actionExecutor(@ApplicationContext context: Context, packages: PackageChecker): ActionExecutor =
        AndroidActionExecutor(context, packages)
}
