package com.kattappa.assistant.di

import com.kattappa.assistant.BuildConfig
import com.kattappa.assistant.core.common.DeveloperTools
import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.domain.AssistantEngine
import com.kattappa.assistant.domain.command.AliasStore
import com.kattappa.assistant.domain.command.AppCatalog
import com.kattappa.assistant.domain.command.AppResolver
import com.kattappa.assistant.domain.command.ContactDirectory
import com.kattappa.assistant.domain.command.ContactResolver
import com.kattappa.assistant.domain.engine.AssistantSettingsView
import com.kattappa.assistant.domain.engine.RuleAssistantEngine
import com.kattappa.assistant.domain.text.NameMatcher
import com.kattappa.assistant.domain.text.Transliterator
import com.kattappa.assistant.feature.launcher.Capabilities
import com.kattappa.assistant.feature.launcher.UpdateCheckRunner
import com.kattappa.assistant.updater.UpdateConfig
import com.kattappa.assistant.updater.UpdateController
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun updateConfig(): UpdateConfig = UpdateConfig(
        repo = BuildConfig.UPDATE_REPO,
        apiBaseUrl = BuildConfig.UPDATE_API_BASE,
        currentVersionName = BuildConfig.VERSION_NAME,
        currentVersionCode = BuildConfig.VERSION_CODE,
        pinnedCertSha256 = BuildConfig.UPDATE_CERT_SHA256.ifBlank { null },
    )

    /** The rule-based assistant: understands EN/HI/GU commands, asks when unsure, never guesses a call. */
    @Provides
    @Singleton
    fun assistantEngine(
        catalog: AppCatalog,
        directory: ContactDirectory,
        aliases: AliasStore,
        transliterator: Transliterator,
        settings: SettingsRepository,
    ): AssistantEngine {
        val matcher = NameMatcher(transliterator)
        return RuleAssistantEngine(
            apps = AppResolver(catalog, aliases, matcher),
            contacts = ContactResolver(directory, aliases, matcher),
            aliases = aliases,
            matcher = matcher,
            settings = {
                val s = settings.settings.first()
                AssistantSettingsView(s.language, s.messagingApp, s.directCall)
            },
            clock = System::currentTimeMillis,
            today = { LocalDateTime.now() },
        )
    }

    @Provides
    fun updateCheckRunner(updates: UpdateController): UpdateCheckRunner = UpdateCheckRunner { updates.checkNow() }

    /** Phase 2: tap-to-speak works; the wake word (phase 5) and power button (phase 4) don't yet. */
    @Provides
    fun capabilities(): Capabilities = Capabilities(voiceInput = true, wakeWord = false, powerButton = false)

    /** The phrase test and other developer tools exist only in debug builds. */
    @Provides
    fun developerTools(): DeveloperTools = DeveloperTools(enabled = BuildConfig.DEBUG)
}
