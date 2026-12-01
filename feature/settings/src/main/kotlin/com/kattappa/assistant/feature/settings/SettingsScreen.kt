package com.kattappa.assistant.feature.settings

import android.Manifest
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.core.designsystem.component.HudBackground
import com.kattappa.assistant.core.designsystem.component.HudButton
import com.kattappa.assistant.core.designsystem.component.HudHeader
import com.kattappa.assistant.core.designsystem.component.HudPanel
import com.kattappa.assistant.core.designsystem.component.HudSwitch
import com.kattappa.assistant.core.designsystem.component.fadeTopEdge
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.integration.system.SystemIntents
import com.kattappa.assistant.integration.system.rememberHomeRoleRequest
import com.kattappa.assistant.updater.UpdateUiState
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenPhraseTest: () -> Unit = {},
    onOpenHomeScreen: () -> Unit = {},
    onOpenLockScreen: () -> Unit = {},
    onOpenNames: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val requestHomeRole = rememberHomeRoleRequest(onResult = viewModel::onResume)
    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose { }
    }
    val featurePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), viewModel::onFeaturePermissionResult)
    LaunchedEffect(viewModel) {
        viewModel.featureEvents.collect { event ->
            when (event) {
                is FeatureSetupEvent.RequestPermission -> featurePermission.launch(event.permission)
                FeatureSetupEvent.OpenNotificationAccess ->
                    runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                FeatureSetupEvent.OpenAccessibilitySettings ->
                    runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                FeatureSetupEvent.OpenDefaultAssistant ->
                    runCatching { context.startActivity(SystemIntents.defaultAssistantSettings()) }
                FeatureSetupEvent.RequestBatteryExemption -> runCatching {
                    context.startActivity(
                        Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + context.packageName)),
                    )
                }
            }
        }
    }
    val featureActions = FeatureActions(
        onToggle = viewModel::onFeatureToggle,
        onChangePlace = viewModel::changePlace,
        onCancelPlace = viewModel::cancelPlaceChooser,
        onSearchCity = viewModel::searchCity,
        onChoosePlace = viewModel::choosePlace,
        onUseMyLocation = viewModel::useMyLocation,
        onBriefingTime = viewModel::setBriefingTime,
        onBriefingSource = viewModel::toggleBriefingSource,
        onBriefingSpeak = viewModel::setBriefingSpeak,
        onSensitivity = viewModel::setWakeWordSensitivity,
        onAddPhrase = viewModel::addPhrase,
        onRemovePhrase = viewModel::removePhrase,
        onDismissWakeMessage = viewModel::dismissWakeWordMessage,
        onCancelModel = viewModel::cancelModelDownload,
        onDeleteModel = viewModel::deleteModel,
        onBatteryExemption = viewModel::requestBatteryExemption,
        onTeach = viewModel::teachPronunciation,
        onApplyWallpaper = viewModel::applyWallpaper,
        onRemoveWallpaper = viewModel::removeWallpaper,
        onDismissWallpaper = viewModel::dismissWallpaperStatus,
        onOnlyMyVoice = viewModel::setOnlyMyVoice,
        onStrictness = viewModel::setOnlyMyVoiceStrictness,
        onReEnrol = viewModel::startEnrolment,
        onDeleteMyVoice = viewModel::deleteMyVoice,
        onCancelEnrolment = viewModel::cancelEnrolment,
        onDismissEnrolment = viewModel::dismissEnrolment,
        onCancelSpeakerDownload = viewModel::cancelSpeakerDownload,
        onSimulateWakeWord = viewModel::simulateWakeWord,
        onCancelTeaching = viewModel::cancelTeaching,
        onDismissTeaching = viewModel::dismissTeaching,
        onForgetLearned = viewModel::forgetLearnedPronunciations,
    )
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.onResume() }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.onContactsPermissionResult()
    }
    val callPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), viewModel::onCallPermissionResult)
    val contactActions = ContactActions(
        onAllowContacts = { contactsPermission.launch(Manifest.permission.READ_CONTACTS) },
        onDirectCall = { on ->
            if (on && !state.callPhoneGranted) callPermission.launch(Manifest.permission.CALL_PHONE) else viewModel.setDirectCall(on)
        },
        onOpenNames = onOpenNames,
    )
    val voiceActions = VoiceActions(
        onSelectVoice = viewModel::selectVoice,
        onDepth = viewModel::setDepth,
        onPreview = viewModel::previewVoice,
        onInstallVoices = {
            runCatching {
                context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        },
        onDownload = viewModel::downloadSpeech,
        onConsent = viewModel::setOnlineConsent,
        onOpenPhraseTest = onOpenPhraseTest,
    )
    SettingsScreen(
        voiceActions = voiceActions,
        contactActions = contactActions,
        featureActions = featureActions,
        state = state,
        onBack = onBack,
        onOpenHomeScreen = onOpenHomeScreen,
        onOpenLockScreen = onOpenLockScreen,
        statusActions = StatusActions(
            onSetHome = requestHomeRole,
            onAllowMicrophone = { micPermission.launch(Manifest.permission.RECORD_AUDIO) },
            onDownloadSpeech = { voiceActions.onDownload(AppLanguage.ENGLISH) },
            onAllowOnline = { voiceActions.onConsent(AppLanguage.ENGLISH, true) },
        ),
        onMessagingApp = viewModel::setMessagingApp,
        onSetHome = requestHomeRole,
        onAutoCheck = viewModel::setAutoCheck,
        onCheckNow = viewModel::checkForUpdates,
        onInstall = viewModel::installUpdate,
        onAllowInstalls = { context.startActivity(SystemIntents.manageUnknownSources(context)) },
        onOpenLicenses = onOpenLicenses,
    )
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onMessagingApp: (MessagingApp) -> Unit,
    onSetHome: () -> Unit,
    onAutoCheck: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onInstall: () -> Unit,
    onAllowInstalls: () -> Unit,
    onOpenLicenses: () -> Unit,
    voiceActions: VoiceActions = VoiceActions(),
    contactActions: ContactActions = ContactActions(),
    featureActions: FeatureActions = FeatureActions(),
    statusActions: StatusActions = StatusActions(),
    onOpenHomeScreen: () -> Unit = {},
    onOpenLockScreen: () -> Unit = {},
) {
    HudBackground(showFloorRing = false) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            HudHeader("KATTAPPA SETTINGS", onBack = onBack)
            LazyColumn(
                Modifier.fillMaxSize().fadeTopEdge(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val statusItems = settingsStatus(state.isDefaultHome, state.microphoneGranted, state.speech)
                if (statusItems.isNotEmpty()) item { StatusPanel(statusItems, statusActions) }
                item { SectionLabel("APPEARANCE") }
                item { AppearanceLink("Home screen", state.homeTheme.label, home = true, onClick = onOpenHomeScreen) }
                item { AppearanceLink("Lock screen", state.lockTheme.label, home = false, onClick = onOpenLockScreen) }
                item { MessagingPanel(state, onMessagingApp) }
                item { ContactsPanel(state, contactActions) }
                item { SectionLabel("ASSISTANT FEATURES · ALL OFF UNTIL YOU TURN THEM ON") }
                items(state.features) { row -> AssistantFeaturePanel(state, row, featureActions) }
                item { OnlyMyVoicePanel(state, featureActions) }
                item { VoiceResponsePanel(state, voiceActions) }
                item { SpeechPrivacyPanel(state, voiceActions) }
                item { HomePanel(state.isDefaultHome, onSetHome) }
                item { UpdatesPanel(state, onAutoCheck, onCheckNow, onInstall, onAllowInstalls) }
                item { AboutPanel(state.versionName, onOpenLicenses) }
                if (state.developerTools) item { DeveloperPanel(state, voiceActions.onOpenPhraseTest, featureActions.onSimulateWakeWord) }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, color = KattappaColors.cyan)
}

@Composable
private fun MessagingPanel(state: SettingsUiState, onSelect: (MessagingApp) -> Unit) {
    HudPanel("Preferred Messaging App", "Default app for “send a message”", Icons.AutoMirrored.Filled.Chat) {
        Spacer(Modifier.height(8.dp))
        state.messagingOptions.forEach { app ->
            val selected = app == state.messagingApp
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(app) })
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = selected,
                    onClick = null,
                    colors = RadioButtonDefaults.colors(selectedColor = KattappaColors.cyan, unselectedColor = KattappaColors.muted),
                )
                val suffix = if (app in state.installedMessagingApps) "" else " (not installed)"
                Text(app.displayName + suffix, style = MaterialTheme.typography.bodyLarge, color = KattappaColors.text)
            }
        }
    }
}

