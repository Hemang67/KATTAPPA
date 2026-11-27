package com.kattappa.assistant.feature.onboarding

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.core.designsystem.component.HudBackground
import com.kattappa.assistant.core.designsystem.component.HudButton
import com.kattappa.assistant.core.designsystem.component.HudHeader
import com.kattappa.assistant.core.designsystem.component.HudPanel
import com.kattappa.assistant.core.designsystem.component.HudSegmented
import com.kattappa.assistant.core.designsystem.theme.KattappaColors
import com.kattappa.assistant.domain.speech.SpeechAvailability
import com.kattappa.assistant.domain.speech.availabilityText
import com.kattappa.assistant.integration.system.SystemIntents
import com.kattappa.assistant.integration.system.rememberHomeRoleRequest

private data class StepCopy(val title: String, val why: String, val grant: String?)

private fun copyFor(step: OnboardingStep) = when (step) {
    OnboardingStep.Language -> StepCopy(
        "Language",
        "KATTAPPA talks with you in English, Hindi or Gujarati. You can change this any time in Settings or by saying “speak Gujarati”.",
        null,
    )
    OnboardingStep.Microphone -> StepCopy(
        "Microphone",
        "KATTAPPA listens only when you tap the core (or, later, when you turn on “Hey Kattappa”). Recordings are never stored.",
        "Allow microphone",
    )
    OnboardingStep.Speech -> StepCopy(
        "Offline speech",
        "KATTAPPA uses your phone's own speech recognition. When the language pack is on the phone, your voice never leaves it.",
        null,
    )
    OnboardingStep.Voice -> StepCopy(
        "Voice",
        "This is how KATTAPPA will sound. You can choose another voice and its depth in Settings › Voice Response.",
        null,
    )
    OnboardingStep.Contacts -> StepCopy(
        "Contacts",
        "So you can say “call Papa” or “message Meera”. KATTAPPA reads your contacts only to find the name you said; it never copies or uploads them. You can skip this and use numbers instead.",
        "Allow contacts",
    )
    OnboardingStep.Extras -> StepCopy(
        "Extras",
        "KATTAPPA can also tell you the weather, read today's calendar, read your latest messages, give a morning briefing and open when you hold the power button. " +
            "All of these are off. Each one asks for what it needs only when you turn it on in Settings, and does nothing until then.",
        null,
    )
    OnboardingStep.Notifications -> StepCopy(
        "Notifications",
        "Used to tell you when a KATTAPPA update is ready, and later for your morning briefing.",
        "Allow notifications",
    )
    OnboardingStep.HomeApp -> StepCopy(
        "Home app",
        "Make KATTAPPA your home screen: pressing Home shows the single core. You can switch back any time in Android Settings › Apps › Default apps.",
        "Set as Home app",
    )
    OnboardingStep.Updates -> StepCopy(
        "Updates",
        "KATTAPPA updates itself from its GitHub releases. Android needs your permission for KATTAPPA to install its own updates. Every update is checked against KATTAPPA's signing key first.",
        "Allow installing updates",
    )
    OnboardingStep.Summary -> StepCopy("All set", "Here is what is on. Anything you skipped can be turned on later in Settings.", null)
}

