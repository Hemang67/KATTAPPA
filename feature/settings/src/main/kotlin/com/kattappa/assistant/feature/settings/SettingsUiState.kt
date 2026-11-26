package com.kattappa.assistant.feature.settings

import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.updater.UpdateUiState

data class SettingsUiState(
    val language: AppLanguage,
    val messagingApp: MessagingApp,
    /** Installed choices plus the saved one even if it was uninstalled (shown as "not installed"). */
    val messagingOptions: List<MessagingApp>,
    val installedMessagingApps: List<MessagingApp>,
    val isDefaultHome: Boolean,
    val versionName: String,
    val update: UpdateUiState,
    val autoCheck: Boolean,
)

/** One line describing the updater's real state. */
fun updateStatusText(u: UpdateUiState, formatTime: (Long) -> String): String = when (u) {
    UpdateUiState.NotConfigured -> "Update source not configured"
    is UpdateUiState.Idle -> u.lastCheckedMillis?.let { "Last checked ${formatTime(it)}" } ?: "Not checked yet"
    UpdateUiState.Checking -> "Checking GitHub…"
    is UpdateUiState.UpToDate -> "Up to date · checked ${formatTime(u.lastCheckedMillis)}"
    is UpdateUiState.Available -> "Version ${u.info.version} is available"
    is UpdateUiState.Downloading -> "Downloading… ${(u.progress * 100).toInt()}%"
    UpdateUiState.Verifying -> "Verifying download…"
    UpdateUiState.Installing -> "Installing… confirm if Android asks"
    UpdateUiState.NeedsInstallPermission -> "Allow KATTAPPA to install updates"
    is UpdateUiState.Failed -> u.reason
}
