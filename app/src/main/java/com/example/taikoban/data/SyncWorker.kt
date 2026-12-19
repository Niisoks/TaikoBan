package com.example.taikoban.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Runs a [SyncRepository] pass in the background. WorkManager only starts it with a connection. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val backend = Backend.get(applicationContext)
        val repository = SyncRepository(backend.api, backend.auth, RoomSyncStore(LocalDatabase.get(applicationContext), ProofFiles(applicationContext)), backend.syncStatus)
        return when (repository.sync()) {
            SyncOutcome.DONE, SyncOutcome.SKIPPED -> Result.success()
            SyncOutcome.RETRY -> Result.retry()
        }
    }
}

/** Asks for syncs. Safe to call as often as you like. Never schedules anything in tests ([OfflineOnly]). */
object SyncScheduler {
    private const val NOW = "sync-now"
    private const val PERIODIC = "sync-periodic"
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Sync soon: when there's a connection. Replaces a pending request, and the sync is safe to restart. */
    fun request(context: Context) {
        if (OfflineOnly.enabled) return
        val work = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, work)
    }

    /** Also refresh every few hours, so leaderboards and admin decisions arrive without opening the app. */
    fun keepFresh(context: Context) {
        if (OfflineOnly.enabled) return
        val work = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS).setConstraints(online).build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, work)
    }
}
