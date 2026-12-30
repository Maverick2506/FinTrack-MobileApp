package com.example.domain

enum class SettingsSectionId {
    MORNING_SUMMARY,
    PAYMENT_PROMPTS,
    FORECAST_AND_PAY,
    WIDGET,
    APP_LOCK,
    THEME,
    AI_USAGE,
    ACCOUNT_AND_SYNC
}

enum class AppLockAvailability {
    READY,
    NONE_ENROLLED,
    UNAVAILABLE,
    NO_HARDWARE
}

data class SettingsStatusSummary(
    val text: String,
    val isWarning: Boolean = false
)

/**
 * Pure Kotlin status copy and default-expansion logic for the More -> Settings tab.
 * Contains no Android imports.
 */
object SettingsStatus {

    fun morningSummary(enabled: Boolean): SettingsStatusSummary {
        return if (enabled) {
            SettingsStatusSummary(text = "Around 8 am, with your week on Sundays")
        } else {
            SettingsStatusSummary(text = "Off")
        }
    }

    fun paymentPrompts(
        enabled: Boolean,
        notificationAccessEnabled: Boolean,
        hasNotificationPermission: Boolean,
        enabledAppCount: Int,
        pendingCount: Int
    ): SettingsStatusSummary {
        if (!enabled) {
            return SettingsStatusSummary(text = "Off")
        }
        if (!notificationAccessEnabled) {
            return SettingsStatusSummary(text = "Needs notification access", isWarning = true)
        }
        if (!hasNotificationPermission) {
            return SettingsStatusSummary(text = "Notifications are blocked", isWarning = true)
        }
        if (pendingCount > 0) {
            return SettingsStatusSummary(text = "On, $pendingCount waiting")
        }
        val safeCount = enabledAppCount.coerceAtLeast(0)
        val appWord = if (safeCount == 1) "app" else "apps"
        return SettingsStatusSummary(text = "On, $safeCount $appWord")
    }

    fun forecastAndPay(
        forecastBuffer: Double,
        selectedPayLabel: String?
    ): SettingsStatusSummary {
        val cushion = FormatUtils.formatCurrency(forecastBuffer)
        val payName = selectedPayLabel?.trim()?.takeIf { it.isNotEmpty() }
        val text = if (payName != null) {
            "Cushion $cushion, pay: $payName"
        } else {
            "Cushion $cushion, pay detected automatically"
        }
        return SettingsStatusSummary(text = text)
    }

    fun usesRealPaycheques(forecast: CashForecast): Boolean {
        if (!forecast.isServerForecast || forecast.expectedPayActive == true) return false
        val source = forecast.incomeSource?.trim()?.lowercase().orEmpty()
        val sourceIsReal = source.contains("series") ||
            source.contains("actual") ||
            source.contains("detected") ||
            source.contains("paycheque")
        return forecast.hasPaySeries || forecast.nextPayday != null || sourceIsReal
    }

    fun expectedPay(
        expectedPayAmount: Double?,
        expectedPayNextDate: String?,
        usesRealPaycheques: Boolean
    ): String {
        if (usesRealPaycheques) {
            return "Not used now: your real paycheques are used"
        }
        val amt = expectedPayAmount?.takeIf { it > 0.0 }
        val nextDate = expectedPayNextDate?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            amt != null && nextDate != null ->
                "${FormatUtils.formatCurrency(amt, showCents = false)} · Next ${FormatUtils.formatShortDate(nextDate)}"
            amt != null ->
                FormatUtils.formatCurrency(amt, showCents = false)
            else -> "Not set"
        }
    }

    fun widget(hideAmounts: Boolean): SettingsStatusSummary {
        return SettingsStatusSummary(
            text = if (hideAmounts) "Amounts hidden" else "Amounts shown"
        )
    }

    fun appLock(
        enabled: Boolean,
        availability: AppLockAvailability,
        relockTimeoutSeconds: Int
    ): SettingsStatusSummary {
        return when (availability) {
            AppLockAvailability.NONE_ENROLLED -> SettingsStatusSummary(
                text = "No screen lock set up",
                isWarning = true
            )
            AppLockAvailability.NO_HARDWARE,
            AppLockAvailability.UNAVAILABLE -> SettingsStatusSummary(
                text = "Unavailable on this device",
                isWarning = false
            )
            AppLockAvailability.READY -> {
                if (!enabled) {
                    SettingsStatusSummary(text = "Off")
                } else {
                    SettingsStatusSummary(text = "On, ${formatRelockPhrase(relockTimeoutSeconds)}")
                }
            }
        }
    }

    fun theme(themeDisplayName: String): SettingsStatusSummary {
        return SettingsStatusSummary(text = themeDisplayName.trim())
    }

    fun aiUsage(
        used: Int?,
        limit: Int?,
        remaining: Int? = null
    ): SettingsStatusSummary {
        if (used == null) {
            return SettingsStatusSummary(text = "Not loaded yet")
        }
        val text = when {
            limit != null && limit > 0 -> "$used of $limit calls today"
            limit != null && limit == 0 -> "$used of 0 calls today"
            remaining != null -> "$used calls today ($remaining left)"
            else -> "$used calls today"
        }
        return SettingsStatusSummary(text = text)
    }

    fun accountAndSync(
        isConnected: Boolean,
        isOfflineMode: Boolean,
        isSyncing: Boolean,
        syncError: String?,
        authError: String?
    ): SettingsStatusSummary {
        if (!isConnected) {
            val reason = authError?.trim()?.takeIf { it.isNotEmpty() }
                ?: if (isOfflineMode) "Offline (local only)" else "Not signed in"
            return SettingsStatusSummary(text = reason, isWarning = true)
        }
        val cleanSyncError = syncError?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanSyncError != null) {
            return SettingsStatusSummary(text = "Sync failed: $cleanSyncError", isWarning = true)
        }
        if (isSyncing) {
            return SettingsStatusSummary(text = "Syncing...")
        }
        return SettingsStatusSummary(text = "Connected")
    }

    /**
     * Sections start collapsed unless one of the problem sections needs attention.
     */
    fun defaultExpandedSections(
        paymentPromptsStatus: SettingsStatusSummary,
        appLockStatus: SettingsStatusSummary,
        accountAndSyncStatus: SettingsStatusSummary
    ): Set<SettingsSectionId> = buildSet {
        if (paymentPromptsStatus.isWarning) add(SettingsSectionId.PAYMENT_PROMPTS)
        if (appLockStatus.isWarning) add(SettingsSectionId.APP_LOCK)
        if (accountAndSyncStatus.isWarning) add(SettingsSectionId.ACCOUNT_AND_SYNC)
    }

    private fun formatRelockPhrase(seconds: Int): String {
        if (seconds <= 0) return "locks immediately"
        if (seconds % 60 == 0) {
            val minutes = seconds / 60
            return if (minutes == 1) "locks after 1 minute" else "locks after $minutes minutes"
        }
        return if (seconds == 1) "locks after 1 second" else "locks after $seconds seconds"
    }
}
