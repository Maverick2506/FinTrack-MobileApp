package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import com.example.notifications.MorningSummaryNotificationHelper
import com.example.notifications.PaymentPromptNotificationHelper
import com.example.ui.FinTrackApp
import com.example.ui.theme.FinTrackTheme
import com.example.widget.WidgetIntents

class MainActivity : FragmentActivity() {

    private var pendingRecordPromptId by mutableStateOf<String?>(null)
    private var pendingSharedPaymentText by mutableStateOf<String?>(null)
    private var pendingWidgetDestination by mutableStateOf<String?>(null)
    private var pendingOpenMorningSummary by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            FinTrackTheme {
                FinTrackApp(
                    launchRecordPromptId = pendingRecordPromptId,
                    onConsumedRecordPromptId = { pendingRecordPromptId = null },
                    launchSharedPaymentText = pendingSharedPaymentText,
                    onConsumedSharedPaymentText = { pendingSharedPaymentText = null },
                    launchWidgetDestination = pendingWidgetDestination,
                    onConsumedWidgetDestination = { pendingWidgetDestination = null },
                    launchOpenMorningSummary = pendingOpenMorningSummary,
                    onConsumedOpenMorningSummary = { pendingOpenMorningSummary = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(MorningSummaryNotificationHelper.EXTRA_OPEN_MORNING_SUMMARY, false)) {
            pendingOpenMorningSummary = true
            intent.removeExtra(MorningSummaryNotificationHelper.EXTRA_OPEN_MORNING_SUMMARY)
            return
        }
        val widgetDest = intent.getStringExtra(WidgetIntents.EXTRA_WIDGET_DESTINATION)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (widgetDest != null) {
            pendingWidgetDestination = WidgetIntents.normalizeDestination(widgetDest)
            intent.removeExtra(WidgetIntents.EXTRA_WIDGET_DESTINATION)
            return
        }
        val promptId = intent.getStringExtra(PaymentPromptNotificationHelper.EXTRA_RECORD_PAYMENT_PROMPT_ID)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        if (promptId != null) {
            pendingRecordPromptId = promptId
            intent.removeExtra(PaymentPromptNotificationHelper.EXTRA_RECORD_PAYMENT_PROMPT_ID)
            return
        }
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf { it.isNotEmpty() }
            if (sharedText != null) {
                pendingSharedPaymentText = sharedText
                intent.removeExtra(Intent.EXTRA_TEXT)
            }
        }
    }
}