@Composable
private fun HomePanel(isDefaultHome: Boolean, onSetHome: () -> Unit) {
    HudPanel(
        title = "Home app",
        subtitle = if (isDefaultHome) "KATTAPPA is your Home app" else "Another app is your Home app",
        icon = Icons.Filled.Home,
        trailing = {
            if (isDefaultHome) {
                Icon(Icons.Filled.CheckCircle, contentDescription = "Set", tint = KattappaColors.cyan)
            } else {
                HudButton("Set as Home app", onSetHome, warning = true)
            }
        },
    )
}

@Composable
private fun UpdatesPanel(
    state: SettingsUiState,
    onAutoCheck: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onInstall: () -> Unit,
    onAllowInstalls: () -> Unit,
) {
    val update = state.update
    HudPanel("Updates", "Version ${state.versionName}", Icons.Filled.SystemUpdate) {
        if (update != UpdateUiState.NotConfigured) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Check every day", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = KattappaColors.text)
                HudSwitch(state.autoCheck, onAutoCheck)
            }
        }
        Text(
            updateStatusText(update, ::formatTime),
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = if (update is UpdateUiState.Failed || update is UpdateUiState.NeedsInstallPermission) {
                KattappaColors.warning
            } else {
                KattappaColors.muted
            },
        )
        if (update is UpdateUiState.Downloading) {
            LinearProgressIndicator(
                progress = { update.progress },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                color = KattappaColors.cyan,
                trackColor = KattappaColors.cyan.copy(alpha = 0.15f),
            )
        }
        if (update is UpdateUiState.Available && update.info.notes.isNotBlank()) {
            Text(
                update.info.notes,
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = KattappaColors.text,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val action: Pair<String, () -> Unit>? = when (update) {
            is UpdateUiState.Available -> "Install ${update.info.version}" to onInstall
            UpdateUiState.NeedsInstallPermission -> "Allow installs" to onAllowInstalls
            is UpdateUiState.Idle, is UpdateUiState.UpToDate, is UpdateUiState.Failed -> "Check now" to onCheckNow
            else -> null
        }
        if (action != null) {
            Spacer(Modifier.height(8.dp))
            HudButton(action.first, action.second)
        }
        if (update == UpdateUiState.NeedsInstallPermission) {
            Text(
                "After allowing, come back and tap Install again.",
                style = MaterialTheme.typography.bodyMedium,
                color = KattappaColors.muted,
            )
            HudButton("Install", onInstall)
        }
    }
}

@Composable
private fun AboutPanel(versionName: String, onOpenLicenses: () -> Unit) {
    HudPanel("About KATTAPPA", "Version $versionName · One button. One voice. Complete assistance.", Icons.Filled.Info) {
        Text(
            "Open-source licences",
            Modifier.padding(top = 8.dp).clickable(onClick = onOpenLicenses),
            style = MaterialTheme.typography.labelLarge,
            color = KattappaColors.cyan,
        )
    }
}

private fun formatTime(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
