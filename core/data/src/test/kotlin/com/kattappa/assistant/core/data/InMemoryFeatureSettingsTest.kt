package com.kattappa.assistant.core.data

class InMemoryFeatureSettingsTest : FeatureSettingsContract() {
    override suspend fun <T> withRepo(block: suspend (SettingsRepository) -> T): T = block(InMemorySettingsRepository())
}
