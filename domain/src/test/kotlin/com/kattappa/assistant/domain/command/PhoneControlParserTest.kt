package com.kattappa.assistant.domain.command

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** Phase 6c: everyday phone controls, and the notification brief. */
class PhoneControlParserTest {
    private fun p(text: String) = CommandParser.parse(text)

    @Test fun lockThePhone() {
        for (s in listOf("lock my phone", "lock the phone", "lock screen", "lock it", "Lock my phone please")) {
            assertThat(p(s)).isEqualTo(Command.PhoneAction(GlobalPhoneAction.Lock))
        }
    }

    @Test fun unlockIsNotLock() {
        assertThat(p("unlock the phone")).isNotEqualTo(Command.PhoneAction(GlobalPhoneAction.Lock))
    }

    @Test fun brightness() {
        assertThat(p("brightness up")).isEqualTo(Command.Brightness(BrightnessChange.Up))
        assertThat(p("increase brightness")).isEqualTo(Command.Brightness(BrightnessChange.Up))
        assertThat(p("make it brighter")).isEqualTo(Command.Brightness(BrightnessChange.Up))
        assertThat(p("brightness down")).isEqualTo(Command.Brightness(BrightnessChange.Down))
        assertThat(p("dim the screen")).isEqualTo(Command.Brightness(BrightnessChange.Down))
        assertThat(p("maximum brightness")).isEqualTo(Command.Brightness(BrightnessChange.Max))
        assertThat(p("minimum brightness")).isEqualTo(Command.Brightness(BrightnessChange.Min))
    }

    @Test fun media() {
        for (s in listOf("pause", "play", "pause the music", "play the music", "resume music")) {
            assertThat(p(s)).isEqualTo(Command.Media(MediaKey.PlayPause))
        }
        assertThat(p("next song")).isEqualTo(Command.Media(MediaKey.Next))
        assertThat(p("previous song")).isEqualTo(Command.Media(MediaKey.Previous))
        assertThat(p("skip this track")).isEqualTo(Command.Media(MediaKey.Next))
    }

    @Test fun playStoreIsStillAnApp() {
        assertThat(p("open play store")).isEqualTo(Command.OpenApp("play store"))
    }

    @Test fun battery() {
        assertThat(p("battery level")).isEqualTo(Command.BatteryLevel)
        assertThat(p("how much battery is left")).isEqualTo(Command.BatteryLevel)
        assertThat(p("what is my battery percentage")).isEqualTo(Command.BatteryLevel)
    }

    @Test fun screenshotShadeAndQuickSettings() {
        assertThat(p("take a screenshot")).isEqualTo(Command.PhoneAction(GlobalPhoneAction.Screenshot))
        assertThat(p("open quick settings")).isEqualTo(Command.PhoneAction(GlobalPhoneAction.QuickSettings))
        assertThat(p("pull down the notification shade")).isEqualTo(Command.PhoneAction(GlobalPhoneAction.Notifications))
        assertThat(p("show notifications")).isEqualTo(Command.PhoneAction(GlobalPhoneAction.Notifications))
    }

    @Test fun readingNotificationsStaysReading() {
        assertThat(p("what messages arrived")).isEqualTo(Command.ReadNotifications(null))
        assertThat(p("read my notifications")).isEqualTo(Command.ReadNotifications(null))
    }

    @Test fun notificationBrief_readsNotifications_notTheBriefing() {
        for (s in listOf("notification brief", "notifications briefing", "brief my notifications", "give me a notification brief")) {
            assertThat(p(s)).isEqualTo(Command.ReadNotifications(null))
        }
        assertThat(p("give me today's briefing")).isEqualTo(Command.Briefing)
        assertThat(p("today's brief")).isEqualTo(Command.Briefing)
    }

    @Test fun panelsAreOpened() {
        assertThat(p("turn on hotspot")).isEqualTo(Command.OpenSystemSettings(SystemPanel.Hotspot))
        assertThat(p("open hotspot settings")).isEqualTo(Command.OpenSystemSettings(SystemPanel.Hotspot))
        assertThat(p("turn off wifi")).isEqualTo(Command.OpenSystemSettings(SystemPanel.WiFi))
        assertThat(p("turn on bluetooth")).isEqualTo(Command.OpenSystemSettings(SystemPanel.Bluetooth))
        assertThat(p("airplane mode")).isEqualTo(Command.OpenSystemSettings(SystemPanel.Airplane))
        assertThat(p("turn on NFC")).isEqualTo(Command.OpenSystemSettings(SystemPanel.Nfc))
        assertThat(p("location settings")).isEqualTo(Command.OpenSystemSettings(SystemPanel.Location))
        assertThat(p("open wifi settings")).isEqualTo(Command.OpenSystemSettings(SystemPanel.WiFi))
    }

    @Test fun existingCommandsAreUnchanged() {
        assertThat(p("volume up")).isEqualTo(Command.Volume(VolumeChange.Up))
        assertThat(p("turn on the flashlight")).isEqualTo(Command.Flashlight(true))
        assertThat(p("what's the weather")).isEqualTo(Command.Weather)
        assertThat(p("call Harsh")).isEqualTo(Command.Call("harsh"))
        assertThat(p("open settings")).isEqualTo(Command.OpenKattappaSettings)
        assertThat(p("open call of duty")).isEqualTo(Command.OpenApp("call of duty"))
    }
}
