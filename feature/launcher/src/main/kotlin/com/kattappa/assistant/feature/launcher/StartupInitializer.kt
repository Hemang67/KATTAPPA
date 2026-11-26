package com.kattappa.assistant.feature.launcher

import com.kattappa.assistant.core.data.SettingsRepository
import com.kattappa.assistant.integration.system.SystemStatusReader
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The real work behind the splash screen. Runs once per process: pressing Home later never
 * shows the splash again. Each step is genuine — there is no fake progress.
 */
@Singleton
class StartupInitializer @Inject constructor(
    private val settings: SettingsRepository,
    private val status: SystemStatusReader,
) {
    val steps: List<String> = listOf("Loading settings", "Checking permissions")

    var alreadyDone: Boolean = false
        private set

    suspend fun run(onStep: (Int) -> Unit) {
        if (alreadyDone) return
        onStep(0)
        settings.settings.first()
        onStep(1)
        status.read()
        alreadyDone = true
    }
}