@Composable
fun OnboardingRoute(onFinished: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val finished by viewModel.finished.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.onResume() }
    val requestHomeRole = rememberHomeRoleRequest(onResult = viewModel::onResume)

    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose { }
    }
    LaunchedEffect(finished) { if (finished) onFinished() }
    BackHandler(enabled = state.step != OnboardingStep.Language, onBack = viewModel::back)

    OnboardingScreen(
        state = state,
        onLanguage = viewModel::setLanguage,
        onGrant = {
            when (state.step) {
                OnboardingStep.Microphone -> permission.launch(Manifest.permission.RECORD_AUDIO)
                OnboardingStep.Contacts -> permission.launch(Manifest.permission.READ_CONTACTS)
                OnboardingStep.Notifications ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        // Android 12 has no notification permission; the switch lives in app notification settings.
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    }
                OnboardingStep.HomeApp -> requestHomeRole()
                OnboardingStep.Updates -> context.startActivity(SystemIntents.manageUnknownSources(context))
                OnboardingStep.Language, OnboardingStep.Speech, OnboardingStep.Voice, OnboardingStep.Extras, OnboardingStep.Summary -> Unit
            }
        },
        onNext = viewModel::next,
        onSkip = viewModel::skip,
        onFinish = viewModel::finish,
        onDownloadSpeech = viewModel::downloadSpeech,
        onAllowOnlineSpeech = viewModel::allowOnlineSpeech,
        onPreviewVoice = viewModel::previewVoice,
    )
}

@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onLanguage: (AppLanguage) -> Unit,
    onGrant: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onFinish: () -> Unit,
    onDownloadSpeech: () -> Unit = {},
    onAllowOnlineSpeech: () -> Unit = {},
    onPreviewVoice: () -> Unit = {},
) {
    val copy = copyFor(state.step)
    HudBackground(showFloorRing = false) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState()),
        ) {
            HudHeader("SETUP ${state.step.ordinal + 1} / ${OnboardingStep.entries.size}", onBack = null)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Spacer(Modifier.height(24.dp))
                Text(copy.title.uppercase(), style = MaterialTheme.typography.headlineMedium, color = KattappaColors.cyan)
                Text(copy.why, style = MaterialTheme.typography.bodyLarge, color = KattappaColors.text)
                when (state.step) {
                    OnboardingStep.Language -> {
                        HudSegmented(AppLanguage.entries, state.language, { it.nativeName }, onLanguage, Modifier.fillMaxWidth())
                        HudButton("Continue", onNext)
                    }
                    OnboardingStep.Speech -> {
                        Text(
                            "${englishName(state.language)}: ${availabilityText(state.speechAvailability)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (state.satisfied) KattappaColors.cyan else KattappaColors.text,
                        )
                        when {
                            state.satisfied -> HudButton("Continue", onNext)
                            state.speechAvailability == SpeechAvailability.DownloadableOffline -> {
                                HudButton("Download offline speech", onDownloadSpeech)
                                TextButton(onClick = onSkip) { Text("Skip for now", color = KattappaColors.muted) }
                            }
                            state.speechAvailability == SpeechAvailability.OnlineOnly -> {
                                Text(
                                    "Your voice for ${englishName(state.language)} commands would be sent to Google to be recognised.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = KattappaColors.muted,
                                )
                                HudButton("Allow Google online recognition", onAllowOnlineSpeech)
                                TextButton(onClick = onSkip) { Text("Skip for now", color = KattappaColors.muted) }
                            }
                            else -> HudButton("Continue", onNext)
                        }
                    }
                    OnboardingStep.Voice -> {
                        HudButton("▶ Preview", onPreviewVoice)
                        HudButton("Continue", onNext)
                    }
                    OnboardingStep.Extras -> HudButton("Continue", onNext)
                    OnboardingStep.Summary -> {
                        state.summary.forEach { (label, on) -> SummaryRow(label, on) }
                        HudButton("Start KATTAPPA", onFinish)
                    }
                    else -> if (state.satisfied) {
                        Text("Done ✓", style = MaterialTheme.typography.titleMedium, color = KattappaColors.cyan)
                        HudButton("Continue", onNext)
                    } else {
                        HudButton(copy.grant.orEmpty(), onGrant)
                        TextButton(onClick = onSkip) { Text("Skip for now", color = KattappaColors.muted) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, on: Boolean) {
    HudPanel(
        title = label,
        subtitle = if (on) "On" else "Off — turn on later in Settings",
        icon = null,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (on) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    contentDescription = if (on) "On" else "Off",
                    tint = if (on) KattappaColors.cyan else KattappaColors.muted,
                )
            }
        },
    )
}
