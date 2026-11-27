package com.kattappa.assistant.integration.notifications

import android.app.NotificationManager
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
import kotlinx.coroutines.launch

/**
 * Android binds this only after the owner grants notification access, which KATTAPPA asks for only when
 * "Notification reading" is switched on. Even then it records nothing unless the feature gate is enabled.
 * Notification text goes to memory ([NotificationStore]) and nowhere else.
 */
class KattappaNotificationListener : NotificationListenerService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Access {
        fun recorder(): NotificationRecorder
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val recorder: NotificationRecorder by lazy {
        EntryPointAccessors.fromApplication(applicationContext, Access::class.java).recorder()
    }

    override fun onListenerConnected() {
        scope.launch { recorder.syncWithGate() }
    }

    override fun onListenerDisconnected() = recorder.clear()

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        val importance = Ranking().takeIf { rankingMap.getRanking(sbn.key, it) }?.importance ?: NotificationManager.IMPORTANCE_DEFAULT
        val snapshot = NotificationExtractor.snapshot(applicationContext, sbn, importance)
        scope.launch { recorder.onPosted(snapshot) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) = recorder.onRemoved(sbn.key)

    override fun onDestroy() {
        recorder.clear()
        scope.cancel()
        super.onDestroy()
    }
}
