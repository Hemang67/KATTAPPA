package com.kattappa.assistant.integration.assistant

import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Test

class SessionRegistryTest {
    private class Host(var accepts: Boolean = true) : SessionHost {
        val shown = mutableListOf<AssistTrigger>()
        override fun show(trigger: AssistTrigger): Boolean {
            shown += trigger
            return accepts
        }
    }

    @After fun tearDown() = SessionRegistry.clear()

    @Test fun serviceRegistersOnReady_andUnregistersOnShutdown() {
        val host = Host()
        SessionRegistry.register(host)
        assertThat(SessionRegistry.show(AssistTrigger.WakeWord)).isTrue()
        assertThat(host.shown).containsExactly(AssistTrigger.WakeWord)
        SessionRegistry.unregister(host)
        assertThat(SessionRegistry.show(AssistTrigger.WakeWord)).isFalse()
        assertThat(host.shown).hasSize(1)
    }

    @Test fun showWithoutAService_returnsFalse() {
        assertThat(SessionRegistry.show(AssistTrigger.WakeWord)).isFalse()
    }

    @Test fun aHostThatRefuses_reportsFalse() {
        SessionRegistry.register(Host(accepts = false))
        assertThat(SessionRegistry.show(AssistTrigger.PowerButton)).isFalse()
    }

    @Test fun aHostThatThrows_reportsFalse_notACrash() {
        SessionRegistry.register(object : SessionHost {
            override fun show(trigger: AssistTrigger): Boolean = throw IllegalStateException("not the active assistant")
        })
        assertThat(SessionRegistry.show(AssistTrigger.WakeWord)).isFalse()
    }

    @Test fun anOldServiceShuttingDown_doesNotUnregisterANewerOne() {
        val old = Host()
        val newer = Host()
        SessionRegistry.register(old)
        SessionRegistry.register(newer)
        SessionRegistry.unregister(old)
        assertThat(SessionRegistry.show(AssistTrigger.WakeWord)).isTrue()
        assertThat(newer.shown).hasSize(1)
    }
}
