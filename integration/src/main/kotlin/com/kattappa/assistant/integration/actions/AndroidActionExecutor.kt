package com.kattappa.assistant.integration.actions

import android.Manifest
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.view.KeyEvent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.kattappa.assistant.core.common.MessagingApp
import com.kattappa.assistant.domain.ActionExecutor
import com.kattappa.assistant.domain.ActionResult
import com.kattappa.assistant.domain.AssistantAction
import com.kattappa.assistant.domain.command.SystemPanel
import com.kattappa.assistant.domain.command.BrightnessChange
import com.kattappa.assistant.domain.command.GlobalPhoneAction
import com.kattappa.assistant.domain.command.MediaKey
import com.kattappa.assistant.domain.command.VolumeChange
import com.kattappa.assistant.integration.system.PackageChecker

/**
 * Carries out phone actions and reports what really happened. Starting another app is a hand-off:
 * KATTAPPA knows the request was delivered, not that the owner pressed send. A missing app, a
 * missing permission or a phone that can't do it is reported as exactly that, and nothing here
 * ever throws to the caller.
 *
 * [start] is how an intent is launched; tests replace it to simulate phones that lack an app.
 */
class AndroidActionExecutor(
    private val context: Context,
    private val packages: PackageChecker,
    private val start: (Intent) -> Unit = { context.startActivity(it) },
    private val phone: com.kattappa.assistant.integration.phone.PhoneControl = com.kattappa.assistant.integration.phone.PhoneControlRegistry,
    /** Whether Android has let KATTAPPA change system settings (the brightness needs it). */
    private val canWriteSettings: () -> Boolean = { Settings.System.canWrite(context) },
    private val dispatchKey: (KeyEvent) -> Unit = { (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).dispatchMediaKeyEvent(it) },
) : ActionExecutor {

    override suspend fun execute(action: AssistantAction): ActionResult = try {
        run(action)
    } catch (e: SecurityException) {
        ActionResult.Failed("blocked: ${e.message}")
    } catch (e: RuntimeException) {
        ActionResult.Failed(e.message ?: e.javaClass.simpleName)
    }

    private fun run(action: AssistantAction): ActionResult = when (action) {
        // Things the app itself does; the controller never routes them here, but the answer is honest anyway.
        AssistantAction.None, AssistantAction.OpenSettings, AssistantAction.CheckUpdates, is AssistantAction.SetLanguage -> ActionResult.Done

        is AssistantAction.OpenApp -> openApp(action)
        is AssistantAction.Dial -> launch(Intent(Intent.ACTION_DIAL, "tel:${dialable(action.number)}".toUri()), missing = ActionResult.NotInstalled("Phone"), ok = ActionResult.HandedOff)
        is AssistantAction.CallNow -> callNow(action)
        is AssistantAction.Sms -> sms(action)
        is AssistantAction.WhatsApp -> whatsApp(action)
        is AssistantAction.TelegramShare -> telegram(action)
        is AssistantAction.WebSearch -> webSearch(action.query)
        is AssistantAction.Flashlight -> flashlight(action.on)
        is AssistantAction.Volume -> volume(action.change)
        is AssistantAction.SetAlarm -> launch(
            Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, action.time.hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, action.time.minute)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false),
            missing = ActionResult.Failed("no clock app"),
            ok = ActionResult.HandedOff,
        )
        is AssistantAction.SetTimer -> launch(
            Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, action.seconds)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false),
            missing = ActionResult.Failed("no clock app"),
            ok = ActionResult.HandedOff,
        )
        is AssistantAction.OpenSystemSettings -> openPanel(action.panel)
        is AssistantAction.Brightness -> brightness(action.change)
        is AssistantAction.Media -> media(action.key)
        AssistantAction.BatteryLevel -> battery()
        is AssistantAction.PhoneAction -> {
            val pressed = when (action.action) {
                GlobalPhoneAction.Lock -> phone.lockScreen()
                GlobalPhoneAction.Screenshot -> phone.screenshot()
                GlobalPhoneAction.Notifications -> phone.notifications()
                GlobalPhoneAction.QuickSettings -> phone.quickSettings()
            }
            if (pressed) ActionResult.Done else ActionResult.Unavailable
        }
    }

    // ---- launching

    /** Starts [intent] in its own task; a phone with nothing to handle it gives [missing], never a crash. */
    private fun launch(intent: Intent, missing: ActionResult, ok: ActionResult): ActionResult = try {
        start(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        ok
    } catch (_: ActivityNotFoundException) {
        missing
    }

    private fun openApp(a: AssistantAction.OpenApp): ActionResult {
        if (!packages.isInstalled(a.packageName)) return ActionResult.NotInstalled(a.label)
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(a.packageName, a.activity))
            .addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return launch(intent, missing = ActionResult.NotInstalled(a.label), ok = ActionResult.Done)
    }

    // ---- calls and messages

    private fun callNow(a: AssistantAction.CallNow): ActionResult {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            return ActionResult.NeedsPermission(Manifest.permission.CALL_PHONE)
        }
        return launch(Intent(Intent.ACTION_CALL, "tel:${dialable(a.number)}".toUri()), missing = ActionResult.Failed("no phone app"), ok = ActionResult.Done)
    }

    private fun sms(a: AssistantAction.Sms): ActionResult {
        val intent = Intent(Intent.ACTION_SENDTO, "smsto:${dialable(a.number)}".toUri())
        a.body?.let { intent.putExtra("sms_body", it) }
        return launch(intent, missing = ActionResult.NotInstalled(MessagingApp.SMS.displayName), ok = ActionResult.HandedOff)
    }

    private fun whatsApp(a: AssistantAction.WhatsApp): ActionResult {
        val app = if (a.business) MessagingApp.WHATSAPP_BUSINESS else MessagingApp.WHATSAPP
        val pkg = requireNotNull(app.packageName)
        if (!packages.isInstalled(pkg)) return ActionResult.NotInstalled(app.displayName)
        val uri = Uri.Builder().scheme("https").authority("api.whatsapp.com").appendPath("send")
            .appendQueryParameter("phone", a.numberE164.filter(Char::isDigit))
            .apply { a.body?.let { appendQueryParameter("text", it) } }
            .build()
        return launch(Intent(Intent.ACTION_VIEW, uri).setPackage(pkg), missing = ActionResult.NotInstalled(app.displayName), ok = ActionResult.HandedOff)
    }

    /** Telegram has no "message this number" link, so the text is shared and the owner picks the chat. */
    private fun telegram(a: AssistantAction.TelegramShare): ActionResult {
        val pkg = requireNotNull(MessagingApp.TELEGRAM.packageName)
        val name = MessagingApp.TELEGRAM.displayName
        if (!packages.isInstalled(pkg)) return ActionResult.NotInstalled(name)
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(pkg)
        a.body?.let { intent.putExtra(Intent.EXTRA_TEXT, it) }
        return launch(intent, missing = ActionResult.NotInstalled(name), ok = ActionResult.HandedOff)
    }

    // ---- web, hardware

    private fun webSearch(query: String): ActionResult {
        val search = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)
        val first = launch(search, missing = ActionResult.Failed("no search app"), ok = ActionResult.HandedOff)
        if (first == ActionResult.HandedOff) return first
        val browser = Intent(Intent.ACTION_VIEW, "https://www.google.com/search".toUri().buildUpon().appendQueryParameter("q", query).build())
        return launch(browser, missing = ActionResult.Failed("no browser"), ok = ActionResult.HandedOff)
    }

    private fun flashlight(on: Boolean): ActionResult {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return ActionResult.Unavailable
        return try {
            val id = manager.cameraIdList.firstOrNull { manager.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
                ?: return ActionResult.Unavailable
            manager.setTorchMode(id, on)
            ActionResult.Done
        } catch (e: CameraAccessException) {
            ActionResult.Failed("camera busy")
        }
    }

    private fun volume(change: VolumeChange): ActionResult {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return ActionResult.Unavailable
        val direction = when (change) {
            VolumeChange.Up -> AudioManager.ADJUST_RAISE
            VolumeChange.Down -> AudioManager.ADJUST_LOWER
            VolumeChange.Mute -> AudioManager.ADJUST_MUTE
        }
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        return ActionResult.Done
    }

    // ---- phone controls (phase 6c)

    /** Opens the Settings screen for [panel]. Android lets only its own screens flip these, so KATTAPPA never claims it did. */
    private fun openPanel(panel: SystemPanel): ActionResult {
        val first = when (panel) {
            SystemPanel.Main -> Intent(Settings.ACTION_SETTINGS)
            SystemPanel.WiFi -> Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            SystemPanel.Bluetooth -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            SystemPanel.Hotspot -> Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings")
            SystemPanel.Airplane -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            SystemPanel.Nfc -> Intent(Settings.ACTION_NFC_SETTINGS)
            SystemPanel.Location -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        }
        val tried = launch(first, missing = ActionResult.Unavailable, ok = ActionResult.Done)
        if (tried != ActionResult.Unavailable) return tried
        // The phone has no such screen (a maker's own hotspot page, say): the general wireless screen is the next best.
        return launch(Intent(Settings.ACTION_WIRELESS_SETTINGS), missing = ActionResult.Failed("no settings app"), ok = ActionResult.Done)
    }

    private fun brightness(change: BrightnessChange): ActionResult {
        if (!canWriteSettings()) {
            launch(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:${context.packageName}".toUri()),
                missing = ActionResult.Failed("no settings app"),
                ok = ActionResult.Done,
            )
            return ActionResult.NeedsPermission("write_settings")
        }
        val resolver = context.contentResolver
        val now = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        val target = when (change) {
            BrightnessChange.Up -> now + BRIGHTNESS_STEP
            BrightnessChange.Down -> now - BRIGHTNESS_STEP
            BrightnessChange.Max -> MAX_BRIGHTNESS
            BrightnessChange.Min -> MIN_BRIGHTNESS
        }.coerceIn(MIN_BRIGHTNESS, MAX_BRIGHTNESS)
        // Automatic brightness would undo the change a moment later.
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, target)
        return ActionResult.Done
    }

    private fun media(key: MediaKey): ActionResult {
        val code = when (key) {
            MediaKey.PlayPause -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            MediaKey.Next -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaKey.Previous -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        }
        dispatchKey(KeyEvent(KeyEvent.ACTION_DOWN, code))
        dispatchKey(KeyEvent(KeyEvent.ACTION_UP, code))
        return ActionResult.Done
    }

    private fun battery(): ActionResult {
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return ActionResult.Unavailable
        val percent = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return if (percent in 0..100) ActionResult.Value(percent.toString()) else ActionResult.Unavailable
    }

    private companion object {
        const val MAX_BRIGHTNESS = 255
        const val MIN_BRIGHTNESS = 13 // 5 per cent: never so dark the screen cannot be read
        const val BRIGHTNESS_STEP = 51 // 20 per cent
    }

    /** Digits and a leading + only: nothing else from a contact card may reach an intent. */
    private fun dialable(number: String) = number.filterIndexed { i, c -> c.isDigit() || (c == '+' && i == 0) }
}
