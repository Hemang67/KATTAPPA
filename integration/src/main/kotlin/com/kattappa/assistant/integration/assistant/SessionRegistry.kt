package com.kattappa.assistant.integration.assistant

/** Something that can ask Android to show KATTAPPA's assistant session (the running voice-interaction service). */
fun interface SessionHost {
    fun show(trigger: AssistTrigger): Boolean
}

/**
 * Where the running [KattappaVoiceInteractionService] registers itself, so the wake-word service (which lives in
 * another part of the app) can ask it to open the assistant session while KATTAPPA is in the background.
 */
object SessionRegistry {
    private val lock = Any()
    private var host: SessionHost? = null

    fun register(host: SessionHost) = synchronized(lock) { this.host = host }

    /** Only the host that is still registered is removed, so an old service shutting down cannot drop a newer one. */
    fun unregister(host: SessionHost) = synchronized(lock) {
        if (this.host === host) this.host = null
    }

    fun clear() = synchronized(lock) { host = null }

    /** False when there is no service, or Android refused (KATTAPPA is not the assistant right now). */
    fun show(trigger: AssistTrigger): Boolean {
        val current = synchronized(lock) { host } ?: return false
        return try {
            current.show(trigger)
        } catch (_: RuntimeException) {
            false
        }
    }
}
