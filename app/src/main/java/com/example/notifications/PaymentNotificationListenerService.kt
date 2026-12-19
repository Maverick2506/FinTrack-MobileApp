package com.example.notifications

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.example.data.PaymentPromptStore
import com.example.domain.NotificationTextFields
import com.example.domain.PaymentNotificationParser
import com.example.domain.PaymentParseOutcome

data class IncomingNotificationMeta(
    val packageName: String,
    val selfPackageName: String,
    val notificationKey: String?,
    val postTimeMillis: Long,
    val isOngoing: Boolean,
    val isGroupSummary: Boolean
)

enum class NotificationProcessStatus {
    DISABLED,
    SKIPPED_SELF_OR_SYSTEM_FLAG,
    DROPPED_PACKAGE_NOT_ENABLED,
    IGNORED_BY_PARSER,
    PARSED_PAYMENT
}

/**
 * Pure, testable notification filter & dispatch pipeline used by [PaymentNotificationListenerService].
 * - Does nothing unless Payment prompts is enabled.
 * - Skips FinTrack's own, ongoing, and group-summary notifications.
 * - Uses [PaymentNotificationParser.parseIfAllowed] so the package is checked before any text is read.
 * - Never logs text, never calls network APIs, never saves transactions automatically.
 */
object PaymentNotificationProcessor {

    fun process(
        meta: IncomingNotificationMeta,
        enabled: Boolean,
        enabledPackages: Set<String>,
        onObservePackage: (String) -> Unit,
        textProvider: () -> NotificationTextFields,
        onParsed: (parsed: PaymentParseOutcome.Parsed, arrivedAtMillis: Long) -> Unit,
        nowMillis: Long = System.currentTimeMillis()
    ): NotificationProcessStatus {
        if (!enabled) return NotificationProcessStatus.DISABLED

        val pkg = meta.packageName.trim()
        if (pkg.isEmpty() ||
            pkg.equals(meta.selfPackageName, ignoreCase = true) ||
            meta.isOngoing ||
            meta.isGroupSummary
        ) {
            return NotificationProcessStatus.SKIPPED_SELF_OR_SYSTEM_FLAG
        }

        // Record ONLY the package name so Settings can offer observed apps to toggle on.
        onObservePackage(pkg)

        // Check package allowlist BEFORE reading any notification text.
        val outcome = PaymentNotificationParser.parseIfAllowed(
            packageName = pkg,
            enabledPackages = enabledPackages,
            textProvider = textProvider
        ) ?: return NotificationProcessStatus.DROPPED_PACKAGE_NOT_ENABLED

        return when (outcome) {
            is PaymentParseOutcome.Ignored -> NotificationProcessStatus.IGNORED_BY_PARSER
            is PaymentParseOutcome.Parsed -> {
                val arrivedAt = if (meta.postTimeMillis > 0L) meta.postTimeMillis else nowMillis
                onParsed(outcome, arrivedAt)
                NotificationProcessStatus.PARSED_PAYMENT
            }
        }
    }
}

/**
 * Background NotificationListenerService for Payment prompts.
 * Works even when FinTrack is closed, processes only enabled packages, never logs or transmits
 * notification text, and never saves transactions automatically.
 */
class PaymentNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        val store = PaymentPromptStore.getInstance(applicationContext)
        val state = store.reloadFromDisk()
        if (!state.enabled) return
        val selfPkg = applicationContext.packageName
        runCatching {
            activeNotifications?.forEach { sbn ->
                val notification = sbn.notification ?: return@forEach
                val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
                val isOngoing = sbn.isOngoing || (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
                val pkg = sbn.packageName?.trim().orEmpty()
                if (pkg.isNotEmpty() && !pkg.equals(selfPkg, ignoreCase = true) && !isOngoing && !isGroupSummary) {
                    store.recordObservedPackage(pkg)
                }
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val store = PaymentPromptStore.getInstance(applicationContext)
        val state = store.reloadFromDisk()
        val notification = sbn.notification ?: return
        val flags = notification.flags

        val meta = IncomingNotificationMeta(
            packageName = sbn.packageName.orEmpty(),
            selfPackageName = applicationContext.packageName,
            notificationKey = sbn.key,
            postTimeMillis = sbn.postTime,
            isOngoing = sbn.isOngoing || (flags and Notification.FLAG_ONGOING_EVENT) != 0,
            isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0
        )

        PaymentNotificationProcessor.process(
            meta = meta,
            enabled = state.enabled,
            enabledPackages = state.enabledPackages,
            onObservePackage = { pkg -> store.recordObservedPackage(pkg) },
            textProvider = {
                val extras = notification.extras
                NotificationTextFields(
                    title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                    text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
                    bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
                    subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
                )
            },
            onParsed = { parsed, arrivedAtMillis ->
                val ingest = store.ingestParsed(
                    sourcePackage = meta.packageName,
                    parsed = parsed,
                    notificationKey = meta.notificationKey,
                    arrivedAtMillis = arrivedAtMillis
                )
                val prompt = ingest.resultingPrompt
                if (prompt != null) {
                    if (ingest.shouldNotify) {
                        PaymentPromptNotificationHelper(applicationContext).postPromptNotification(prompt, silentUpdate = false)
                    } else if (ingest.shouldSilentlyUpdateNotification) {
                        PaymentPromptNotificationHelper(applicationContext).postPromptNotification(prompt, silentUpdate = true)
                    }
                }
            }
        )
    }

    companion object {
        fun isNotificationAccessEnabled(context: Context): Boolean {
            return runCatching {
                NotificationManagerCompat
                    .getEnabledListenerPackages(context.applicationContext)
                    .contains(context.packageName)
            }.getOrDefault(false)
        }
    }
}
