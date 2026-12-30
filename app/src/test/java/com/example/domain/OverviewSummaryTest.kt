package com.example.domain

import com.example.data.model.AccountType
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OverviewSummaryTest {

    private fun tx(
        id: String,
        name: String = "Bill $id",
        date: String,
        amount: Double,
        type: TransactionType = TransactionType.EXPENSE,
        isPaid: Boolean = false,
        accountType: AccountType = AccountType.CHECKING,
        accountName: String = "Primary Checking",
        category: String = "Bills",
        deletedAt: Long? = null
    ): Transaction = Transaction(
        id = id,
        name = name,
        amount = amount,
        type = type,
        category = category,
        date = date,
        accountId = accountName.lowercase().replace(" ", "_"),
        accountName = accountName,
        accountType = accountType,
        isPaid = isPaid,
        recurrence = Recurrence.NONE,
        deletedAt = deletedAt
    )

    // --- Item 2: Safe to spend breakdown line ---

    @Test
    fun safeToSpendLine_sumMatchesToCentWithBillsOnly() {
        val today = LocalDate.of(2026, 12, 30)
        val forecast = CashForecast(
            safeToSpend = 39.22,
            lowestBalance = 189.22,
            lowestDate = "2027-01-05",
            buffer = 150.0,
            isLow = false,
            nextPayday = "2027-01-06",
            nextPayAmount = 1504.0,
            startBalance = 1173.53,
            days = listOf(
                ForecastDayPoint(date = "2026-12-30", balance = 1173.53, delta = 0.0),
                ForecastDayPoint(
                    date = "2027-01-01",
                    balance = 673.53,
                    delta = -500.0,
                    items = listOf(ForecastDayItem("Rent", -500.0, type = "expense"))
                ),
                ForecastDayPoint(
                    date = "2027-01-05",
                    balance = 189.22,
                    delta = -484.31,
                    items = listOf(ForecastDayItem("Hydro", -484.31, type = "expense"))
                ),
                ForecastDayPoint(
                    date = "2027-01-06",
                    balance = 1693.22,
                    delta = 1504.0,
                    items = listOf(ForecastDayItem("Paycheque", 1504.0, type = "income"))
                )
            )
        )

        assertEquals(
            "$1,173.53 checking \u2212 $984.31 bills \u2212 $150 cushion",
            OverviewSummary.safeToSpendLine(forecast, today = today)
        )
    }

    @Test
    fun safeToSpendLine_includesMoneyInAndOmitsZeroBills() {
        val today = LocalDate.of(2026, 12, 30)
        val forecastWithIn = CashForecast(
            safeToSpend = 650.0,
            lowestBalance = 800.0,
            lowestDate = "2027-01-02",
            buffer = 150.0,
            isLow = false,
            nextPayday = "2027-01-06",
            nextPayAmount = 1500.0,
            startBalance = 1000.0,
            days = listOf(
                ForecastDayPoint(
                    date = "2026-12-30",
                    balance = 1200.0,
                    delta = 200.0,
                    items = listOf(ForecastDayItem("Rebate", 200.0, type = "income"))
                ),
                ForecastDayPoint(
                    date = "2027-01-02",
                    balance = 800.0,
                    delta = -400.0,
                    items = listOf(ForecastDayItem("Phone", -400.0, type = "expense"))
                )
            )
        )
        assertEquals(
            "$1,000.00 checking + $200.00 in \u2212 $400.00 bills \u2212 $150 cushion",
            OverviewSummary.safeToSpendLine(forecastWithIn, today = today)
        )

        // Zero bills going out -> omits "− $0.00 bills"
        val forecastNoBills = CashForecast(
            safeToSpend = 850.0,
            lowestBalance = 1000.0,
            lowestDate = "2026-12-30",
            buffer = 150.0,
            isLow = false,
            nextPayday = "2027-01-06",
            nextPayAmount = 1500.0,
            startBalance = 1000.0,
            days = listOf(
                ForecastDayPoint(date = "2026-12-30", balance = 1000.0, delta = 0.0),
                ForecastDayPoint(date = "2027-01-05", balance = 1000.0, delta = 0.0)
            )
        )
        assertEquals(
            "$1,000.00 checking \u2212 $150 cushion",
            OverviewSummary.safeToSpendLine(forecastNoBills, today = today)
        )
    }

    @Test
    fun safeToSpendLine_usesBillsAndPaymentsWhenCardOrDebtPaymentIncluded() {
        val today = LocalDate.of(2026, 12, 30)
        val forecast = CashForecast(
            safeToSpend = 400.0,
            lowestBalance = 550.0,
            lowestDate = "2027-01-03",
            buffer = 150.0,
            isLow = false,
            nextPayday = "2027-01-06",
            nextPayAmount = 1500.0,
            startBalance = 1000.0,
            days = listOf(
                ForecastDayPoint(
                    date = "2027-01-01",
                    balance = 800.0,
                    delta = -200.0,
                    items = listOf(ForecastDayItem("Internet", -200.0, type = "expense"))
                ),
                ForecastDayPoint(
                    date = "2027-01-03",
                    balance = 550.0,
                    delta = -250.0,
                    items = listOf(ForecastDayItem("Visa Payment", -250.0, type = "card_payment"))
                )
            )
        )

        assertEquals(
            "$1,000.00 checking \u2212 $450.00 bills and payments \u2212 $150 cushion",
            OverviewSummary.safeToSpendLine(forecast, today = today)
        )
    }

    @Test
    fun safeToSpendLine_belowCushionShowsDropsToLine() {
        val today = LocalDate.of(2026, 12, 30)
        val forecast = CashForecast(
            safeToSpend = 0.0,
            lowestBalance = 85.0,
            lowestDate = "2027-01-05",
            buffer = 150.0,
            isLow = true,
            nextPayday = "2027-01-06",
            nextPayAmount = 1500.0,
            startBalance = 500.0,
            days = listOf(
                ForecastDayPoint(date = "2026-12-30", balance = 500.0, delta = 0.0),
                ForecastDayPoint(
                    date = "2027-01-05",
                    balance = 85.0,
                    delta = -415.0,
                    items = listOf(ForecastDayItem("Rent", -415.0, type = "expense"))
                )
            )
        )

        assertEquals(
            "Drops to $85 on Jan 5, below your $150 cushion",
            OverviewSummary.safeToSpendLine(forecast, today = today)
        )
    }

    @Test
    fun safeToSpendLine_noPaydayUsesAllDays() {
        val today = LocalDate.of(2026, 12, 30)
        val forecast = CashForecast(
            safeToSpend = 350.0,
            lowestBalance = 500.0,
            lowestDate = "2027-01-20",
            buffer = 150.0,
            isLow = false,
            nextPayday = null,
            nextPayAmount = null,
            startBalance = 1000.0,
            days = listOf(
                ForecastDayPoint(date = "2026-12-30", balance = 1000.0, delta = 0.0),
                ForecastDayPoint(
                    date = "2027-01-20",
                    balance = 500.0,
                    delta = -500.0,
                    items = listOf(ForecastDayItem("Insurance", -500.0, type = "expense"))
                )
            )
        )

        assertEquals(
            "$1,000.00 checking \u2212 $500.00 bills \u2212 $150 cushion",
            OverviewSummary.safeToSpendLine(forecast, today = today)
        )
    }

    @Test
    fun safeToSpendLine_ignores60DayLowAfterPaydayAndFallsBackToWindowLowWhenSumDiffers() {
        val today = LocalDate.of(2026, 12, 30)
        // Before payday (Jan 6): low is $700 on Jan 4. After payday: 60-day low is $40 on Jan 25!
        val forecast = CashForecast(
            safeToSpend = 550.0,
            lowestBalance = 40.0,
            lowestDate = "2027-01-25",
            buffer = 150.0,
            isLow = true,
            nextPayday = "2027-01-06",
            nextPayAmount = 1000.0,
            startBalance = 1000.0,
            days = listOf(
                ForecastDayPoint(date = "2026-12-30", balance = 1000.0, delta = 0.0),
                ForecastDayPoint(
                    date = "2027-01-04",
                    balance = 700.0,
                    delta = -300.0,
                    items = listOf(ForecastDayItem("Rent", -300.0, type = "expense"))
                ),
                ForecastDayPoint(
                    date = "2027-01-06",
                    balance = 1700.0,
                    delta = 1000.0,
                    items = listOf(ForecastDayItem("Pay", 1000.0, type = "income"))
                ),
                ForecastDayPoint(
                    date = "2027-01-25",
                    balance = 40.0,
                    delta = -1660.0,
                    items = listOf(ForecastDayItem("Big Bill", -1660.0, type = "expense"))
                )
            )
        )

        // Uses Jan 4 ($300 bills), NOT Jan 25!
        assertEquals(
            "$1,000.00 checking \u2212 $300.00 bills \u2212 $150 cushion",
            OverviewSummary.safeToSpendLine(forecast, today = today)
        )

        // When safeToSpend does not equal start + in - out - cushion to the cent, falls back to Low on window low day (Jan 4, not Jan 25)
        val mismatched = forecast.copy(safeToSpend = 525.0)
        assertEquals(
            "Low $700 on Jan 4",
            OverviewSummary.safeToSpendLine(mismatched, today = today)
        )
    }

    // --- Item 4: Due by payday grouping, split by account, collapse/expand ---

    @Test
    fun dueBills_groupingAccountSplitAndShowMore() {
        val today = LocalDate.of(2026, 12, 30)
        val dec = YearMonth.of(2026, 12)
        val bills = listOf(
            tx("1", "Internet", "2026-12-30", 84.31, accountType = AccountType.CHECKING, accountName = "Primary Checking"),
            tx("2", "Netflix", "2026-12-31", 20.00, accountType = AccountType.CREDIT_CARD, accountName = "Amex"),
            tx("3", "Rent", "2027-01-01", 900.00, accountType = AccountType.CHECKING, accountName = "Primary Checking"),
            tx("4", "Spotify", "2027-01-01", 16.47, accountType = AccountType.CREDIT_CARD, accountName = "Amex"),
            tx("5", "Phone", "2027-01-03", 50.00, accountType = AccountType.CHECKING, accountName = "Joint Checking")
        )

        val model = OverviewSummary.buildDueBillsSection(
            bills = bills,
            selectedMonth = dec,
            currentMonth = dec,
            nextPaydayIso = "2027-01-06",
            today = today
        )

        assertEquals("Due by payday", model.title)
        assertEquals(1070.78, model.totalAmount, 0.001)
        assertEquals("5 bills", model.countLabel)
        // Sorted largest first: Checking ($984.31) -> Joint Checking ($50.00) -> Amex ($36.47)
        assertEquals(
            "$984.31 from Checking · $50.00 from Joint Checking · $36.47 on Amex",
            model.accountSplitLine
        )

        // Day headers: Today, Tomorrow, Fri, Jan 1 · in 2 days (no year since < 11 months away!), Sun, Jan 3 · in 4 days
        assertEquals(
            listOf("Today", "Tomorrow", "Fri, Jan 1 · in 2 days", "Sun, Jan 3 · in 4 days"),
            model.allGroups.map { it.header }
        )

        // Primary Checking hides account subtitle; Amex & Joint Checking show account subtitle
        val allRows = model.allGroups.flatMap { it.rows }
        assertNull(allRows.first { it.transaction.id == "1" }.accountSubtitle)
        assertEquals("Amex", allRows.first { it.transaction.id == "2" }.accountSubtitle)
        assertEquals("Joint Checking", allRows.first { it.transaction.id == "5" }.accountSubtitle)

        // Collapsed shows 3 rows, hides 2
        assertEquals(3, model.collapsedGroups.sumOf { it.rows.size })
        assertEquals(2, model.hiddenCount)
    }

    @Test
    fun dueBills_alwaysShowsAllOverdueAndDueTodayEvenBeyond3Rows() {
        val today = LocalDate.of(2026, 12, 30)
        val dec = YearMonth.of(2026, 12)
        val bills = listOf(
            tx("o1", "Water", "2026-12-27", 40.0),
            tx("o2", "Gas", "2026-12-28", 60.0),
            tx("t1", "Phone", "2026-12-30", 50.0),
            tx("t2", "Gym", "2026-12-30", 30.0),
            tx("f1", "Rent", "2027-01-01", 1000.0),
            tx("f2", "Cloud", "2027-01-02", 10.0)
        )

        val model = OverviewSummary.buildDueBillsSection(
            bills = bills,
            selectedMonth = dec,
            currentMonth = dec,
            nextPaydayIso = null,
            today = today
        )

        // No payday -> "Due in the next 14 days"
        assertEquals("Due in the next 14 days", model.title)
        // First group is Overdue with date on each row
        assertTrue(model.allGroups.first().isOverdue)
        assertEquals("Overdue", model.allGroups.first().header)
        assertEquals(listOf("Dec 27", "Dec 28"), model.allGroups.first().rows.map { it.overdueDateLabel })
        // 2 overdue + 2 due today = 4 shown even though > 3! 2 future rows hidden.
        assertEquals(4, model.collapsedGroups.sumOf { it.rows.size })
        assertEquals(2, model.hiddenCount)
    }

    @Test
    fun dueBills_anotherMonthTitleAndFarFutureYearFormatting() {
        val today = LocalDate.of(2026, 12, 30)
        val current = YearMonth.of(2026, 12)
        val jan2027 = YearMonth.of(2027, 1)
        val dec2027 = YearMonth.of(2027, 12)

        val janModel = OverviewSummary.buildDueBillsSection(
            bills = listOf(tx("1", "Rent", "2027-01-01", 1200.0)),
            selectedMonth = jan2027,
            currentMonth = current,
            nextPaydayIso = "2027-01-06",
            today = today
        )
        assertEquals("Bills in January", janModel.title)
        assertEquals("1 bill", janModel.countLabel)
        assertEquals("Fri, Jan 1 · in 2 days", janModel.allGroups.first().header)

        // Date > 11 months away includes the year
        val farModel = OverviewSummary.buildDueBillsSection(
            bills = listOf(tx("2", "Annual Fee", "2027-12-15", 120.0)),
            selectedMonth = dec2027,
            currentMonth = current,
            nextPaydayIso = "2027-01-06",
            today = today
        )
        assertEquals("Bills in December", farModel.title)
        assertEquals("Wed, Dec 15, 2027", farModel.allGroups.first().header)
    }

    // --- Item 7: Single rule for what counts as spent / month totals ---

    @Test
    fun countsTowardMonthTotals_currentMonthCountsOnlyPaidUpToTodayAndExcludesAdjustments() {
        val today = LocalDate.of(2026, 12, 30)
        val dec = YearMonth.of(2026, 12)

        val paidPast = tx("1", date = "2026-12-15", amount = 100.0, isPaid = true)
        val paidToday = tx("2", date = "2026-12-30", amount = 50.0, isPaid = true)
        val paidFuture = tx("3", date = "2026-12-31", amount = 75.0, isPaid = true)
        val unpaidToday = tx("4", date = "2026-12-30", amount = 60.0, isPaid = false)
        val paidAdjustment = tx("5", date = "2026-12-20", amount = 200.0, isPaid = true, category = "Adjustment")
        val deletedPaid = tx("6", date = "2026-12-20", amount = 40.0, isPaid = true, deletedAt = 1234L)

        assertTrue(OverviewSummary.countsTowardMonthTotals(paidPast, dec, today))
        assertTrue(OverviewSummary.countsTowardMonthTotals(paidToday, dec, today))
        assertFalse(OverviewSummary.countsTowardMonthTotals(paidFuture, dec, today))
        assertFalse(OverviewSummary.countsTowardMonthTotals(unpaidToday, dec, today))
        assertFalse(OverviewSummary.countsTowardMonthTotals(paidAdjustment, dec, today))
        assertFalse(OverviewSummary.countsTowardMonthTotals(deletedPaid, dec, today))
    }

    @Test
    fun countsTowardMonthTotals_otherMonthCountsAllNonAdjustmentItems() {
        val today = LocalDate.of(2026, 12, 30)
        val nov = YearMonth.of(2026, 11)
        val jan = YearMonth.of(2027, 1)

        val novUnpaid = tx("1", date = "2026-11-25", amount = 90.0, isPaid = false)
        val janUnpaid = tx("2", date = "2027-01-15", amount = 120.0, isPaid = false)
        val janPaid = tx("3", date = "2027-01-20", amount = 80.0, isPaid = true)
        val janAdjustment = tx("4", date = "2027-01-10", amount = 50.0, isPaid = true, category = "Adjustment")

        assertTrue(OverviewSummary.countsTowardMonthTotals(novUnpaid, nov, today))
        assertTrue(OverviewSummary.countsTowardMonthTotals(janUnpaid, jan, today))
        assertTrue(OverviewSummary.countsTowardMonthTotals(janPaid, jan, today))
        assertFalse(OverviewSummary.countsTowardMonthTotals(janAdjustment, jan, today))
    }

    @Test
    fun countLabel_handlesSingularAndPlural() {
        assertEquals("1 active goal", OverviewSummary.countLabel(1, "active goal", "active goals"))
        assertEquals("2 active goals", OverviewSummary.countLabel(2, "active goal", "active goals"))
        assertEquals("1 card", OverviewSummary.countLabel(1, "card", "cards"))
        assertEquals("0 cards", OverviewSummary.countLabel(0, "card", "cards"))
        assertEquals("1 account", OverviewSummary.countLabel(1, "account", "accounts"))
    }
}
