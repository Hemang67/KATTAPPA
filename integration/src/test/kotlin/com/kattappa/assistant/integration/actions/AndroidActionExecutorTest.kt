package com.kattappa.assistant.integration.actions

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.provider.AlarmClock
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.ActionResult
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.command.ClockTime
import com.kattappa.assistant.domain.command.SystemPanel
import com.kattappa.assistant.domain.command.VolumeChange
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowCameraCharacteristics

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AndroidActionExecutorTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val installed = mutableSetOf<String>()
    private val executor = AndroidActionExecutor(app, packages = { it in installed })

    /** Intents that nothing on the phone can handle throw, exactly like a real phone. */
    private fun nothingHandlesIntents() = shadowOf(app).checkActivities(true)

    private fun nothingStarted() = assertThat(shadowOf(app).nextStartedActivity).isNull()

    private fun started(): Intent = shadowOf(app).nextStartedActivity!!

    // ---- apps

    @Test fun openApp_launchesTheExactActivity() = runTest {
        installed += "com.example.notes"
        val result = executor.execute(AssistantAction.OpenApp("com.example.notes", "com.example.notes.Main", "Notes"))
        assertThat(result).isEqualTo(ActionResult.Done)
        val intent = started()
        assertThat(intent.component!!.packageName).isEqualTo("com.example.notes")
        assertThat(intent.component!!.className).isEqualTo("com.example.notes.Main")
        assertThat(intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK).isNotEqualTo(0)
    }

    @Test fun openApp_removedSinceTheListWasBuilt_isNotInstalled() = runTest {
        val result = executor.execute(AssistantAction.OpenApp("com.gone", "com.gone.Main", "Gone"))
        assertThat(result).isEqualTo(ActionResult.NotInstalled("Gone"))
        nothingStarted()
    }

    @Test fun openApp_whenTheStartFails_isNotInstalled_notACrash() = runTest {
        installed += "com.example.notes"
        nothingHandlesIntents()
        val result = executor.execute(AssistantAction.OpenApp("com.example.notes", "com.example.notes.Main", "Notes"))
        assertThat(result).isEqualTo(ActionResult.NotInstalled("Notes"))
    }

    // ---- calls

    @Test fun dial_opensTheDiallerWithTheNumber_andHandsOff() = runTest {
        val result = executor.execute(AssistantAction.Dial("+919876543210", "Papa"))
        assertThat(result).isEqualTo(ActionResult.HandedOff)
        val intent = started()
        assertThat(intent.action).isEqualTo(Intent.ACTION_DIAL)
        assertThat(intent.data.toString()).isEqualTo("tel:+919876543210")
    }

    @Test fun callNow_withoutPermission_asksForIt_andDoesNotCall() = runTest {
        val result = executor.execute(AssistantAction.CallNow("+919876543210", "Papa"))
        assertThat(result).isEqualTo(ActionResult.NeedsPermission(Manifest.permission.CALL_PHONE))
        nothingStarted()
    }

    @Test fun callNow_withPermission_placesTheCall() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.CALL_PHONE)
        val result = executor.execute(AssistantAction.CallNow("+919876543210", "Papa"))
        assertThat(result).isEqualTo(ActionResult.Done)
        assertThat(started().action).isEqualTo(Intent.ACTION_CALL)
    }

    @Test fun callNow_withPermission_butNoPhoneApp_failsHonestly() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.CALL_PHONE)
        nothingHandlesIntents()
        assertThat(executor.execute(AssistantAction.CallNow("+919876543210", "Papa"))).isInstanceOf(ActionResult.Failed::class.java)
    }

    // ---- messages

    @Test fun sms_prefillsTheBody_andHandsOff() = runTest {
        val result = executor.execute(AssistantAction.Sms("+919876543210", "On my way", "Papa"))
        assertThat(result).isEqualTo(ActionResult.HandedOff)
        val intent = started()
        assertThat(intent.action).isEqualTo(Intent.ACTION_SENDTO)
        assertThat(intent.data.toString()).startsWith("smsto:")
        assertThat(intent.getStringExtra("sms_body")).isEqualTo("On my way")
    }

    @Test fun sms_withNothingToHandleIt_isNotInstalled() = runTest {
        nothingHandlesIntents()
        assertThat(executor.execute(AssistantAction.Sms("+919876543210", "x", "Papa"))).isEqualTo(ActionResult.NotInstalled("SMS"))
    }

    @Test fun whatsApp_buildsTheClickToChatLink_forTheRightPackage() = runTest {
        installed += "com.whatsapp"
        val result = executor.execute(AssistantAction.WhatsApp("+919876543210", "Hi there & more", "Papa", business = false))
        assertThat(result).isEqualTo(ActionResult.HandedOff)
        val intent = started()
        assertThat(intent.action).isEqualTo(Intent.ACTION_VIEW)
        assertThat(intent.`package`).isEqualTo("com.whatsapp")
        val uri = intent.data!!
        assertThat(uri.host).isEqualTo("api.whatsapp.com")
        assertThat(uri.getQueryParameter("phone")).isEqualTo("919876543210")
        assertThat(uri.getQueryParameter("text")).isEqualTo("Hi there & more")
        assertThat(uri.toString()).doesNotContain("& more")
    }

    @Test fun whatsAppBusiness_usesItsOwnPackage() = runTest {
        installed += "com.whatsapp.w4b"
        executor.execute(AssistantAction.WhatsApp("+919876543210", "Hi", "Papa", business = true))
        assertThat(started().`package`).isEqualTo("com.whatsapp.w4b")
    }

    @Test fun whatsApp_withoutABody_hasNoTextParameter() = runTest {
        installed += "com.whatsapp"
        executor.execute(AssistantAction.WhatsApp("+919876543210", null, "Papa", business = false))
        assertThat(started().data!!.getQueryParameter("text")).isNull()
    }

    @Test fun whatsApp_notInstalled_isReported_andNothingStarts() = runTest {
        val result = executor.execute(AssistantAction.WhatsApp("+919876543210", "Hi", "Papa", business = false))
        assertThat(result).isEqualTo(ActionResult.NotInstalled("WhatsApp"))
        nothingStarted()
        val business = executor.execute(AssistantAction.WhatsApp("+919876543210", "Hi", "Papa", business = true))
        assertThat(business).isEqualTo(ActionResult.NotInstalled("WhatsApp Business"))
    }

    @Test fun telegram_sharesTheTextToTelegram() = runTest {
        installed += "org.telegram.messenger"
        val result = executor.execute(AssistantAction.TelegramShare("Hello", "Papa"))
        assertThat(result).isEqualTo(ActionResult.HandedOff)
        val intent = started()
        assertThat(intent.action).isEqualTo(Intent.ACTION_SEND)
        assertThat(intent.`package`).isEqualTo("org.telegram.messenger")
        assertThat(intent.getStringExtra(Intent.EXTRA_TEXT)).isEqualTo("Hello")
    }

    @Test fun telegram_notInstalled_isReported() = runTest {
        assertThat(executor.execute(AssistantAction.TelegramShare("Hello", "Papa"))).isEqualTo(ActionResult.NotInstalled("Telegram"))
    }

    // ---- search

    @Test fun webSearch_usesTheSearchIntent() = runTest {
        assertThat(executor.execute(AssistantAction.WebSearch("capital of india"))).isEqualTo(ActionResult.HandedOff)
        val intent = started()
        assertThat(intent.action).isEqualTo(Intent.ACTION_WEB_SEARCH)
        assertThat(intent.getStringExtra("query")).isEqualTo("capital of india")
    }

    @Test fun webSearch_withNoSearchApp_fallsBackToTheBrowser() = runTest {
        // First start throws, second (browser) is accepted: emulate with a one-shot failure.
        val flaky = AndroidActionExecutor(app, { true }, start = FlakyStarter(failFirst = 1)::start)
        assertThat(flaky.execute(AssistantAction.WebSearch("a b"))).isEqualTo(ActionResult.HandedOff)
    }

    @Test fun webSearch_withNothingAtAll_fails() = runTest {
        nothingHandlesIntents()
        assertThat(executor.execute(AssistantAction.WebSearch("x"))).isInstanceOf(ActionResult.Failed::class.java)
    }

    // ---- hardware

    @Test fun flashlight_withNoCamera_isUnavailable() = runTest {
        assertThat(executor.execute(AssistantAction.Flashlight(true))).isEqualTo(ActionResult.Unavailable)
    }

    @Test fun flashlight_withAFlashUnit_switchesItOnAndOff() = runTest {
        val manager = app.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val characteristics = ShadowCameraCharacteristics.newCameraCharacteristics()
        shadowOf(characteristics).set(CameraCharacteristics.FLASH_INFO_AVAILABLE, true)
        shadowOf(manager).addCamera("0", characteristics)
        assertThat(executor.execute(AssistantAction.Flashlight(true))).isEqualTo(ActionResult.Done)
        assertThat(shadowOf(manager).getTorchMode("0")).isTrue()
        assertThat(executor.execute(AssistantAction.Flashlight(false))).isEqualTo(ActionResult.Done)
        assertThat(shadowOf(manager).getTorchMode("0")).isFalse()
    }

    @Test fun volume_up_raisesMusicVolume() = runTest {
        val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 3, 0)
        assertThat(executor.execute(AssistantAction.Volume(VolumeChange.Up))).isEqualTo(ActionResult.Done)
        assertThat(audio.getStreamVolume(AudioManager.STREAM_MUSIC)).isGreaterThan(3)
    }

    @Test fun volume_down_lowersMusicVolume() = runTest {
        val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 8, 0)
        assertThat(executor.execute(AssistantAction.Volume(VolumeChange.Down))).isEqualTo(ActionResult.Done)
        assertThat(audio.getStreamVolume(AudioManager.STREAM_MUSIC)).isLessThan(8)
    }

    @Test fun volume_mute_isDone() = runTest {
        assertThat(executor.execute(AssistantAction.Volume(VolumeChange.Mute))).isEqualTo(ActionResult.Done)
    }

    // ---- alarm and timer

    @Test fun alarm_carriesTheTime_andShowsTheClockApp() = runTest {
        assertThat(executor.execute(AssistantAction.SetAlarm(ClockTime(6, 30)))).isEqualTo(ActionResult.HandedOff)
        val intent = started()
        assertThat(intent.action).isEqualTo(AlarmClock.ACTION_SET_ALARM)
        assertThat(intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1)).isEqualTo(6)
        assertThat(intent.getIntExtra(AlarmClock.EXTRA_MINUTES, -1)).isEqualTo(30)
        assertThat(intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, true)).isFalse()
    }

    @Test fun timer_carriesTheLength() = runTest {
        assertThat(executor.execute(AssistantAction.SetTimer(600))).isEqualTo(ActionResult.HandedOff)
        val intent = started()
        assertThat(intent.action).isEqualTo(AlarmClock.ACTION_SET_TIMER)
        assertThat(intent.getIntExtra(AlarmClock.EXTRA_LENGTH, -1)).isEqualTo(600)
        assertThat(intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, true)).isFalse()
    }

    @Test fun alarmAndTimer_withNoClockApp_failHonestly() = runTest {
        nothingHandlesIntents()
        assertThat(executor.execute(AssistantAction.SetAlarm(ClockTime(6, 30)))).isInstanceOf(ActionResult.Failed::class.java)
        assertThat(executor.execute(AssistantAction.SetTimer(60))).isInstanceOf(ActionResult.Failed::class.java)
    }

    // ---- settings and app-handled actions

    @Test fun systemSettings_opensTheRightScreen() = runTest {
        executor.execute(AssistantAction.OpenSystemSettings(SystemPanel.Main))
        assertThat(started().action).isEqualTo(Settings.ACTION_SETTINGS)
        executor.execute(AssistantAction.OpenSystemSettings(SystemPanel.WiFi))
        assertThat(started().action).isEqualTo(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        executor.execute(AssistantAction.OpenSystemSettings(SystemPanel.Bluetooth))
        assertThat(started().action).isEqualTo(Settings.ACTION_BLUETOOTH_SETTINGS)
    }

    @Test fun actionsTheAppHandlesItself_areDone_andStartNothing() = runTest {
        assertThat(executor.execute(AssistantAction.CheckUpdates)).isEqualTo(ActionResult.Done)
        assertThat(executor.execute(AssistantAction.OpenSettings)).isEqualTo(ActionResult.Done)
        assertThat(executor.execute(AssistantAction.None)).isEqualTo(ActionResult.Done)
        nothingStarted()
    }

    @Test fun everyIntentAction_survivesNothingHandlingIt() = runTest {
        installed += setOf("com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.x")
        shadowOf(app).grantPermissions(Manifest.permission.CALL_PHONE)
        nothingHandlesIntents()
        val all = listOf(
            AssistantAction.OpenApp("com.x", "com.x.Main", "X"),
            AssistantAction.Dial("1", "n"),
            AssistantAction.CallNow("1", "n"),
            AssistantAction.Sms("1", null, "n"),
            AssistantAction.WhatsApp("+911", "b", "n", false),
            AssistantAction.TelegramShare("b", "n"),
            AssistantAction.WebSearch("q"),
            AssistantAction.SetAlarm(ClockTime(1, 1)),
            AssistantAction.SetTimer(5),
            AssistantAction.OpenSystemSettings(SystemPanel.WiFi),
        )
        for (action in all) assertThat(executor.execute(action)).isNotEqualTo(ActionResult.Done)
    }
}

/** Fails the first [failFirst] starts, then accepts the rest (a phone with a browser but no search app). */
private class FlakyStarter(private var failFirst: Int) {
    fun start(intent: Intent) {
        if (failFirst-- > 0) throw android.content.ActivityNotFoundException("no handler")
    }
}
