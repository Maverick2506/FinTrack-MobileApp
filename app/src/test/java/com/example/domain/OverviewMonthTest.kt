package com.example.domain

import com.example.data.model.AccountType
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import java.time.YearMonth
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverviewMonthTest {

    private fun tx(
        id: String,
        date: String,
        type: TransactionType,
        amount: Double,
        deletedAt: Long? = null,
        category: String = "General",
        name: String = "Item $id"
    ): Transaction = Transaction(
        id = id,
        name = name,
        amount = amount,
        type = type,
        category = category,
        date = date,
        accountId = "checking",
        accountName = "Primary Checking",
        accountType = AccountType.CHECKING,
        isPaid = true,
        recurrence = Recurrence.NONE,
        deletedAt = deletedAt
    )

    @Test
    fun pastCurrentAndFutureClassificationAndLabels() {
        val current = YearMonth.of(2026, 12)
        val pastSameYear = YearMonth.of(2026, 11)
        val pastOtherYear = YearMonth.of(2025, 11)
        val futureNextYear = YearMonth.of(2027, 1)

        assertEquals(OverviewMonthRelation.CURRENT, OverviewMonth.relation(current, current))
        assertEquals(OverviewMonthRelation.PAST, OverviewMonth.relation(pastSameYear, current))
        assertEquals(OverviewMonthRelation.FUTURE, OverviewMonth.relation(futureNextYear, current))

        assertNull(OverviewMonth.heroPill(current, current))
        assertEquals("Past month", OverviewMonth.heroPill(pastSameYear, current))
        assertEquals("Planned", OverviewMonth.heroPill(futureNextYear, current))

        assertEquals("Net in November", OverviewMonth.heroLabel(pastSameYear, current))
        assertEquals("Net in November 2025", OverviewMonth.heroLabel(pastOtherYear, current))
        assertEquals("Net in January 2027", OverviewMonth.heroLabel(futureNextYear, current))
        assertEquals("In $3,214 · Out $2,439", OverviewMonth.heroCaption(3214.0, 2439.0))
    }

    @Test
    fun netBalanceCaptionsSameYearAndAcrossYearChange() {
        val current = YearMonth.of(2026, 12)

        assertEquals("Last month + this month", OverviewMonth.netBalanceCaption(current, current))
        assertEquals(
            "October + November",
            OverviewMonth.netBalanceCaption(YearMonth.of(2026, 11), current)
        )
        assertEquals(
            "December 2026 + January 2027",
            OverviewMonth.netBalanceCaption(YearMonth.of(2027, 1), current)
        )
        assertEquals(
            "December 2025 + January 2026",
            OverviewMonth.netBalanceCaption(YearMonth.of(2026, 1), current)
        )
    }

    @Test
    fun emptyUpcomingBillsCopyForCurrentAndOtherMonth() {
        val current = YearMonth.of(2026, 12)
        assertEquals(
            "All bills for this month are paid.",
            OverviewMonth.emptyUpcomingBillsMessage(current, current)
        )
        assertEquals(
            "No unpaid bills in November.",
            OverviewMonth.emptyUpcomingBillsMessage(YearMonth.of(2026, 11), current)
        )
    }

    @Test
    fun usesServerNumbersWhenAvailable() {
        val nov = YearMonth.of(2026, 11)
        val localTxs = listOf(
            tx("1", "2026-11-05", TransactionType.INCOME, 1000.0),
            tx("2", "2026-11-10", TransactionType.EXPENSE, 400.0)
        )
        val serverCache = mapOf(
            nov to OverviewMonthServerSummary(
                month = nov,
                income = 3214.0,
                expenses = 2439.0,
                netFlow = 775.0,
                netBalance = 1425.50
            )
        )

        val metrics = OverviewMonth.resolveOtherMonthMetrics(nov, serverCache, localTxs)
        assertTrue(metrics.isFromServer)
        assertEquals(3214.0, metrics.income, 0.001)
        assertEquals(2439.0, metrics.expenses, 0.001)
        assertEquals(775.0, metrics.net, 0.001)
        assertEquals(1425.50, metrics.netBalance, 0.001)
        assertFalse(OverviewMonth.isNegativeAmount(metrics.net))
    }

    @Test
    fun fallsBackToPhoneTotalsWhenRequestMissingOrFailedAndExcludesDeletedAndAdjustments() {
        val nov = YearMonth.of(2026, 11)
        val localTxs = listOf(
            // October net = 2000 - 1500 = +500
            tx("oct1", "2026-10-01", TransactionType.INCOME, 2000.0),
            tx("oct2", "2026-10-15", TransactionType.EXPENSE, 1500.0),
            // November net = 1800 - 2100 = -300
            tx("nov1", "2026-11-01", TransactionType.INCOME, 1800.0),
            tx("nov2", "2026-11-12", TransactionType.EXPENSE, 2100.0),
            // Ignored: trashed and balance adjustment
            tx("nov3", "2026-11-20", TransactionType.INCOME, 999.0, deletedAt = 123456L),
            tx("nov4", "2026-11-21", TransactionType.EXPENSE, 500.0, category = "Adjustment")
        )

        val metrics = OverviewMonth.resolveOtherMonthMetrics(
            selectedMonth = nov,
            cachedServerSummaries = emptyMap(),
            transactions = localTxs
        )

        assertFalse(metrics.isFromServer)
        assertEquals(1800.0, metrics.income, 0.001)
        assertEquals(2100.0, metrics.expenses, 0.001)
        assertEquals(-300.0, metrics.net, 0.001)
        assertEquals(200.0, metrics.netBalance, 0.001) // 500 + (-300)
        assertTrue(OverviewMonth.isNegativeAmount(metrics.net))
    }

    @Test
    fun lateResponseForNonSelectedMonthIsIgnored() {
        val oct = YearMonth.of(2026, 10)
        val nov = YearMonth.of(2026, 11)

        assertFalse(OverviewMonth.shouldApplyServerResponse(requestedMonth = nov, currentlySelectedMonth = oct))
        assertTrue(OverviewMonth.shouldApplyServerResponse(requestedMonth = oct, currentlySelectedMonth = oct))

        val localTxs = listOf(
            tx("oct1", "2026-10-05", TransactionType.INCOME, 1200.0),
            tx("oct2", "2026-10-08", TransactionType.EXPENSE, 500.0)
        )
        // Cache only has November; resolving October must NOT read November's server values
        val cacheWithOnlyNov = mapOf(
            nov to OverviewMonthServerSummary(
                month = nov,
                income = 9000.0,
                expenses = 1000.0,
                netFlow = 8000.0,
                netBalance = 9999.0
            )
        )
        val metrics = OverviewMonth.resolveOtherMonthMetrics(oct, cacheWithOnlyNov, localTxs)
        assertFalse(metrics.isFromServer)
        assertEquals(1200.0, metrics.income, 0.001)
        assertEquals(500.0, metrics.expenses, 0.001)
        assertEquals(700.0, metrics.net, 0.001)
        assertEquals(700.0, metrics.netBalance, 0.001)
    }

    @Test
    fun negativeServerNetIsFlaggedNegative() {
        val jan = YearMonth.of(2027, 1)
        val cache = mapOf(
            jan to OverviewMonthServerSummary(
                month = jan,
                income = 2000.0,
                expenses = 2650.50,
                netFlow = -650.50,
                netBalance = -120.25
            )
        )
        val metrics = OverviewMonth.resolveOtherMonthMetrics(jan, cache, emptyList())
        assertEquals(-650.50, metrics.net, 0.001)
        assertEquals(-120.25, metrics.netBalance, 0.001)
        assertTrue(OverviewMonth.isNegativeAmount(metrics.net))
        assertTrue(OverviewMonth.isNegativeAmount(metrics.netBalance))
    }

    @Test
    fun newMonthRolloverAdvancesOnlyWhenUserWasOnCurrentMonth() {
        val dec = YearMonth.of(2026, 12)
        val jan = YearMonth.of(2027, 1)
        val oct = YearMonth.of(2026, 10)

        // User was on current month (Dec) -> advances to Jan
        assertEquals(
            jan,
            OverviewMonth.resolveMonthRollover(
                selectedMonth = dec,
                previousCurrentMonth = dec,
                newCurrentMonth = jan
            )
        )

        // User had chosen another month (Oct) -> stays on Oct
        assertEquals(
            oct,
            OverviewMonth.resolveMonthRollover(
                selectedMonth = oct,
                previousCurrentMonth = dec,
                newCurrentMonth = jan
            )
        )

        // Same month -> unchanged
        assertEquals(
            dec,
            OverviewMonth.resolveMonthRollover(
                selectedMonth = dec,
                previousCurrentMonth = dec,
                newCurrentMonth = dec
            )
        )
    }

    @Test
    fun millisUntilNextTorontoMidnightComputesDelayToNextDay() {
        val beforeMidnight = ZonedDateTime.of(2026, 12, 31, 23, 59, 30, 0, OverviewMonth.TORONTO_ZONE)
        assertEquals(30_000L, OverviewMonth.millisUntilNextTorontoMidnight(beforeMidnight))
    }
}
