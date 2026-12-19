package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.PaymentPromptStore

/**
 * Handles the "Ignore" notification action for pending payment prompts without opening the app.
 */
class PaymentPromptActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != PaymentPromptNotificationHelper.ACTION_IGNORE_PAYMENT_PROMPT) return
        val promptId = intent.getStringExtra(PaymentPromptNotificationHelper.EXTRA_RECORD_PAYMENT_PROMPT_ID)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return
        PaymentPromptStore.getInstance(context).markDismissed(promptId)
        PaymentPromptNotificationHelper(context).cancelPromptNotification(promptId)
    }
}
