package com.kattappa.assistant.integration.notifications

import android.app.Application
import android.app.Notification
import android.content.pm.ApplicationInfo
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Turns a real StatusBarNotification into the plain snapshot the recorder judges. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationExtractorTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    /** StatusBarNotification's constructor is hidden from the SDK, so tests build it by reflection. */
    private fun sbn(pkg: String, notification: Notification, key: String = "0|$pkg|1|null|1000"): StatusBarNotification {
        val c = StatusBarNotification::class.java.declaredConstructors.first { it.parameterCount == 10 && it.parameterTypes[6] == Notification::class.java }
        c.isAccessible = true
        return c.newInstance(pkg, pkg, 1, null, 1000, 0, notification, Process.myUserHandle(), null, 12345L) as StatusBarNotification
    }

    private fun installApp(pkg: String, label: String) {
        val info = ApplicationInfo().apply {
            packageName = pkg
            nonLocalizedLabel = label
        }
        shadowOf(context.packageManager).installPackage(android.content.pm.PackageInfo().apply {
            packageName = pkg
            applicationInfo = info
        })
    }

    private fun builder() = NotificationCompat.Builder(context, "c").setSmallIcon(android.R.drawable.ic_dialog_info)

    @Test fun plainNotification_titleTextAndTime() {
        installApp("com.whatsapp", "WhatsApp")
        val n = builder().setContentTitle("Harsh").setContentText("Are you coming?").build()
        val s = NotificationExtractor.snapshot(context, sbn("com.whatsapp", n), importance = 3)
        assertThat(s.packageName).isEqualTo("com.whatsapp")
        assertThat(s.appLabel).isEqualTo("WhatsApp")
        assertThat(s.title).isEqualTo("Harsh")
        assertThat(s.text).isEqualTo("Are you coming?")
        assertThat(s.sender).isNull()
        assertThat(s.importance).isEqualTo(3)
        assertThat(s.postedAtMillis).isEqualTo(12345L)
        assertThat(s.isGroupSummary).isFalse()
    }

    @Test fun messagingStyle_takesTheLastMessagesSenderAndText() {
        installApp("com.whatsapp", "WhatsApp")
        val me = Person.Builder().setName("Me").build()
        val style = NotificationCompat.MessagingStyle(me)
            .addMessage("First", 1L, Person.Builder().setName("Meera").build())
            .addMessage("Are you coming?", 2L, Person.Builder().setName("Harsh").build())
        val n = builder().setStyle(style).setContentTitle("Family group").build()
        val s = NotificationExtractor.snapshot(context, sbn("com.whatsapp", n), importance = 3)
        assertThat(s.sender).isEqualTo("Harsh")
        assertThat(s.text).isEqualTo("Are you coming?")
    }

    @Test fun groupSummaryAndOngoingFlags_areCarried() {
        installApp("com.x", "X")
        val n = builder().setContentText("x").setGroupSummary(true).setGroup("g").setOngoing(true).build()
        val s = NotificationExtractor.snapshot(context, sbn("com.x", n), importance = 3)
        assertThat(s.isGroupSummary).isTrue()
        assertThat(s.flags and Notification.FLAG_ONGOING_EVENT).isNotEqualTo(0)
    }

    @Test fun anUnknownApp_isLabelledByItsPackage_notBlank() {
        val n = builder().setContentText("x").build()
        assertThat(NotificationExtractor.snapshot(context, sbn("com.unknown.app", n), importance = 3).appLabel).isEqualTo("com.unknown.app")
    }

    @Test fun bigText_isPreferredOverTheShortLine() {
        installApp("com.mail", "Mail")
        val n = builder().setContentText("Short").setStyle(NotificationCompat.BigTextStyle().bigText("The long body of the mail")).build()
        assertThat(NotificationExtractor.snapshot(context, sbn("com.mail", n), importance = 3).text).isEqualTo("The long body of the mail")
    }
}
