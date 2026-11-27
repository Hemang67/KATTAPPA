package com.kattappa.assistant.integration.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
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
class KattappaVoiceInteractionService : VoiceInteractionService()

class KattappaSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = KattappaSession(this)
}

/** Shown when the power button is held: asks the router, then either opens Home listening or quietly leaves. */
class KattappaSession(private val context: Context) : VoiceInteractionSession(context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        scope.launch {
            val router = EntryPointAccessors.fromApplication(context.applicationContext, AssistAccess::class.java).router()
            val intent = router.route()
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

/**
 * Some Android versions want a recognition service named in the assistant's description. This one has no intent
 * filter, so it can never be chosen as a speech recogniser; KATTAPPA listens through Android's own recogniser.
 */
class KattappaRecognitionStub : RecognitionService() {
    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        listener?.error(SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
    }

    override fun onCancel(listener: Callback?) = Unit

    override fun onStopListening(listener: Callback?) = Unit
}
