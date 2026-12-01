package com.kattappa.assistant.integration.actions

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.provider.Settings
import android.view.KeyEvent
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.domain.ActionResult
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.command.BrightnessChange
import com.kattappa.assistant.domain.command.GlobalPhoneAction
import com.kattappa.assistant.domain.command.MediaKey
import com.kattappa.assistant.domain.command.SystemPanel
import com.kattappa.assistant.integration.phone.PhoneControl
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PhoneControlExecutorTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val keys = mutableListOf<KeyEvent>()
    private val presses = mutableListOf<String>()
    private var serviceAnswers = true
    private var canWrite = true
    private val startedIntents = mutableListOf<Intent>()
    private var failFirstStart = false

    private val phone = object : PhoneControl {
        override fun lockScreen() = serviceAnswers.also { presses += "lock" }
        override fun screenshot() = serviceAnswers.also { presses += "screenshot" }
        override fun notifications() = serviceAnswers.also { presses += "notifications" }
        override fun quickSettings() = serviceAnswers.also { presses += "quick" }
        override fun isConnected() = serviceAnswers
    }

    private val executor = AndroidActionExecutor(
        context = app,
        packages = { true },
        start = { intent ->
            startedIntents += intent
            if (failFirstStart && startedIntents.size == 1) throw ActivityNotFoundException()
        },
        phone = phone,
        canWriteSettings = { canWrite },
        dispatchKey = { keys += it },
    )

    private fun brightness() = Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    private fun setBrightness(v: Int) = Settings.System.putInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v)

    // ---- brightness

    @Test fun brightnessUp_and_down_moveInTwentyPercentSteps_clamped() = runTest {
        setBrightness(100)
        assertThat(executor.execute(AssistantAction.Brightness(BrightnessChange.Up))).isEqualTo(ActionResult.Done)
        assertThat(brightness()).isEqualTo(151)
        executor.execute(AssistantAction.Brightness(BrightnessChange.Down))
        assertThat(brightness()).isEqualTo(100)
        setBrightness(250)
        executor.execute(AssistantAction.Brightness(BrightnessChange.Up))
        assertThat(brightness()).isEqualTo(255)
        setBrightness(20)
        executor.execute(AssistantAction.Brightness(BrightnessChange.Down))
        assertThat(brightness()).isEqualTo(13)
    }

    @Test fun maxAndMin() = runTest {
        executor.execute(AssistantAction.Brightness(BrightnessChange.Max))
        assertThat(brightness()).isEqualTo(255)
        executor.execute(AssistantAction.Brightness(BrightnessChange.Min))
        assertThat(brightness()).isEqualTo(13)
    }

    @Test fun brightness_switchesAutomaticBrightnessOff_soTheChangeSticks() = runTest {
        Settings.System.putInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
        executor.execute(AssistantAction.Brightness(BrightnessChange.Max))
        assertThat(Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE))
            .isEqualTo(Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
    }

    @Test fun brightness_withoutAccess_changesNothing_opensTheAccessScreen_andAsks() = runTest {
        canWrite = false
        setBrightness(100)
        val result = executor.execute(AssistantAction.Brightness(BrightnessChange.Max))
        assertThat(result).isEqualTo(ActionResult.NeedsPermission("write_settings"))
        assertThat(brightness()).isEqualTo(100)
        assertThat(startedIntents.single().action).isEqualTo(Settings.ACTION_MANAGE_WRITE_SETTINGS)
        assertThat(startedIntents.single().data.toString()).isEqualTo("package:${app.packageName}")
    }

    // ---- media keys

    @Test fun media_sendsAKeyDownAndKeyUp() = runTest {
        for ((key, code) in listOf(
            MediaKey.PlayPause to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            MediaKey.Next to KeyEvent.KEYCODE_MEDIA_NEXT,
            MediaKey.Previous to KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        )) {
            keys.clear()
            assertThat(executor.execute(AssistantAction.Media(key))).isEqualTo(ActionResult.Done)
            assertThat(keys.map { it.keyCode to it.action }).containsExactly(
                code to KeyEvent.ACTION_DOWN, code to KeyEvent.ACTION_UP,
            ).inOrder()
        }
    }

    // ---- battery

    @Test fun battery_isReadFromThePhone() = runTest {
        shadowOf(app.getSystemService(Context.BATTERY_SERVICE) as BatteryManager).setIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY, 82)
        assertThat(executor.execute(AssistantAction.BatteryLevel)).isEqualTo(ActionResult.Value("82"))
    }

    // ---- the accessibility buttons

    @Test fun phoneActions_pressTheRightButton() = runTest {
        for (a in GlobalPhoneAction.entries) assertThat(executor.execute(AssistantAction.PhoneAction(a))).isEqualTo(ActionResult.Done)
        assertThat(presses).containsExactly("lock", "screenshot", "notifications", "quick").inOrder()
    }

    @Test fun phoneActions_withNoServiceOrARefusal_areUnavailable() = runTest {
        serviceAnswers = false
        assertThat(executor.execute(AssistantAction.PhoneAction(GlobalPhoneAction.Lock))).isEqualTo(ActionResult.Unavailable)
    }

    // ---- Settings screens: opened, never flipped

    @Test fun eachPanel_opensItsOwnScreen() = runTest {
        for ((panel, action) in listOf(
            SystemPanel.Airplane to Settings.ACTION_AIRPLANE_MODE_SETTINGS,
            SystemPanel.Nfc to Settings.ACTION_NFC_SETTINGS,
            SystemPanel.Location to Settings.ACTION_LOCATION_SOURCE_SETTINGS,
            SystemPanel.Bluetooth to Settings.ACTION_BLUETOOTH_SETTINGS,
        )) {
            startedIntents.clear()
            assertThat(executor.execute(AssistantAction.OpenSystemSettings(panel))).isEqualTo(ActionResult.Done)
            assertThat(startedIntents.single().action).isEqualTo(action)
        }
    }

    @Test fun hotspot_opensTheTetheringScreen() = runTest {
        assertThat(executor.execute(AssistantAction.OpenSystemSettings(SystemPanel.Hotspot))).isEqualTo(ActionResult.Done)
        assertThat(startedIntents.single().component!!.className).isEqualTo("com.android.settings.TetherSettings")
    }

    @Test fun hotspot_onAPhoneWithoutThatScreen_fallsBackToWirelessSettings() = runTest {
        failFirstStart = true
        assertThat(executor.execute(AssistantAction.OpenSystemSettings(SystemPanel.Hotspot))).isEqualTo(ActionResult.Done)
        assertThat(startedIntents.last().action).isEqualTo(Settings.ACTION_WIRELESS_SETTINGS)
    }
}
