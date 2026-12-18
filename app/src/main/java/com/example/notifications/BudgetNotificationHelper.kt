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
import com.example.MainActivity
import com.example.R
import com.example.domain.BudgetAlert
import com.example.domain.BudgetAlertSeverity
import com.example.domain.FormatUtils

/**
 * Posts non-duplicate Android system notifications when current-month spending
 * crosses an approaching or exceeded monthly budget threshold.
 */
class BudgetNotificationHelper(private val context: Context) {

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

    fun notifyNewAlerts(alerts: List<BudgetAlert>, enabled: Boolean) {
        if (!enabled || alerts.isEmpty() || !hasNotificationPermission()) return

        ensureChannel()
        val sentKeys = prefs.getStringSet(KEY_SENT_ALERTS, emptySet())?.toMutableSet() ?: mutableSetOf()
        val freshAlerts = alerts.filter { it.alertKey !in sentKeys }
        if (freshAlerts.isEmpty()) return

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notificationManager = NotificationManagerCompat.from(context)
        freshAlerts.forEach { alert ->
            val title = when (alert.severity) {
                BudgetAlertSeverity.EXCEEDED -> "${alert.category} budget exceeded"
                BudgetAlertSeverity.APPROACHING -> "${alert.category} nearing budget limit"
            }
            val body = when (alert.severity) {
                BudgetAlertSeverity.EXCEEDED ->
                    "Spent ${FormatUtils.formatCurrency(alert.spent)} of ${FormatUtils.formatCurrency(alert.limit)} " +
                        "(${FormatUtils.formatCurrency(alert.overAmount)} over limit)."
                BudgetAlertSeverity.APPROACHING ->
                    "Reached ${alert.percentUsed.toInt()}% of your ${FormatUtils.formatCurrency(alert.limit)} limit " +
                        "(${FormatUtils.formatCurrency(alert.remaining)} left)."
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(
                    if (alert.severity == BudgetAlertSeverity.EXCEEDED) {
                        NotificationCompat.PRIORITY_HIGH
                    } else {
                        NotificationCompat.PRIORITY_DEFAULT
                    }
                )
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            runCatching {
                notificationManager.notify(alert.alertKey.hashCode(), notification)
                sentKeys.add(alert.alertKey)
            }
        }

        // Keep only the most recent 60 sent keys so preferences stay tiny
        val trimmed = if (sentKeys.size > 60) sentKeys.toList().takeLast(60).toSet() else sentKeys
        prefs.edit().putStringSet(KEY_SENT_ALERTS, trimmed).apply()
    }

    fun clearSentHistoryForCategory(category: String) {
        val sentKeys = prefs.getStringSet(KEY_SENT_ALERTS, emptySet())?.toMutableSet() ?: return
        val updated = sentKeys.filterNot { it.contains("_${category}_") }.toSet()
        prefs.edit().putStringSet(KEY_SENT_ALERTS, updated).apply()
    }

    fun resetAllSentHistory() {
        prefs.edit().remove(KEY_SENT_ALERTS).apply()
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.budget_alerts_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.budget_alerts_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "fintrack_budget_alerts"
        private const val PREFS_NAME = "fintrack_budget_notifications_v1"
        private const val KEY_SENT_ALERTS = "sent_alert_keys"
    }
}
