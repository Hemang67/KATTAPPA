package com.kattappa.assistant.integration.system

import android.content.Context
import android.media.AudioManager
import com.kattappa.assistant.domain.feature.SpeakGuard

/** A silent or vibrating phone, or a call in progress, must never be talked over by the briefing. */
class AndroidSpeakGuard(context: Context) : SpeakGuard {
    private val audio = context.getSystemService(AudioManager::class.java)

    override fun ringerNormal(): Boolean = audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL

    override fun inCall(): Boolean = when (audio?.mode) {
        AudioManager.MODE_IN_CALL, AudioManager.MODE_IN_COMMUNICATION, AudioManager.MODE_RINGTONE -> true
        else -> false
    }
}
