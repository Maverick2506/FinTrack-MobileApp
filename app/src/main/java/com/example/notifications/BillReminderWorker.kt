package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.model.FinTrackSnapshot
import com.example.data.remote.SecureAuthStore
import com.example.domain.BillReminderEngine
import com.example.domain.MorningSummarySchedule
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Periodic WorkManager worker that checks cached FinTrack bills, recurring subscriptions,
 * and credit card due dates and posts Android reminders when due soon or overdue.
 */
class BillReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    override suspend fun doWork(): Result {
        val storeFile = File(applicationContext.filesDir, "fintrack_store_v1.json")
        if (!storeFile.exists()) return Result.success()

        val snapshot = runCatching {
            json.decodeFromString<FinTrackSnapshot>(storeFile.readText())
        }.getOrNull() ?: return Result.success()

        if (!snapshot.settings.billRemindersEnabled) return Result.success()

        val reminders = BillReminderEngine.evaluate(
            transactions = snapshot.transactions,
            creditCards = snapshot.creditCards,
            leadDays = snapshot.settings.billReminderLeadDays
        )
        val morningSummaryEnabled = MorningSummaryStore.getInstance(applicationContext).isEnabled()
        val isSignedIn = !SecureAuthStore(applicationContext).getToken().isNullOrBlank()
        val remindersToNotify = MorningSummarySchedule.filterBillReminderNotifications(
            reminders = reminders,
            morningSummaryEnabled = morningSummaryEnabled,
            isSignedIn = isSignedIn
        )

        val helper = BillReminderNotificationHelper(applicationContext)
        helper.notifyUpcomingReminders(
            reminders = remindersToNotify,
            enabled = snapshot.settings.billRemindersEnabled
        )
        return Result.success()
    }
}
