package com.example.notifications

import android.Manifest
import android.app.Notification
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
import com.example.domain.MorningSummarySchedule

/**
 * Posts privacy-safe local notifications for the daily morning summary across two channels:
 * - Default channel ("Morning summary") for routine updates.
 * - High-priority channel ("Low balance alerts") when server priority is "high".
 * Never logs the morning summary message.
 */
class MorningSummaryNotificationHelper(private val context: Context) {

    init {
        ensureChannels()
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

    fun areNotificationsAllowed(): Boolean {
        if (!hasNotificationPermission()) return false
        return runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(false)
    }

    fun postSummaryNotification(summary: MorningSummaryData): Boolean {
        if (!areNotificationsAllowed()) return false
        ensureChannels()

        val channelId = if (summary.isHighPriority) CHANNEL_ID_HIGH else CHANNEL_ID_DEFAULT
        val priority = if (summary.isHighPriority) {
            NotificationCompat.PRIORITY_HIGH
        } else {
            NotificationCompat.PRIORITY_DEFAULT
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_MORNING_SUMMARY
            putExtra(EXTRA_OPEN_MORNING_SUMMARY, true)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_SUMMARY,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val publicNotification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.morning_summary_lockscreen_title))
            .setContentText(context.getString(R.string.morning_summary_lockscreen_body))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()

        val collapsedText = MorningSummarySchedule.firstNonBlankLine(
            message = summary.message,
            fallback = summary.title
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(summary.title)
            .setContentText(collapsedText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary.message))
            .setPriority(priority)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    fun cancelNotification() {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }

    private fun ensureChannels() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        if (manager.getNotificationChannel(CHANNEL_ID_DEFAULT) == null) {
            val defaultChannel = NotificationChannel(
                CHANNEL_ID_DEFAULT,
                context.getString(R.string.morning_summary_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.morning_summary_channel_desc)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(defaultChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_ID_HIGH) == null) {
            val highChannel = NotificationChannel(
                CHANNEL_ID_HIGH,
                context.getString(R.string.morning_summary_high_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.morning_summary_high_channel_desc)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(highChannel)
        }
    }

    companion object {
        const val CHANNEL_ID_DEFAULT = "fintrack_morning_summary"
        const val CHANNEL_ID_HIGH = "fintrack_low_balance_alerts"
        const val ACTION_OPEN_MORNING_SUMMARY = "com.example.notifications.ACTION_OPEN_MORNING_SUMMARY"
        const val EXTRA_OPEN_MORNING_SUMMARY = "com.example.notifications.EXTRA_OPEN_MORNING_SUMMARY"
        const val REQUEST_CODE_OPEN_SUMMARY = 50_001
        const val NOTIFICATION_ID = 50_001
    }
}
