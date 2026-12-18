package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.MainActivity
import com.example.R
import com.example.domain.FormatUtils
import com.example.domain.PaymentReminder
import com.example.domain.ReminderKind
import com.example.domain.ReminderUrgency
import java.util.concurrent.TimeUnit

/**
 * Posts deduplicated Android system notifications for upcoming & overdue bills,
 * recurring subscriptions, and credit card due dates, and manages the periodic
 * WorkManager background reminder check.
 */
class BillReminderNotificationHelper(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        ensureChannel()
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun syncBackgroundSchedule(enabled: Boolean) {
        val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        if (enabled) {
            val request = PeriodicWorkRequestBuilder<BillReminderWorker>(12, TimeUnit.HOURS).build()
            workManager.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        } else {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }

    fun notifyUpcomingReminders(reminders: List<PaymentReminder>, enabled: Boolean): Int {
        if (!enabled || reminders.isEmpty() || !hasNotificationPermission()) return 0

        ensureChannel()
        val sentKeys = prefs.getStringSet(KEY_SENT_REMINDERS, emptySet())?.toMutableSet() ?: mutableSetOf()
        val fresh = reminders.filter { it.reminderKey !in sentKeys }
        if (fresh.isEmpty()) return 0

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            2001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationManager = NotificationManagerCompat.from(context)
        var posted = 0

        // If 4+ reminders trigger at once, post a clean summary notification instead of flooding the shade
        if (fresh.size >= 4) {
            val totalDue = fresh.sumOf { it.amount }
            val overdueCount = fresh.count { it.urgency == ReminderUrgency.OVERDUE }
            val title = if (overdueCount > 0) {
                "$overdueCount overdue & ${fresh.size - overdueCount} upcoming payments"
            } else {
                "${fresh.size} upcoming bills & subscriptions"
            }
            val lines = fresh.take(5).joinToString("\n") { r ->
                "• ${r.title}: ${FormatUtils.formatCurrency(r.amount)} (${r.countdownLabel().lowercase()})"
            }
            val summaryBody = "Total ${FormatUtils.formatCurrency(totalDue)}:\n$lines"

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText("Total ${FormatUtils.formatCurrency(totalDue)} due soon")
                .setStyle(NotificationCompat.BigTextStyle().bigText(summaryBody))
                .setPriority(
                    if (overdueCount > 0) NotificationCompat.PRIORITY_HIGH
                    else NotificationCompat.PRIORITY_DEFAULT
                )
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            runCatching {
                notificationManager.notify(SUMMARY_NOTIFICATION_ID, notification)
                fresh.forEach { sentKeys.add(it.reminderKey) }
                posted = fresh.size
            }
        } else {
            fresh.forEach { reminder ->
                val kindPrefix = when (reminder.kind) {
                    ReminderKind.SUBSCRIPTION -> "Subscription"
                    ReminderKind.CREDIT_CARD -> "Card payment"
                    ReminderKind.BILL -> "Bill"
                }
                val title = when (reminder.urgency) {
                    ReminderUrgency.OVERDUE -> "Overdue: ${reminder.title}"
                    ReminderUrgency.DUE_TODAY -> "Due today: ${reminder.title}"
                    ReminderUrgency.UPCOMING -> when (reminder.daysUntilDue) {
                        1 -> "Due tomorrow: ${reminder.title}"
                        else -> "Upcoming in ${reminder.daysUntilDue} days: ${reminder.title}"
                    }
                }
                val body = "$kindPrefix · ${FormatUtils.formatCurrency(reminder.amount)} on " +
                    "${FormatUtils.formatShortDate(reminder.dueDate)} (${reminder.accountName})"

                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                    .setPriority(
                        if (reminder.urgency == ReminderUrgency.OVERDUE || reminder.urgency == ReminderUrgency.DUE_TODAY) {
                            NotificationCompat.PRIORITY_HIGH
                        } else {
                            NotificationCompat.PRIORITY_DEFAULT
                        }
                    )
                    .setAutoCancel(true)
                    .setContentIntent(pendingIntent)
                    .build()

                runCatching {
                    notificationManager.notify(reminder.reminderKey.hashCode(), notification)
                    sentKeys.add(reminder.reminderKey)
                    posted++
                }
            }
        }

        val trimmed = if (sentKeys.size > 100) sentKeys.toList().takeLast(100).toSet() else sentKeys
        prefs.edit().putStringSet(KEY_SENT_REMINDERS, trimmed).apply()
        return posted
    }

    fun resetSentHistory() {
        prefs.edit().remove(KEY_SENT_REMINDERS).apply()
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.bill_reminders_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.bill_reminders_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "fintrack_bill_reminders"
        private const val PREFS_NAME = "fintrack_bill_reminders_v1"
        private const val KEY_SENT_REMINDERS = "sent_reminder_keys"
        private const val UNIQUE_WORK_NAME = "fintrack_periodic_bill_reminders"
        private const val SUMMARY_NOTIFICATION_ID = 2099
    }
}
