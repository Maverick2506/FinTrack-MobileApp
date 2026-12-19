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
import com.example.data.PendingPaymentPrompt
import com.example.domain.FormatUtils
import com.example.domain.PaymentNotificationParser

/**
 * Posts privacy-safe local notifications for pending payment prompts on their own channel.
 * - Hides amount and merchant on the lock screen (VISIBILITY_PRIVATE + generic public version).
 * - Uses immutable PendingIntents for content tap, Record, and Ignore actions.
 * - Never writes notification text to logs.
 */
class PaymentPromptNotificationHelper(private val context: Context) {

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

    fun buildPromptTitle(prompt: PendingPaymentPrompt): String {
        val merchant = prompt.merchant?.trim()?.takeIf { it.isNotEmpty() }
        val amountStr = when {
            prompt.amount != null && prompt.amount > 0.0 -> FormatUtils.formatCurrency(prompt.amount)
            !prompt.originalForeignAmount.isNullOrBlank() -> prompt.originalForeignAmount.trim()
            else -> null
        }
        return when {
            amountStr != null && merchant != null -> "Record $amountStr at $merchant?"
            amountStr != null -> "Record $amountStr payment?"
            merchant != null -> "Record payment at $merchant?"
            else -> "Record payment?"
        }
    }

    fun buildPromptBody(prompt: PendingPaymentPrompt): String {
        val dateLabel = FormatUtils.formatShortDate(
            PaymentNotificationParser.epochMillisToTorontoDate(prompt.arrivedAtMillis)
        )
        val parts = mutableListOf<String>()
        prompt.cardHint?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        if (!prompt.originalForeignAmount.isNullOrBlank()) {
            parts.add("Foreign currency · enter CAD amount")
        } else if (prompt.isIncomplete) {
            parts.add("Tap Record to review details")
        }
        parts.add(dateLabel)
        return parts.joinToString(" · ")
    }

    fun postPromptNotification(
        prompt: PendingPaymentPrompt,
        silentUpdate: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannel()

        val notificationId = notificationIdFor(prompt.id)
        val recordIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_RECORD_PAYMENT_PROMPT
            putExtra(EXTRA_RECORD_PAYMENT_PROMPT_ID, prompt.id)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val recordPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            recordIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ignoreIntent = Intent(context, PaymentPromptActionReceiver::class.java).apply {
            action = ACTION_IGNORE_PAYMENT_PROMPT
            putExtra(EXTRA_RECORD_PAYMENT_PROMPT_ID, prompt.id)
        }
        val ignorePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            ignoreIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Generic lock-screen notification hides amount and merchant completely
        val publicNotification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.payment_prompts_lockscreen_title))
            .setContentText(context.getString(R.string.payment_prompts_lockscreen_body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()

        val title = buildPromptTitle(prompt)
        val body = buildPromptBody(prompt)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setOnlyAlertOnce(true)
            .setSilent(silentUpdate)
            .setAutoCancel(true)
            .setContentIntent(recordPendingIntent)
            .addAction(0, context.getString(R.string.action_record), recordPendingIntent)
            .addAction(0, context.getString(R.string.action_ignore), ignorePendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }

    fun cancelPromptNotification(promptId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationIdFor(promptId))
        }
    }

    fun cancelPromptNotifications(promptIds: Collection<String>) {
        val manager = NotificationManagerCompat.from(context)
        promptIds.forEach { id ->
            runCatching { manager.cancel(notificationIdFor(id)) }
        }
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.payment_prompts_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.payment_prompts_channel_desc)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "fintrack_payment_prompts"
        const val ACTION_RECORD_PAYMENT_PROMPT = "com.example.action.RECORD_PAYMENT_PROMPT"
        const val ACTION_IGNORE_PAYMENT_PROMPT = "com.example.action.IGNORE_PAYMENT_PROMPT"
        const val EXTRA_RECORD_PAYMENT_PROMPT_ID = "extra_record_payment_prompt_id"

        fun notificationIdFor(promptId: String): Int = 40_000 + (promptId.hashCode() and 0x0FFF)
    }
}
