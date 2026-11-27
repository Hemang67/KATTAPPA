package com.kattappa.assistant.di

import com.kattappa.assistant.BuildConfig
import com.kattappa.assistant.core.common.DeveloperTools
import com.kattappa.assistant.domain.ActionExecutor
import com.kattappa.assistant.domain.ActionResult
import com.kattappa.assistant.domain.AssistantEngine
import com.kattappa.assistant.domain.EchoAssistantEngine
import com.kattappa.assistant.feature.launcher.Capabilities
import com.kattappa.assistant.updater.UpdateConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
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

    /** Phase 1: a labelled stub. Phase 3 binds the real rule-based engine here. */
    @Provides
    @Singleton
    fun assistantEngine(): AssistantEngine = EchoAssistantEngine()

    // Placeholder until the Android executor lands: reports honestly that nothing was done.
    @Provides
    @Singleton
    fun actionExecutor(): ActionExecutor = ActionExecutor { ActionResult.Unavailable }

    /** Phase 2: tap-to-speak works; the wake word (phase 5) and power button (phase 4) don't yet. */
    @Provides
    fun capabilities(): Capabilities = Capabilities(voiceInput = true, wakeWord = false, powerButton = false)

    /** The phrase test and other developer tools exist only in debug builds. */
    @Provides
    fun developerTools(): DeveloperTools = DeveloperTools(enabled = BuildConfig.DEBUG)
}
