package com.kattappa.assistant.integration.notifications

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** Asks Android to connect the listener again (after the owner switches Notification reading on). */
object NotificationListenerControl {
    fun rebind(context: Context) {
        runCatching { NotificationListenerService.requestRebind(ComponentName(context, KattappaNotificationListener::class.java)) }
    }
}

/**
 * Android binds this only after the owner grants notification access, which KATTAPPA asks for only when
 * "Notification reading" is switched on. If the owner later switches it off but leaves the access granted,
 * the service asks Android to unbind it again straight away and looks at nothing meanwhile.
 * Notification text goes to memory ([NotificationStore]) and nowhere else.
 */
class KattappaNotificationListener : NotificationListenerService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun recorder(): NotificationRecorder
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Callbacks are handled strictly in the order Android delivers them. */
    private val queue = SerialQueue(scope)

    private val recorder: NotificationRecorder by lazy {
        EntryPointAccessors.fromApplication(applicationContext, Access::class.java).recorder()
    }

    override fun onListenerConnected() {
        queue.submit {
            val enabled = recorder.seed { activeSnapshots() }
            if (!enabled) requestUnbind() // switched off (or access lost): do not stay bound
        }
    }

    override fun onListenerDisconnected() {
        queue.submit { recorder.clear() }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        val importance = importanceOf(rankingMap, sbn)
        // Nothing is read from the notification until the gate has said the feature is on.
        queue.submit { recorder.onPostedLazy { NotificationExtractor.snapshot(applicationContext, sbn, importance) } }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val key = sbn.key
        queue.submit { recorder.onRemoved(key) }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun activeSnapshots(): List<NotificationSnapshot> {
        val ranking = currentRanking
        return (activeNotifications ?: emptyArray()).map { NotificationExtractor.snapshot(applicationContext, it, importanceOf(ranking, it)) }
    }

    private fun importanceOf(ranking: RankingMap, sbn: StatusBarNotification): Int =
        Ranking().takeIf { ranking.getRanking(sbn.key, it) }?.importance ?: NotificationManager.IMPORTANCE_DEFAULT
}
