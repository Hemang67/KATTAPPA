package com.kattappa.assistant.integration.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AssistAccess {
    fun router(): AssistRouter
}

/**
 * Lets Android offer KATTAPPA under "Default digital assistant app" so holding the power button opens it.
 * Selecting it there is the owner's choice; it only does anything while "Power-button assistant" is switched on.
 */
class KattappaVoiceInteractionService : VoiceInteractionService() {
    private val main = Handler(Looper.getMainLooper())

    // Called from the wake-word service's thread; Android wants the session opened from the main thread.
    private val host = SessionHost { trigger ->
        main.post {
            // Refused when KATTAPPA is no longer the active assistant: nothing to open then.
            runCatching { showSession(Bundle().apply { putString(EXTRA_TRIGGER, trigger.name) }, 0) }
        }
        true
    }

    override fun onReady() {
        super.onReady()
        SessionRegistry.register(host)
        // KATTAPPA uses neither the foreground app's assist data nor a screenshot of it, so Android is told not to send them.
        // That is only a saving: if the system refuses (it can, on an unusual setup), the app must carry on, not crash.
        runCatching { setDisabledShowContext(VoiceInteractionSession.SHOW_WITH_ASSIST or VoiceInteractionSession.SHOW_WITH_SCREENSHOT) }
    }

    override fun onShutdown() {
        SessionRegistry.unregister(host)
        super.onShutdown()
    }
}

/** The session argument that says what opened it (absent for the system's own power-button gesture). */
const val EXTRA_TRIGGER = "com.kattappa.assistant.TRIGGER"

class KattappaSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = KattappaSession(this)
}

/** Shown when the power button is held or the wake word is heard: asks the router, then opens the listening overlay or quietly leaves. */
class KattappaSession(private val context: Context) : VoiceInteractionSession(context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        scope.launch {
            val router = EntryPointAccessors.fromApplication(context.applicationContext, AssistAccess::class.java).router()
            val trigger = AssistTrigger.entries.firstOrNull { it.name == args?.getString(EXTRA_TRIGGER) } ?: AssistTrigger.PowerButton
            val intent = router.route(trigger)
            if (intent == null) {
                hide()
            } else {
                try {
                    startAssistantActivity(intent)
                } catch (_: RuntimeException) {
                    // The assistant launch path refused it: fall back to a plain start of our own Home.
                    runCatching { context.startActivity(intent) }
                }
            }
            hide()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
