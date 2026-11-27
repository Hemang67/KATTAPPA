package com.kattappa.assistant.briefing

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import com.kattappa.assistant.core.common.AppLanguage
import com.kattappa.assistant.domain.Phrases

/** Tells the owner their briefing is ready. */
interface BriefingNotice {
    fun postReady(language: AppLanguage)
}

/** "Good morning, your briefing is ready ▶". Tapping it opens KATTAPPA and presents the briefing. */
class BriefingNotifier(private val context: Context) : BriefingNotice {

    override fun postReady(language: AppLanguage) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        // The channel is created only now, the first time a briefing is actually announced.
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Morning briefing", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(Intent.ACTION_VIEW, "kattappa://briefing".toUri()).setPackage(context.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("KATTAPPA")
            .setContentText(Phrases.briefingReady(language))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // The notification permission was revoked between the check and the post: nothing to show.
        }
    }

    private companion object {
        const val CHANNEL_ID = "briefing"
        const val NOTIFICATION_ID = 2001
    }
}
