package com.kattappa.assistant.updater

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/** "KATTAPPA X.Y.Z is available" notification; tapping it opens KATTAPPA Settings. */
class UpdateNotifier(private val context: Context) {

    fun notifyAvailable(info: UpdateInfo) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "App updates", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val openSettings = PendingIntent.getActivity(
            context,
            0,
            Intent(Intent.ACTION_VIEW, "kattappa://settings".toUri()).setPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("KATTAPPA ${info.version} is available")
            .setContentText("Tap to open Settings and install.")
            .setContentIntent(openSettings)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Notification permission was revoked between the check and the post: nothing to show.
        }
    }

    private companion object {
        const val CHANNEL_ID = "updates"
        const val NOTIFICATION_ID = 1001
    }
}
