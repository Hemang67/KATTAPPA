package com.kattappa.assistant.domain.engine

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.AppLanguage.ENGLISH
import com.kattappa.assistant.core.testing.FakeAliasStore
import com.kattappa.assistant.core.testing.FakeAppCatalog
import com.kattappa.assistant.core.testing.FakeContactDirectory
import com.kattappa.assistant.core.testing.fakeFeatures
import com.kattappa.assistant.domain.ActionResult
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.Phrases
import com.kattappa.assistant.domain.Utterance
import com.kattappa.assistant.domain.command.AppResolver
import com.kattappa.assistant.domain.command.BrightnessChange
import com.kattappa.assistant.domain.command.ContactResolver
import com.kattappa.assistant.domain.command.GlobalPhoneAction
import com.kattappa.assistant.domain.command.MediaKey
import com.kattappa.assistant.domain.command.SystemPanel
import com.kattappa.assistant.domain.feature.AssistantFeature
import com.kattappa.assistant.domain.feature.NotificationItem
import com.kattappa.assistant.domain.text.Icu4jTransliterator
import com.kattappa.assistant.domain.text.NameMatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.LocalDateTime

class PhoneControlEngineTest {
    private val matcher = NameMatcher(Icu4jTransliterator)
    private val aliases = FakeAliasStore()
    private val features = fakeFeatures()
    private val engine = RuleAssistantEngine(
        apps = AppResolver(FakeAppCatalog(emptyList(), emptyMap()), aliases, matcher),
        contacts = ContactResolver(FakeContactDirectory(emptyList()), aliases, matcher),
        aliases = aliases,
        matcher = matcher,
        settings = { AssistantSettingsView(ENGLISH, com.kattappa.assistant.core.common.MessagingApp.WHATSAPP, directCall = false) },
        clock = { 1_000_000L },
        today = { LocalDateTime.of(2026, 11, 27, 18, 30) },
        features = features.services,
    )

    private suspend fun say(text: String) = engine.handle(Utterance(listOf(text), ENGLISH))!!

    @Test fun lockMyPhone_whenPhoneLockIsOff_saysSo_andDoesNothing() = runTest {
        val reply = say("lock my phone")
        assertThat(reply.text).isEqualTo(Phrases.featureOff(AssistantFeature.PhoneLock, ENGLISH))
        assertThat(reply.action).isEqualTo(AssistantAction.None)
    }

    @Test fun lockMyPhone_whenOn_locks() = runTest {
        features.on += AssistantFeature.PhoneLock
        assertThat(say("lock my phone").action).isEqualTo(AssistantAction.PhoneAction(GlobalPhoneAction.Lock))
    }

    @Test fun screenshot_needsPhoneLockToo() = runTest {
        assertThat(say("take a screenshot").action).isEqualTo(AssistantAction.None)
        features.on += AssistantFeature.PhoneLock
        assertThat(say("take a screenshot").action).isEqualTo(AssistantAction.PhoneAction(GlobalPhoneAction.Screenshot))
    }

    @Test fun brightnessMediaAndBattery_becomeActions() = runTest {
        assertThat(say("brightness up").action).isEqualTo(AssistantAction.Brightness(BrightnessChange.Up))
        assertThat(say("next song").action).isEqualTo(AssistantAction.Media(MediaKey.Next))
        assertThat(say("battery level").action).isEqualTo(AssistantAction.BatteryLevel)
    }

    @Test fun hotspot_isOpened_andNeverClaimedToBeOn() = runTest {
        val reply = say("turn on hotspot")
        assertThat(reply.action).isEqualTo(AssistantAction.OpenSystemSettings(SystemPanel.Hotspot))
        val text = engine.describe(reply.action, ActionResult.HandedOff, ENGLISH).text
        assertThat(text).isEqualTo("Opening hotspot settings.")
        assertThat(text.lowercase()).doesNotContain("hotspot on")
    }

    @Test fun otherPanels_saySoToo() {
        for ((panel, word) in listOf(SystemPanel.WiFi to "Wi-Fi", SystemPanel.Bluetooth to "Bluetooth", SystemPanel.Airplane to "airplane mode", SystemPanel.Nfc to "NFC", SystemPanel.Location to "location")) {
            val text = engine.describe(AssistantAction.OpenSystemSettings(panel), ActionResult.HandedOff, ENGLISH).text
            assertThat(text).isEqualTo("Opening $word settings.")
        }
    }

    @Test fun brightness_withoutPermission_asksForIt() {
        val text = engine.describe(AssistantAction.Brightness(BrightnessChange.Up), ActionResult.NeedsPermission("write_settings"), ENGLISH).text
        assertThat(text).contains("change settings")
    }

    @Test fun batteryLevel_isSpokenFromTheResult() {
        val text = engine.describe(AssistantAction.BatteryLevel, ActionResult.Value("82"), ENGLISH).text
        assertThat(text).isEqualTo("Battery is at 82 percent.")
    }

    @Test fun lockWithoutTheService_saysWhatToDo() {
        val text = engine.describe(AssistantAction.PhoneAction(GlobalPhoneAction.Lock), ActionResult.Unavailable, ENGLISH).text
        assertThat(text).contains("Phone lock")
    }

    @Test fun notificationBrief_isReadLoud_notTheBriefing() = runTest {
        features.on += AssistantFeature.Notifications
        features.notifications.items = listOf(
            NotificationItem("WhatsApp", "Harsh", "hi", 4), NotificationItem("WhatsApp", "Harsh", "ok", 3),
            NotificationItem("WhatsApp", "Papa", "call", 2), NotificationItem("Gmail", null, "Invoice", 1),
        )
        val reply = say("notification brief")
        assertThat(reply.text).isEqualTo("You have 4 notifications: 3 from WhatsApp, 1 from Gmail.")
        assertThat(reply.loud).isTrue()
    }
}
