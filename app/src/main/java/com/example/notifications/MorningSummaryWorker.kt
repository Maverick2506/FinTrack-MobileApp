package com.example.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.remote.FinTrackRemoteClient
import com.example.data.remote.SecureAuthStore
import com.example.domain.MorningSummaryFetchOutcome
import com.example.domain.MorningSummaryRunResult
import com.example.domain.MorningSummarySchedule
import kotlinx.coroutines.CancellationException
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * Hourly WorkManager job that fetches GET /api/alerts/morning during the Toronto
 * 8:00 am - 10:00 pm window (once per day) and posts a privacy-safe local notification.
 * Strictly read-only: never writes to the server or changes saved finance data,
 * and never logs the morning summary message.
 */
class MorningSummaryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val store = MorningSummaryStore.getInstance(context)
        val authStore = SecureAuthStore(context)
        val helper = MorningSummaryNotificationHelper(context)
        val now = ZonedDateTime.now(MorningSummarySchedule.TORONTO_ZONE)
        val today = MorningSummarySchedule.torontoDateString(now)

        val runResult = MorningSummarySchedule.executeWork(
            now = now,
            runAttemptCount = runAttemptCount,
            isEnabled = { store.isEnabled() },
            getLastHandledDate = { store.getLastHandledDate() },
            getAuthToken = { authStore.getToken() },
            areNotificationsAllowed = { helper.areNotificationsAllowed() },
            fetchSummary = { fetchFromServer(authStore, today) },
            saveSummary = { outcome ->
                store.saveLatestSummary(
                    MorningSummaryData(
                        date = outcome.date,
                        title = outcome.title,
                        message = outcome.message,
                        priority = outcome.priority
                    )
                )
            },
            postNotification = { outcome ->
                helper.postSummaryNotification(
                    MorningSummaryData(
                        date = outcome.date,
                        title = outcome.title,
                        message = outcome.message,
                        priority = outcome.priority
                    )
                )
            },
            setLastHandledDate = { date -> store.setLastHandledDate(date) }
        )

        return when (runResult) {
            MorningSummaryRunResult.RETRY -> Result.retry()
            MorningSummaryRunResult.STOP_SUCCESS -> Result.success()
        }
    }

    private suspend fun fetchFromServer(
        authStore: SecureAuthStore,
        fallbackDate: String
    ): MorningSummaryFetchOutcome {
        return try {
            val remoteClient = FinTrackRemoteClient(
                authStore = authStore,
                onSessionExpired = { /* stop quietly on 401 */ }
            )
            val response = remoteClient.service().getMorningSummary()
            when (response.code()) {
                200 -> {
                    val body = response.body()
                    if (body == null || (body.title.isBlank() && body.message.isBlank())) {
                        MorningSummaryFetchOutcome.TransientFailure
                    } else {
                        MorningSummaryFetchOutcome.Success200(
                            date = body.date.trim().ifEmpty { fallbackDate },
                            title = body.title.trim().ifEmpty { "Your morning summary" },
                            message = body.message,
                            priority = body.priority.trim().ifEmpty { "default" }
                        )
                    }
                }
                204 -> MorningSummaryFetchOutcome.NoContent204
                401 -> MorningSummaryFetchOutcome.Unauthorized401
                404 -> MorningSummaryFetchOutcome.NotFound404
                else -> MorningSummaryFetchOutcome.TransientFailure
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            MorningSummaryFetchOutcome.TransientFailure
        }
    }

    companion object {
        const val UNIQUE_PERIODIC_WORK_NAME = "fintrack_morning_summary"

        fun schedulePeriodic(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = PeriodicWorkRequestBuilder<MorningSummaryWorker>(1, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(
                        UNIQUE_PERIODIC_WORK_NAME,
                        ExistingPeriodicWorkPolicy.KEEP,
                        request
                    )
            }
        }

        fun cancel(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .cancelUniqueWork(UNIQUE_PERIODIC_WORK_NAME)
            }
        }
    }
}
