package com.kattappa.assistant.wakeword

import android.content.Context
import android.os.PowerManager

/**
 * Keeps the processor awake while the wake word is listening, so listening carries on with the screen off or the
 * phone locked. The screen is not kept on. Always taken with a timeout, and refreshed by the running service, so a
 * service that dies can never leave the phone awake.
 */
interface ListeningWakeLock {
    fun hold(timeoutMillis: Long)
    fun release()
}

class AndroidListeningWakeLock(context: Context) : ListeningWakeLock {
    private val lock = context.getSystemService(PowerManager::class.java)
        ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kattappa:wakeword")
        ?.apply { setReferenceCounted(false) }

    override fun hold(timeoutMillis: Long) {
        runCatching { lock?.acquire(timeoutMillis) }
    }

    override fun release() {
        runCatching { if (lock?.isHeld == true) lock.release() }
    }
}
