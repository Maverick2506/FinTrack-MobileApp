package com.example.domain

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class MorningSummaryTest {

    // --- shouldFetch window & timezone tests ---

    @Test
    fun shouldFetch_windowBoundariesInToronto() {
        val zone = MorningSummarySchedule.TORONTO_ZONE
        val at0759 = ZonedDateTime.of(2026, 12, 23, 7, 59, 59, 0, zone)
        val at0800 = ZonedDateTime.of(2026, 12, 23, 8, 0, 0, 0, zone)
        val at2159 = ZonedDateTime.of(2026, 12, 23, 21, 59, 59, 0, zone)
        val at2200 = ZonedDateTime.of(2026, 12, 23, 22, 0, 0, 0, zone)

        assertFalse("07:59 Toronto should be before window", MorningSummarySchedule.shouldFetch(at0759, null))
        assertTrue("08:00 Toronto should be inside window", MorningSummarySchedule.shouldFetch(at0800, null))
        assertTrue("21:59 Toronto should be inside window", MorningSummarySchedule.shouldFetch(at2159, null))
        assertFalse("22:00 Toronto should be outside window", MorningSummarySchedule.shouldFetch(at2200, null))
    }

    @Test
    fun shouldFetch_respectsLastHandledDate() {
        val zone = MorningSummarySchedule.TORONTO_ZONE
        val morning = ZonedDateTime.of(2026, 12, 23, 9, 15, 0, 0, zone)

        assertFalse(
            "Already handled today should return false",
            MorningSummarySchedule.shouldFetch(morning, "2026-12-23")
        )
        assertTrue(
            "Handled yesterday should return true",
            MorningSummarySchedule.shouldFetch(morning, "2026-12-22")
        )
        assertTrue(
            "Never handled should return true",
            MorningSummarySchedule.shouldFetch(morning, null)
        )
    }

    @Test
    fun shouldFetch_utcAlreadyNextDayWhileTorontoStillPreviousDay() {
        // 2026-12-24T01:30Z is 2026-12-23T20:30 EST (-05:00) in America/Toronto
        val utcNextDay = ZonedDateTime.of(2026, 12, 24, 1, 30, 0, 0, ZoneOffset.UTC)
        assertEquals("2026-12-23", MorningSummarySchedule.torontoDateString(utcNextDay))

        assertFalse(
            "Handled for 2026-12-23 Toronto should block even though UTC is Dec 24",
            MorningSummarySchedule.shouldFetch(utcNextDay, "2026-12-23")
        )
        assertTrue(
            "Handled for 2026-12-22 should allow fetch at 20:30 Toronto on Dec 23",
            MorningSummarySchedule.shouldFetch(utcNextDay, "2026-12-22")
        )

        // 2026-12-24T03:00Z is 2026-12-23T22:00 EST (-05:00) -> window closed
        val utcAtToronto2200 = ZonedDateTime.of(2026, 12, 24, 3, 0, 0, 0, ZoneOffset.UTC)
        assertFalse(
            "22:00 Toronto via UTC should be outside window",
            MorningSummarySchedule.shouldFetch(utcAtToronto2200, null)
        )
    }

    @Test
    fun shouldFetch_dstSpringForwardDay_2026_03_08() {
        // Clocks spring forward at 02:00 EST -> 03:00 EDT (-04:00) on 2026-03-08
        val at0759Edt = ZonedDateTime.of(2026, 3, 8, 11, 59, 0, 0, ZoneOffset.UTC) // 07:59 EDT
        val at0800Edt = ZonedDateTime.of(2026, 3, 8, 12, 0, 0, 0, ZoneOffset.UTC)  // 08:00 EDT
        val at2159Edt = ZonedDateTime.of(2026, 3, 9, 1, 59, 0, 0, ZoneOffset.UTC)  // 21:59 EDT (Mar 8)
        val at2200Edt = ZonedDateTime.of(2026, 3, 9, 2, 0, 0, 0, ZoneOffset.UTC)   // 22:00 EDT (Mar 8)

        assertFalse(MorningSummarySchedule.shouldFetch(at0759Edt, null))
        assertTrue(MorningSummarySchedule.shouldFetch(at0800Edt, null))
        assertTrue(MorningSummarySchedule.shouldFetch(at2159Edt, "2026-03-07"))
        assertFalse(MorningSummarySchedule.shouldFetch(at2159Edt, "2026-03-08"))
        assertFalse(MorningSummarySchedule.shouldFetch(at2200Edt, null))
    }

    @Test
    fun shouldFetch_dstFallBackDay_2026_11_01() {
        // Clocks fall back at 02:00 EDT -> 01:00 EST (-05:00) on 2026-11-01
        val at0759Est = ZonedDateTime.of(2026, 11, 1, 12, 59, 0, 0, ZoneOffset.UTC) // 07:59 EST
        val at0800Est = ZonedDateTime.of(2026, 11, 1, 13, 0, 0, 0, ZoneOffset.UTC)  // 08:00 EST
        val at2159Est = ZonedDateTime.of(2026, 11, 2, 2, 59, 0, 0, ZoneOffset.UTC)  // 21:59 EST (Nov 1)
        val at2200Est = ZonedDateTime.of(2026, 11, 2, 3, 0, 0, 0, ZoneOffset.UTC)   // 22:00 EST (Nov 1)

        assertFalse(MorningSummarySchedule.shouldFetch(at0759Est, null))
        assertTrue(MorningSummarySchedule.shouldFetch(at0800Est, null))
        assertTrue(MorningSummarySchedule.shouldFetch(at2159Est, "2026-10-31"))
        assertFalse(MorningSummarySchedule.shouldFetch(at2159Est, "2026-11-01"))
        assertFalse(MorningSummarySchedule.shouldFetch(at2200Est, null))
    }

    // --- Pure worker decision tests ---

    @Test
    fun decideWorkerAction_handles200_204_401_404_andTimeoutRetries() {
        val ok200 = MorningSummarySchedule.decideWorkerAction(
            outcome = MorningSummaryFetchOutcome.Success200(
                date = "2026-12-23",
                title = "Your morning summary",
                message = "Rent due tomorrow",
                priority = "default"
            ),
            runAttemptCount = 0,
            sameTokenStillActive = true
        )
        assertEquals(
            MorningSummaryWorkerDecision(
                saveSummary = true,
                postNotification = true,
                markDayHandled = true,
                shouldRetry = false
            ),
            ok200
        )

        val noContent204 = MorningSummarySchedule.decideWorkerAction(
            outcome = MorningSummaryFetchOutcome.NoContent204,
            runAttemptCount = 0,
            sameTokenStillActive = true
        )
        assertEquals(
            MorningSummaryWorkerDecision(
                saveSummary = false,
                postNotification = false,
                markDayHandled = true,
                shouldRetry = false
            ),
            noContent204
        )

        val unauth401 = MorningSummarySchedule.decideWorkerAction(
            outcome = MorningSummaryFetchOutcome.Unauthorized401,
            runAttemptCount = 0,
            sameTokenStillActive = true
        )
        assertEquals(
            MorningSummaryWorkerDecision(
                saveSummary = false,
                postNotification = false,
                markDayHandled = false,
                shouldRetry = false
            ),
            unauth401
        )

        val notFound404 = MorningSummarySchedule.decideWorkerAction(
            outcome = MorningSummaryFetchOutcome.NotFound404,
            runAttemptCount = 0,
            sameTokenStillActive = true
        )
        assertEquals(
            MorningSummaryWorkerDecision(
                saveSummary = false,
                postNotification = false,
                markDayHandled = false,
                shouldRetry = false
            ),
            notFound404
        )

        val timeoutAttempt0 = MorningSummarySchedule.decideWorkerAction(
            outcome = MorningSummaryFetchOutcome.TransientFailure,
            runAttemptCount = 0,
            sameTokenStillActive = true
        )
        assertTrue(timeoutAttempt0.shouldRetry)
        assertFalse(timeoutAttempt0.markDayHandled)
        assertFalse(timeoutAttempt0.saveSummary)
        assertFalse(timeoutAttempt0.postNotification)

        val timeoutAttempt2 = MorningSummarySchedule.decideWorkerAction(
            outcome = MorningSummaryFetchOutcome.TransientFailure,
            runAttemptCount = 2,
            sameTokenStillActive = true
        )
        assertTrue(timeoutAttempt2.shouldRetry)

        val timeoutAttempt3 = MorningSummarySchedule.decideWorkerAction(
            outcome = MorningSummaryFetchOutcome.TransientFailure,
            runAttemptCount = 3,
            sameTokenStillActive = true
        )
        assertFalse("Should stop retrying once runAttemptCount reaches 3", timeoutAttempt3.shouldRetry)
        assertFalse(timeoutAttempt3.markDayHandled)
    }

    // --- Execution flow & sign-out mid-flight tests ---

    @Test
    fun executeWork_200_savesPostsThenMarksDayHandledInOrder() = runBlocking {
        val events = mutableListOf<String>()
        val now = ZonedDateTime.of(2026, 12, 23, 8, 5, 0, 0, MorningSummarySchedule.TORONTO_ZONE)
        var lastHandled: String? = null

        val result = MorningSummarySchedule.executeWork(
            now = now,
            runAttemptCount = 0,
            isEnabled = { true },
            getLastHandledDate = { lastHandled },
            getAuthToken = { "jwt-token-1" },
            areNotificationsAllowed = { true },
            fetchSummary = {
                events.add("fetch")
                MorningSummaryFetchOutcome.Success200(
                    date = "2026-12-23",
                    title = "Your morning summary",
                    message = "Line 1\nLine 2",
                    priority = "high"
                )
            },
            saveSummary = { events.add("save") },
            postNotification = {
                events.add("post")
                true
            },
            setLastHandledDate = { date ->
                lastHandled = date
                events.add("mark:$date")
            }
        )

        assertEquals(MorningSummaryRunResult.STOP_SUCCESS, result)
        assertEquals(listOf("fetch", "save", "post", "mark:2026-12-23"), events)
        assertEquals("2026-12-23", lastHandled)
    }

    @Test
    fun executeWork_signOutWhileRequestIsRunning_savesAndPostsNothing() = runBlocking {
        var activeToken: String? = "jwt-session-a"
        var savedCount = 0
        var postedCount = 0
        var markedDate: String? = null
        val now = ZonedDateTime.of(2026, 12, 23, 8, 30, 0, 0, MorningSummarySchedule.TORONTO_ZONE)

        val result = MorningSummarySchedule.executeWork(
            now = now,
            runAttemptCount = 0,
            isEnabled = { true },
            getLastHandledDate = { null },
            getAuthToken = { activeToken },
            areNotificationsAllowed = { true },
            fetchSummary = {
                // User signs out while HTTP call is in flight
                activeToken = null
                MorningSummaryFetchOutcome.Success200(
                    date = "2026-12-23",
                    title = "Your morning summary",
                    message = "Sensitive balance info",
                    priority = "default"
                )
            },
            saveSummary = { savedCount++ },
            postNotification = {
                postedCount++
                true
            },
            setLastHandledDate = { markedDate = it }
        )

        assertEquals(MorningSummaryRunResult.STOP_SUCCESS, result)
        assertEquals(0, savedCount)
        assertEquals(0, postedCount)
        assertNull(markedDate)
    }

    @Test
    fun executeWork_tokenSwitchedWhileRequestIsRunning_savesAndPostsNothing() = runBlocking {
        var activeToken: String? = "jwt-session-a"
        var savedCount = 0
        var postedCount = 0
        var markedDate: String? = null
        val now = ZonedDateTime.of(2026, 12, 23, 9, 0, 0, 0, MorningSummarySchedule.TORONTO_ZONE)

        val result = MorningSummarySchedule.executeWork(
            now = now,
            runAttemptCount = 0,
            isEnabled = { true },
            getLastHandledDate = { null },
            getAuthToken = { activeToken },
            areNotificationsAllowed = { true },
            fetchSummary = {
                activeToken = "jwt-session-b"
                MorningSummaryFetchOutcome.NoContent204
            },
            saveSummary = { savedCount++ },
            postNotification = {
                postedCount++
                true
            },
            setLastHandledDate = { markedDate = it }
        )

        assertEquals(MorningSummaryRunResult.STOP_SUCCESS, result)
        assertEquals(0, savedCount)
        assertEquals(0, postedCount)
        assertNull(markedDate)
    }

    @Test
    fun executeWork_preFlightGuardsSkipNetworkCall() = runBlocking {
        val now = ZonedDateTime.of(2026, 12, 23, 8, 30, 0, 0, MorningSummarySchedule.TORONTO_ZONE)
        var networkCalls = 0

        suspend fun runWith(
            enabled: Boolean = true,
            handled: String? = null,
            token: String? = "jwt",
            notifAllowed: Boolean = true
        ) {
            MorningSummarySchedule.executeWork(
                now = now,
                runAttemptCount = 0,
                isEnabled = { enabled },
                getLastHandledDate = { handled },
                getAuthToken = { token },
                areNotificationsAllowed = { notifAllowed },
                fetchSummary = {
                    networkCalls++
                    MorningSummaryFetchOutcome.NoContent204
                },
                saveSummary = {},
                postNotification = { true },
                setLastHandledDate = {}
            )
        }

        runWith(enabled = false)
        runWith(handled = "2026-12-23")
        runWith(token = null)
        runWith(token = "   ")
        runWith(notifAllowed = false)

        assertEquals("Pre-flight checks must return before any network call", 0, networkCalls)
    }

    // --- Bill reminder notification duplicate filter tests ---

    @Test
    fun filterBillReminderNotifications_skipsUpcomingOnlyWhenMorningSummaryOnAndSignedIn() {
        val overdue = sampleReminder("r1", ReminderUrgency.OVERDUE, daysUntilDue = -1)
        val dueToday = sampleReminder("r2", ReminderUrgency.DUE_TODAY, daysUntilDue = 0)
        val upcoming = sampleReminder("r3", ReminderUrgency.UPCOMING, daysUntilDue = 2)
        val all = listOf(overdue, dueToday, upcoming)

        val filteredOnSignedIn = MorningSummarySchedule.filterBillReminderNotifications(
            reminders = all,
            morningSummaryEnabled = true,
            isSignedIn = true
        )
        assertEquals(listOf(overdue, dueToday), filteredOnSignedIn)

        val filteredOffSignedIn = MorningSummarySchedule.filterBillReminderNotifications(
            reminders = all,
            morningSummaryEnabled = false,
            isSignedIn = true
        )
        assertEquals(all, filteredOffSignedIn)

        val filteredOnSignedOut = MorningSummarySchedule.filterBillReminderNotifications(
            reminders = all,
            morningSummaryEnabled = true,
            isSignedIn = false
        )
        assertEquals(all, filteredOnSignedOut)
    }

    @Test
    fun firstNonBlankLine_extractsFirstNonEmptyLineOrFallsBack() {
        assertEquals(
            "Rent due tomorrow ($1,200.00)",
            MorningSummarySchedule.firstNonBlankLine(
                message = "\n  Rent due tomorrow ($1,200.00)\nChecking is healthy",
                fallback = "Your morning summary"
            )
        )
        assertEquals(
            "Your morning summary",
            MorningSummarySchedule.firstNonBlankLine(
                message = "   \n\t\n",
                fallback = "Your morning summary"
            )
        )
    }

    private fun sampleReminder(
        id: String,
        urgency: ReminderUrgency,
        daysUntilDue: Int
    ): PaymentReminder = PaymentReminder(
        id = id,
        transactionId = id,
        title = "Bill $id",
        amount = 45.0,
        dueDate = "2026-12-23",
        daysUntilDue = daysUntilDue,
        kind = ReminderKind.BILL,
        urgency = urgency,
        accountName = "Primary Checking",
        category = "Utilities"
    )
}
