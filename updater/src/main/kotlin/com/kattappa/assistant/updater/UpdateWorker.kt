package com.kattappa.assistant.updater

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit

/** Daily background check; only notifies, never downloads or installs on its own. */
@HiltWorker
class UpdateWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val manager: UpdateManager,
    private val notifier: UpdateNotifier,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        manager.checkNow()
        (manager.state.value as? UpdateUiState.Available)?.let { notifier.notifyAvailable(it.info) }
        return Result.success()
    }
}

private const val UNIQUE_WORK = "kattappa-update-check"

fun scheduleDailyUpdateCheck(context: Context) {
    val request = PeriodicWorkRequestBuilder<UpdateWorker>(24, TimeUnit.HOURS)
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(UNIQUE_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
}

fun cancelDailyUpdateCheck(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK)
}
