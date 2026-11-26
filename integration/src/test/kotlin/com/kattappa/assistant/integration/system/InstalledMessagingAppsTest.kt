package com.kattappa.assistant.integration.system

import com.google.common.truth.Truth.assertThat
import com.kattappa.assistant.core.common.MessagingApp
import org.junit.Test

class InstalledMessagingAppsTest {
    @Test fun onlyWhatsAppInstalled() {
        assertThat(availableMessagingApps { it == "com.whatsapp" })
            .containsExactly(MessagingApp.WHATSAPP, MessagingApp.SMS).inOrder()
    }

    @Test fun nothingInstalled_smsIsAlwaysAvailable() {
        assertThat(availableMessagingApps { false }).containsExactly(MessagingApp.SMS)
    }

    @Test fun everythingInstalled_enumOrder() {
        assertThat(availableMessagingApps { true }).containsExactly(
            MessagingApp.WHATSAPP, MessagingApp.WHATSAPP_BUSINESS, MessagingApp.TELEGRAM, MessagingApp.SMS,
        ).inOrder()
    }
}
