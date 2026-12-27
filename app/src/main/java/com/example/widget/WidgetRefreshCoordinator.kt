package com.example.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.model.FinTrackSnapshot
import com.example.data.remote.FinTrackBackendSync
import com.example.data.remote.FinTrackRemoteClient
import com.example.data.remote.SecureAuthStore
import com.example.domain.CashForecast
import com.example.domain.FormatUtils
import retrofit2.HttpException
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class WidgetRefreshOutcome {
    UPDATED,
    NO_SESSION,
    SESSION_EXPIRED,
    FAILED_KEPT_LAST
}

/**
 * Pure read-only coordinator for widget refreshes, session expiry, and sign-out cleanup.
 * Background refresh ONLY reads data from the server, NEVER writes to FinTrackRepository,
 * and NEVER sends queued changes. Before saving, it re-checks that the exact same session
 * token is still signed in so a refresh completing after sign-out cannot resurrect data.
 */
class WidgetRefreshCoordinator(
    private val currentSessionToken: () -> String?,
    private val fetchRemoteSnapshot: suspend (FinTrackSnapshot) -> Result<FinTrackSnapshot>,
    private val fetchServerForecast: suspend (FinTrackSnapshot) -> Result<CashForecast>,
    private val widgetStore: WidgetSnapshotStorage,
    private val onWidgetsUpdated: suspend () -> Unit,
    private val onCancelScheduledWork: () -> Unit,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val todayProvider: () -> LocalDate = { FormatUtils.torontoToday() },
    private val currentMonthProvider: () -> YearMonth = { YearMonth.from(todayProvider()) },
    private val isUnauthorizedError: (Throwable) -> Boolean = {
        (it as? HttpException)?.code() == 401
    }
) {

    private fun isSameSessionStillActive(startingToken: String): Boolean {
        val activeToken = currentSessionToken()?.takeIf { it.isNotBlank() }
        return activeToken != null && activeToken == startingToken
    }

    suspend fun refresh(sessionExpiredFlag: () -> Boolean = { false }): WidgetRefreshOutcome {
        val startingToken = currentSessionToken()?.takeIf { it.isNotBlank() }
        if (startingToken == null) {
            val existing = widgetStore.readSnapshot()
            if (existing.status == WidgetStatus.SESSION_EXPIRED) {
                onWidgetsUpdated()
                return WidgetRefreshOutcome.SESSION_EXPIRED
            }
            return WidgetRefreshOutcome.NO_SESSION
        }

        val remoteResult = fetchRemoteSnapshot(FinTrackSnapshot())
        val remoteSnapshot = remoteResult.getOrElse { err ->
            // If user signed out or switched sessions while the request was in flight,
            // never resurrect data or overwrite a clean sign-out with SESSION_EXPIRED.
            if (!isSameSessionStillActive(startingToken)) {
                return WidgetRefreshOutcome.NO_SESSION
            }
            return if (sessionExpiredFlag() || isUnauthorizedError(err)) {
                handleSessionExpired()
                WidgetRefreshOutcome.SESSION_EXPIRED
            } else {
                // Keep last saved snapshot and its timestamp untouched
                WidgetRefreshOutcome.FAILED_KEPT_LAST
            }
        }

        if (!isSameSessionStillActive(startingToken)) {
            return WidgetRefreshOutcome.NO_SESSION
        }

        val forecastResult = fetchServerForecast(remoteSnapshot)
        val forecastErr = forecastResult.exceptionOrNull()
        if (!isSameSessionStillActive(startingToken)) {
            return WidgetRefreshOutcome.NO_SESSION
        }
        if (forecastErr != null && (sessionExpiredFlag() || isUnauthorizedError(forecastErr))) {
            handleSessionExpired()
            return WidgetRefreshOutcome.SESSION_EXPIRED
        }

        val today = todayProvider()
        val previousWidgetSnapshot = widgetStore.readSnapshot()
        val overviewPreferences = widgetStore.readOverviewPreferences()
        val widgetSnapshot = WidgetSnapshotMapper.fromSnapshot(
            snapshot = remoteSnapshot,
            serverForecast = forecastResult.getOrNull(),
            updatedAtEpochMillis = clock(),
            today = today,
            currentMonth = currentMonthProvider(),
            checkingAvailable = remoteSnapshot.hasDashboardChecking,
            previousSnapshot = previousWidgetSnapshot,
            overviewPreferences = overviewPreferences
        )

        // Final session check immediately before persisting to the widget store.
        if (!isSameSessionStillActive(startingToken)) {
            return WidgetRefreshOutcome.NO_SESSION
        }

        widgetStore.saveSnapshot(widgetSnapshot)
        onWidgetsUpdated()
        return WidgetRefreshOutcome.UPDATED
    }

    suspend fun handleSessionExpired() {
        widgetStore.saveSnapshot(WidgetSnapshot(status = WidgetStatus.SESSION_EXPIRED))
        onCancelScheduledWork()
        onWidgetsUpdated()
    }

    suspend fun handleSignOut() {
        widgetStore.clearSnapshot()
        onCancelScheduledWork()
        onWidgetsUpdated()
    }
}

/**
 * Unique WorkManager job that refreshes widget data roughly every hour when online,
 * and also handles manual refresh button taps from the Overview widget.
 * Strictly read-only: never writes to FinTrackRepository, never drains PendingSyncQueue,
 * and never writes anything to the server.
 */
class WidgetRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val authStore = SecureAuthStore(context)
        val widgetStore = WidgetSnapshotStore.getInstance(context)
        val sessionExpired = AtomicBoolean(false)

        val remoteClient = FinTrackRemoteClient(
            authStore = authStore,
            onSessionExpired = { sessionExpired.set(true) }
        )
        val backend = FinTrackBackendSync(authStore, remoteClient)

        val coordinator = WidgetRefreshCoordinator(
            currentSessionToken = { authStore.getToken() },
            fetchRemoteSnapshot = { base -> backend.fetchFullSnapshot(base) },
            fetchServerForecast = { snap ->
                backend.fetchServerForecast(
                    days = 60,
                    fallbackBuffer = snap.settings.forecastBuffer,
                    fallbackBalance = snap.settings.checkingBalance
                )
            },
            widgetStore = widgetStore,
            onWidgetsUpdated = { WidgetUpdater.updateAllWidgets(context) },
            onCancelScheduledWork = { cancelAll(context) }
        )

        coordinator.refresh(sessionExpiredFlag = { sessionExpired.get() })
        return Result.success()
    }

    companion object {
        const val UNIQUE_PERIODIC_WORK_NAME = "fintrack_widget_hourly_refresh"
        const val UNIQUE_IMMEDIATE_WORK_NAME = "fintrack_widget_manual_refresh"

        fun schedulePeriodic(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = PeriodicWorkRequestBuilder<WidgetRefreshWorker>(1, TimeUnit.HOURS)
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

        fun triggerImmediateRefresh(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val request = OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniqueWork(
                        UNIQUE_IMMEDIATE_WORK_NAME,
                        ExistingWorkPolicy.REPLACE,
                        request
                    )
            }
        }

        fun cancelAll(context: Context) {
            runCatching {
                val wm = WorkManager.getInstance(context.applicationContext)
                wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK_NAME)
                wm.cancelUniqueWork(UNIQUE_IMMEDIATE_WORK_NAME)
            }
        }
    }
}
