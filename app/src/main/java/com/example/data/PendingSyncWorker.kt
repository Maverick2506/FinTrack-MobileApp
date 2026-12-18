package com.example.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.remote.FinTrackBackendSync
import com.example.data.remote.FinTrackRemoteClient
import com.example.data.remote.SecureAuthStore

/**
 * Background WorkManager job that drains queued offline transactions once connectivity returns,
 * even when the app is closed.
 */
class PendingSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val authStore = SecureAuthStore(applicationContext)
        if (authStore.getToken().isNullOrBlank()) {
            return Result.success()
        }
        val queue = PendingSyncQueue.getInstance(applicationContext)
        if (queue.snapshot().isEmpty()) {
            return Result.success()
        }
        val remoteClient = FinTrackRemoteClient(
            authStore = authStore,
            onSessionExpired = {}
        )
        val backend = FinTrackBackendSync(authStore, remoteClient)
        val report = PendingSyncCoordinator.drain(queue, backend)
        return if (report.stoppedByTransientError && queue.snapshot().isNotEmpty()) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "fintrack_pending_sync"

        fun schedule(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = OneTimeWorkRequestBuilder<PendingSyncWorker>()
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
            }
        }

        fun cancel(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .cancelUniqueWork(UNIQUE_WORK_NAME)
            }
        }
    }
}
