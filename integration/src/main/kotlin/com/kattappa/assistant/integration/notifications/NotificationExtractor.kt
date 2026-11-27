package com.kattappa.assistant.integration.notifications

import android.app.Notification
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.os.BundleCompat

/** Reads a [StatusBarNotification] into the plain values the recorder judges. Never logs anything. */
object NotificationExtractor {

    fun snapshot(context: Context, sbn: StatusBarNotification, importance: Int): NotificationSnapshot {
        val n = sbn.notification
        val extras = n.extras
        val messages = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages.orEmpty()
        val last = messages.lastOrNull()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        return NotificationSnapshot(
            key = sbn.key ?: "${sbn.packageName}|${sbn.id}|${sbn.tag}",
            packageName = sbn.packageName,
            appLabel = appLabel(context, sbn.packageName, extras),
            flags = n.flags,
            isGroupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            importance = importance,
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = last?.text?.toString() ?: bigText ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            sender = last?.person?.name?.toString(),
            postedAtMillis = sbn.postTime,
        )
    }

    /** The app's name: from the notification itself, else the package manager, else the package name. */
    private fun appLabel(context: Context, packageName: String, extras: android.os.Bundle): String {
        val pm = context.packageManager
        val own = BundleCompat.getParcelable(extras, EXTRA_APP_INFO, ApplicationInfo::class.java)
        if (own?.packageName == packageName) runCatching { own.loadLabel(pm).toString() }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
        return try {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(packageName, 0).loadLabel(pm).toString().ifBlank { packageName }
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    /** `Notification.EXTRA_BUILDER_APPLICATION_INFO` is hidden from the SDK. */
    private const val EXTRA_APP_INFO = "android.appInfo"
}
