package com.example.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.MainActivity

/**
 * Builds explicit deep-link intents and immutable PendingIntents for FinTrack widget taps.
 * All widget taps launch MainActivity so the existing biometric lock gate runs before navigation.
 */
object WidgetIntents {

    const val EXTRA_WIDGET_DESTINATION = "com.example.widget.EXTRA_WIDGET_DESTINATION"

    const val DEST_HOME = "home"
    const val DEST_QUICK_ADD = "quick_add"
    const val DEST_SUBSCRIPTIONS = "subscriptions"
    const val DEST_LEDGER = "ledger"
    const val DEST_DEBTS = "debts"
    const val DEST_SAVINGS = "savings"

    private const val REQUEST_CODE_HOME = 4101
    private const val REQUEST_CODE_QUICK_ADD = 4102
    private const val REQUEST_CODE_SUBSCRIPTIONS = 4103
    private const val REQUEST_CODE_LEDGER = 4104
    private const val REQUEST_CODE_DEBTS = 4105
    private const val REQUEST_CODE_SAVINGS = 4106

    fun createLaunchIntent(context: Context, destination: String): Intent {
        val normalized = normalizeDestination(destination)
        return Intent(context.applicationContext, MainActivity::class.java).apply {
            action = "com.example.widget.ACTION_OPEN_$normalized"
            data = Uri.parse("fintrack://widget/$normalized")
            putExtra(EXTRA_WIDGET_DESTINATION, normalized)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
    }

    fun createImmutablePendingIntent(context: Context, destination: String): PendingIntent {
        val normalized = normalizeDestination(destination)
        val requestCode = when (normalized) {
            DEST_QUICK_ADD -> REQUEST_CODE_QUICK_ADD
            DEST_SUBSCRIPTIONS -> REQUEST_CODE_SUBSCRIPTIONS
            DEST_LEDGER -> REQUEST_CODE_LEDGER
            DEST_DEBTS -> REQUEST_CODE_DEBTS
            DEST_SAVINGS -> REQUEST_CODE_SAVINGS
            else -> REQUEST_CODE_HOME
        }
        return PendingIntent.getActivity(
            context.applicationContext,
            requestCode,
            createLaunchIntent(context, normalized),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun destinationForBill(isSubscription: Boolean): String =
        if (isSubscription) DEST_SUBSCRIPTIONS else DEST_LEDGER

    fun normalizeDestination(raw: String?): String = when (raw?.trim()?.lowercase()) {
        DEST_QUICK_ADD -> DEST_QUICK_ADD
        DEST_SUBSCRIPTIONS -> DEST_SUBSCRIPTIONS
        DEST_LEDGER -> DEST_LEDGER
        DEST_DEBTS -> DEST_DEBTS
        DEST_SAVINGS -> DEST_SAVINGS
        else -> DEST_HOME
    }
}
