package com.example.domain

import java.time.ZoneId
import java.time.ZonedDateTime

sealed interface MorningSummaryFetchOutcome {
    data class Success200(
        val date: String,
        val title: String,
        val message: String,
        val priority: String = "default"
    ) : MorningSummaryFetchOutcome

    data object NoContent204 : MorningSummaryFetchOutcome
    data object Unauthorized401 : MorningSummaryFetchOutcome
    data object NotFound404 : MorningSummaryFetchOutcome
    data object TransientFailure : MorningSummaryFetchOutcome
}

data class MorningSummaryWorkerDecision(
    val saveSummary: Boolean,
    val postNotification: Boolean,
    val markDayHandled: Boolean,
    val shouldRetry: Boolean
)

enum class MorningSummaryRunResult {
    STOP_SUCCESS,
    RETRY
}

/**
 * Pure Kotlin scheduling, worker decision, and bill-reminder notification filtering logic
 * for the daily morning summary feature. Contains no Android imports.
 */
object MorningSummarySchedule {

    val TORONTO_ZONE: ZoneId = ZoneId.of("America/Toronto")
    const val WINDOW_START_HOUR: Int = 8
    const val WINDOW_END_HOUR_EXCLUSIVE: Int = 22
    const val MAX_RETRY_ATTEMPTS: Int = 3

    /**
     * Returns today's ISO date (`YYYY-MM-DD`) in `America/Toronto` for [now].
     */
    fun torontoDateString(now: ZonedDateTime): String =
        now.withZoneSameInstant(TORONTO_ZONE).toLocalDate().toString()

    /**
     * Converts [now] to `America/Toronto` and returns `true` only from 8:00 am up to
     * (not including) 10:00 pm, and only when [lastHandledDate] is not today's Toronto date.
     */
    fun shouldFetch(now: ZonedDateTime, lastHandledDate: String?): Boolean {
        val torontoNow = now.withZoneSameInstant(TORONTO_ZONE)
        val hour = torontoNow.hour
        if (hour < WINDOW_START_HOUR || hour >= WINDOW_END_HOUR_EXCLUSIVE) {
            return false
        }
        val today = torontoNow.toLocalDate().toString()
        val handled = lastHandledDate?.trim()?.takeIf { it.isNotEmpty() }
        return handled != today
    }

    /**
     * Pure decision function for [MorningSummaryWorker] after receiving a server response.
     * Enforces that if the active auth token changed or was cleared while the request was
     * in flight, nothing is saved, posted, marked handled, or retried.
     */
    fun decideWorkerAction(
        outcome: MorningSummaryFetchOutcome,
        runAttemptCount: Int,
        sameTokenStillActive: Boolean
    ): MorningSummaryWorkerDecision {
        if (!sameTokenStillActive) {
            return MorningSummaryWorkerDecision(
                saveSummary = false,
                postNotification = false,
                markDayHandled = false,
                shouldRetry = false
            )
        }
        return when (outcome) {
            is MorningSummaryFetchOutcome.Success200 -> MorningSummaryWorkerDecision(
                saveSummary = true,
                postNotification = true,
                markDayHandled = true,
                shouldRetry = false
            )
            MorningSummaryFetchOutcome.NoContent204 -> MorningSummaryWorkerDecision(
                saveSummary = false,
                postNotification = false,
                markDayHandled = true,
                shouldRetry = false
            )
            MorningSummaryFetchOutcome.Unauthorized401 -> MorningSummaryWorkerDecision(
                saveSummary = false,
                postNotification = false,
                markDayHandled = false,
                shouldRetry = false
            )
            MorningSummaryFetchOutcome.NotFound404 -> MorningSummaryWorkerDecision(
                saveSummary = false,
                postNotification = false,
                markDayHandled = false,
                shouldRetry = false
            )
            MorningSummaryFetchOutcome.TransientFailure -> MorningSummaryWorkerDecision(
                saveSummary = false,
                postNotification = false,
                markDayHandled = false,
                shouldRetry = runAttemptCount < MAX_RETRY_ATTEMPTS
            )
        }
    }

    /**
     * Executes the morning summary worker flow with injected collaborators so pre-flight guards,
     * mid-flight sign-out protection, and post-response ordering can be unit-tested cleanly.
     */
    suspend fun executeWork(
        now: ZonedDateTime,
        runAttemptCount: Int,
        isEnabled: () -> Boolean,
        getLastHandledDate: () -> String?,
        getAuthToken: () -> String?,
        areNotificationsAllowed: () -> Boolean,
        fetchSummary: suspend () -> MorningSummaryFetchOutcome,
        saveSummary: (MorningSummaryFetchOutcome.Success200) -> Unit,
        postNotification: (MorningSummaryFetchOutcome.Success200) -> Boolean,
        setLastHandledDate: (String) -> Unit
    ): MorningSummaryRunResult {
        if (!isEnabled()) return MorningSummaryRunResult.STOP_SUCCESS
        if (!shouldFetch(now, getLastHandledDate())) return MorningSummaryRunResult.STOP_SUCCESS

        val startingToken = getAuthToken()?.trim()?.takeIf { it.isNotEmpty() }
            ?: return MorningSummaryRunResult.STOP_SUCCESS
        if (!areNotificationsAllowed()) return MorningSummaryRunResult.STOP_SUCCESS

        val outcome = fetchSummary()

        val activeToken = getAuthToken()?.trim()?.takeIf { it.isNotEmpty() }
        val sameTokenStillActive = activeToken != null && activeToken == startingToken
        val decision = decideWorkerAction(
            outcome = outcome,
            runAttemptCount = runAttemptCount,
            sameTokenStillActive = sameTokenStillActive
        )

        val today = torontoDateString(now)
        if (outcome is MorningSummaryFetchOutcome.Success200 && decision.saveSummary) {
            saveSummary(outcome)
            val posted = if (decision.postNotification) {
                postNotification(outcome)
            } else {
                true
            }
            if (posted && decision.markDayHandled) {
                setLastHandledDate(today)
            }
        } else if (decision.markDayHandled) {
            setLastHandledDate(today)
        }

        return if (decision.shouldRetry) {
            MorningSummaryRunResult.RETRY
        } else {
            MorningSummaryRunResult.STOP_SUCCESS
        }
    }

    /**
     * Extracts the first non-blank line from a multi-line morning summary message for the
     * collapsed notification preview, falling back to [fallback] when empty.
     */
    fun firstNonBlankLine(message: String, fallback: String): String {
        val firstLine = message
            .lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }
        return firstLine ?: fallback.trim()
    }

    /**
     * Prevents duplicate bill reminder notifications while morning summary is enabled and the
     * user is signed in: skips [ReminderUrgency.UPCOMING] notifications while keeping
     * [ReminderUrgency.DUE_TODAY] and [ReminderUrgency.OVERDUE].
     */
    fun filterBillReminderNotifications(
        reminders: List<PaymentReminder>,
        morningSummaryEnabled: Boolean,
        isSignedIn: Boolean
    ): List<PaymentReminder> {
        if (!morningSummaryEnabled || !isSignedIn) {
            return reminders
        }
        return reminders.filter {
            it.urgency == ReminderUrgency.DUE_TODAY || it.urgency == ReminderUrgency.OVERDUE
        }
    }
}
