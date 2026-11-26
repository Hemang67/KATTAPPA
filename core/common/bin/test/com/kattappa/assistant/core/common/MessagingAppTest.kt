package com.kattappa.assistant.core.common

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MessagingAppTest {
    @Test fun fromName_known() = assertThat(MessagingApp.fromName("TELEGRAM")).isEqualTo(MessagingApp.TELEGRAM)
    @Test fun fromName_unknown_fallsBackToWhatsApp() = assertThat(MessagingApp.fromName("bogus")).isEqualTo(MessagingApp.WHATSAPP)
    @Test fun fromName_null_fallsBackToWhatsApp() = assertThat(MessagingApp.fromName(null)).isEqualTo(MessagingApp.WHATSAPP)
    @Test fun sms_hasNoPackage() = assertThat(MessagingApp.SMS.packageName).isNull()
    @Test fun whatsAppBusinessPackage() = assertThat(MessagingApp.WHATSAPP_BUSINESS.packageName).isEqualTo("com.whatsapp.w4b")
}
