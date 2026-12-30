package com.example.domain

import com.example.data.model.AccountType
import com.example.data.model.CategoryBudget
import com.example.data.model.CreditCard
import com.example.data.model.FinTrackSettings
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.remote.FinTrackParityParsers
import com.example.data.remote.ServerForecastResponseDto
import com.example.ui.components.LedgerDatePreset
import com.example.ui.components.formatLedgerTotalsCaption
import com.example.ui.components.resolveLedgerDateRange
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class Version39Part2Test {

    private val wireJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    // --- Item 1: Forecast item flags & safeToSpendLine ---

    @Test
    fun parseServerForecast_decodesItemFlagsWithNumericAndStringDebtIdAndIgnoresUnknownFlags() {
        val raw = """
            {
              "today": "2026-01-02",
              "startBalance": 2000.00,
              "buffer": 200.00,
              "nextPayday": "2026-01-06",
              "safeToSpend": 1250.00,
              "lowestPoint": {"date": "2026-01-05", "balance": 1450.00},
              "incomeSource": "pay_series",
              "planningAmount": 2100.00,
              "expectedPayActive": false,
              "paySeries": {"title": "paycheque", "label": "Paycheque", "cadence": "bi-weekly", "planningAmount": 2100.00},
              "days": [
                {
                  "date": "2026-01-03",
                  "balance": 1700.00,
                  "items": [
                    {"title": "Visa Statement", "amount": -300.00, "statement": true, "unknownFlag": "keep-going"}
                  ]
                },
                {
                  "date": "2026-01-04",
                  "balance": 1550.00,
                  "items": [
                    {"title": "Car Loan", "amount": -150.00, "debtId": 42, "planned": true, "extraNested": {"a": 1}}
                  ]
                },
                {
                  "date": "2026-01-05",
                  "balance": 1450.00,
                  "items": [
                    {"title": "Student Loan", "amount": -100.00, "debtId": "debt-99"},
                    {"title": "Hydro", "amount": 0.00}
                  ]
                }
              ]
            }
        """.trimIndent()

        val dto = wireJson.decodeFromString<ServerForecastResponseDto>(raw)
        val forecast = FinTrackParityParsers.parseServerForecast(dto, fallbackBuffer = 200.0, fallbackBalance = 2000.0)

        assertEquals(Recurrence.BI_WEEKLY, forecast.paySeriesCadence)
        assertTrue(forecast.hasPaySeries)

        val cardItem = forecast.days[0].items.first()
        assertTrue(cardItem.statement)
        assertNull(cardItem.debtId)
        assertFalse(cardItem.planned)

        val numericDebtItem = forecast.days[1].items.first()
        assertFalse(numericDebtItem.statement)
        assertEquals("42", numericDebtItem.debtId)
        assertTrue(numericDebtItem.planned)

        val stringDebtItem = forecast.days[2].items[0]
        assertEquals("debt-99", stringDebtItem.debtId)
        assertFalse(stringDebtItem.statement)

        val plainBillItem = forecast.days[2].items[1]
        assertFalse(plainBillItem.statement)
        assertNull(plainBillItem.debtId)
        assertFalse(plainBillItem.planned)
    }

    @Test
    fun safeToSpendLine_usesBillsAndPaymentsForStatementOrDebtIdEvenWithoutType() {
        val today = LocalDate.of(2026, 1, 2)

        val withStatement = CashForecast(
            safeToSpend = 500.0,
            lowestBalance = 700.0,
            lowestDate = "2026-01-04",
            buffer = 200.0,
            isLow = false,
            nextPayday = "2026-01-06",
            nextPayAmount = 2000.0,
            startBalance = 1000.0,
            isServerForecast = true,
            days = listOf(
                ForecastDayPoint(
                    date = "2026-01-02",
                    balance = 1000.0,
                    delta = 0.0
                ),
                ForecastDayPoint(
                    date = "2026-01-04",
                    balance = 700.0,
                    delta = -300.0,
                    items = listOf(
                        ForecastDayItem(title = "Visa Payment", amount = -300.0, type = null, statement = true)
                    )
                )
            )
        )
        assertEquals(
            "$1,000.00 checking \u2212 $300.00 bills and payments \u2212 $200 cushion",
            OverviewSummary.safeToSpendLine(withStatement, checkingBalance = 1000.0, today = today)
        )

        val withDebtId = withStatement.copy(
            days = listOf(
                ForecastDayPoint(date = "2026-01-02", balance = 1000.0, delta = 0.0),
                ForecastDayPoint(
                    date = "2026-01-04",
                    balance = 700.0,
                    delta = -300.0,
                    items = listOf(
                        ForecastDayItem(title = "Car Loan", amount = -300.0, type = null, debtId = "17")
                    )
                )
            )
        )
        assertEquals(
            "$1,000.00 checking \u2212 $300.00 bills and payments \u2212 $200 cushion",
            OverviewSummary.safeToSpendLine(withDebtId, checkingBalance = 1000.0, today = today)
        )

        val billsOnly = withStatement.copy(
            days = listOf(
                ForecastDayPoint(date = "2026-01-02", balance = 1000.0, delta = 0.0),
                ForecastDayPoint(
                    date = "2026-01-04",
                    balance = 700.0,
                    delta = -300.0,
                    items = listOf(
                        ForecastDayItem(title = "Hydro", amount = -300.0, type = null, planned = true)
                    )
                )
            )
        )
        assertEquals(
            "$1,000.00 checking \u2212 $300.00 bills \u2212 $200 cushion",
            OverviewSummary.safeToSpendLine(billsOnly, checkingBalance = 1000.0, today = today)
        )
    }

    // --- Item 2: Refunds ---

    @Test
    fun groupCategorySpending_subtractsRefundsKeepsRefundRowsAndOmitsNonPositiveCategories() {
        val txs = listOf(
            Transaction(
                id = "e1",
                name = "Coat",
                amount = 120.0,
                type = TransactionType.EXPENSE,
                category = "Shopping",
                date = "2026-01-03",
                isPaid = true
            ),
            Transaction(
                id = "r1",
                name = "Partial Return",
                amount = -45.0,
                type = TransactionType.EXPENSE,
                category = "Shopping",
                date = "2026-01-04",
                isPaid = true
            ),
            Transaction(
                id = "r2",
                name = "Flight Refund",
                amount = -250.0,
                type = TransactionType.EXPENSE,
                category = "Travel",
                date = "2026-01-05",
                isPaid = true
            ),
            Transaction(
                id = "e3",
                name = "Shirt",
                amount = 40.0,
                type = TransactionType.EXPENSE,
                category = "Clothing",
                date = "2026-01-02",
                isPaid = true
            ),
            Transaction(
                id = "r3",
                name = "Shirt Full Refund",
                amount = -40.0,
                type = TransactionType.EXPENSE,
                category = "Clothing",
                date = "2026-01-03",
                isPaid = true
            )
        )

        val grouped = OverviewSummary.groupCategorySpending(txs)
        assertEquals(1, grouped.size)
        val shopping = grouped.first()
        assertEquals("Shopping", shopping.category)
        assertEquals(75.0, shopping.amount, 0.001)
        assertEquals(2, shopping.transactionCount)
        assertTrue(shopping.transactions.any { it.id == "r1" && it.amount == -45.0 })

        // BudgetAlertEngine also subtracts refunds
        val alerts = BudgetAlertEngine.evaluate(
            transactions = txs,
            budgets = listOf(
                CategoryBudget("Shopping", 100.0),
                CategoryBudget("Travel", 100.0)
            ),
            yearMonth = YearMonth.of(2026, 1),
            warningThresholdPercent = 80,
            today = LocalDate.of(2026, 1, 10)
        )
        // Shopping net is 75 / 100 = 75% (< 80%), Travel net is -250 (ignored) -> 0 alerts
        assertTrue(alerts.isEmpty())
    }

    // --- Item 3: Paycheque plan follows server payday ---

    @Test
    fun buildPaychequePlan_usesServerNextPaydayOverTypedExpectedPay_withAndWithoutLoggedIncome() {
        val today = LocalDate.of(2026, 1, 2)
        val baseSettings = FinTrackSettings(
            expectedPayAmount = 1500.0,
            expectedPayCadence = Recurrence.BI_WEEKLY,
            expectedPayNextDate = "2026-01-07"
        )
        val serverForecast = CashForecast(
            safeToSpend = 800.0,
            lowestBalance = 1000.0,
            lowestDate = "2026-01-05",
            buffer = 200.0,
            isLow = false,
            nextPayday = "2026-01-06",
            nextPayAmount = 2150.0,
            planningAmount = 2150.0,
            expectedPayActive = false,
            isServerForecast = true,
            paySeriesCadence = Recurrence.BI_WEEKLY,
            hasPaySeries = true,
            days = emptyList()
        )

        // Case A: WITH a logged paycheque inside [2025-12-23 .. 2026-01-05]
        val loggedPay = Transaction(
            id = "inc1",
            name = "Paycheque",
            amount = 2220.0,
            type = TransactionType.INCOME,
            category = "Income",
            date = "2025-12-23",
            isPaid = true
        )
        val planWithLogged = CashFlowCalendarEngine.buildPaychequePlan(
            snapshot = FinTrackSnapshot(settings = baseSettings, transactions = listOf(loggedPay)),
            today = today,
            forecast = serverForecast
        )
        assertEquals(LocalDate.of(2026, 1, 6), planWithLogged.nextPayday)
        assertEquals(LocalDate.of(2025, 12, 23), planWithLogged.cycleStart)
        assertEquals(2220.0, planWithLogged.paychequeAmount, 0.001)
        assertTrue(planWithLogged.usingRealPaycheques)
        assertTrue(planWithLogged.isPayConfigured)

        // Case B: WITHOUT a logged paycheque in the cycle -> falls back to forecast.planningAmount
        val planWithoutLogged = CashFlowCalendarEngine.buildPaychequePlan(
            snapshot = FinTrackSnapshot(settings = baseSettings, transactions = emptyList()),
            today = today,
            forecast = serverForecast
        )
        assertEquals(LocalDate.of(2026, 1, 6), planWithoutLogged.nextPayday)
        assertEquals(LocalDate.of(2025, 12, 23), planWithoutLogged.cycleStart)
        assertEquals(2150.0, planWithoutLogged.paychequeAmount, 0.001)
        assertTrue(planWithoutLogged.usingRealPaycheques)

        // Case C: expectedPayActive = true -> uses typed Expected Pay (Jan 7, $1,500)
        val planExpectedActive = CashFlowCalendarEngine.buildPaychequePlan(
            snapshot = FinTrackSnapshot(settings = baseSettings, transactions = emptyList()),
            today = today,
            forecast = serverForecast.copy(expectedPayActive = true)
        )
        assertEquals(LocalDate.of(2026, 1, 7), planExpectedActive.nextPayday)
        assertEquals(1500.0, planExpectedActive.paychequeAmount, 0.001)
        assertFalse(planExpectedActive.usingRealPaycheques)
    }

    // --- Item 4: Card payments in Calendar and Paycheque plan ---

    @Test
    fun calendarAndPaychequePlan_useServerForecastStatementItemsInsteadOfCardBalance() {
        val today = LocalDate.of(2026, 1, 2)
        val snapshot = FinTrackSnapshot(
            settings = FinTrackSettings(
                expectedPayAmount = 2000.0,
                expectedPayCadence = Recurrence.BI_WEEKLY,
                expectedPayNextDate = "2026-01-16"
            ),
            creditCards = listOf(
                CreditCard(
                    id = "c1",
                    name = "Visa",
                    currentBalance = 1400.0,
                    creditLimit = 5000.0,
                    dueDate = "2026-01-10"
                ),
                CreditCard(
                    id = "c2",
                    name = "Amex",
                    currentBalance = 600.0,
                    creditLimit = 5000.0,
                    dueDate = "2026-01-12"
                )
            )
        )

        val serverForecast = CashForecast(
            safeToSpend = 900.0,
            lowestBalance = 1100.0,
            lowestDate = "2026-01-10",
            buffer = 200.0,
            isLow = false,
            nextPayday = "2026-01-16",
            nextPayAmount = 2000.0,
            planningAmount = 2000.0,
            expectedPayActive = false,
            isServerForecast = true,
            days = listOf(
                ForecastDayPoint(
                    date = "2026-01-10",
                    balance = 1100.0,
                    delta = -425.50,
                    items = listOf(
                        ForecastDayItem(
                            title = "Visa statement",
                            amount = -425.50,
                            statement = true
                        )
                    )
                )
            )
        )

        // With server forecast: only Visa statement ($425.50) appears; Amex ($600 balance) is NOT shown
        val calServer = CashFlowCalendarEngine.buildMonthCalendar(
            snapshot = snapshot,
            yearMonth = YearMonth.of(2026, 1),
            today = today,
            forecast = serverForecast
        )
        val calCardEvents = calServer.upcomingBillEvents.filter { it.kind == CalendarEventKind.CARD_DUE }
        assertEquals(1, calCardEvents.size)
        assertEquals("Visa statement", calCardEvents[0].title)
        assertEquals("2026-01-10", calCardEvents[0].date)
        assertEquals(425.50, calCardEvents[0].amount, 0.001)

        val planServer = CashFlowCalendarEngine.buildPaychequePlan(
            snapshot = snapshot,
            today = today,
            forecast = serverForecast
        )
        val planCardEvents = planServer.cycleBillEvents.filter { it.kind == CalendarEventKind.CARD_DUE }
        assertEquals(1, planCardEvents.size)
        assertEquals("Visa statement", planCardEvents[0].title)
        assertEquals(425.50, planCardEvents[0].amount, 0.001)

        // Without server forecast: falls back to snapshot.creditCards balances (both Visa $1400 and Amex $600)
        val calLocal = CashFlowCalendarEngine.buildMonthCalendar(
            snapshot = snapshot,
            yearMonth = YearMonth.of(2026, 1),
            today = today,
            forecast = null
        )
        val localCardEvents = calLocal.upcomingBillEvents.filter { it.kind == CalendarEventKind.CARD_DUE }
        assertEquals(2, localCardEvents.size)
        assertEquals(1400.0, localCardEvents.first { it.date == "2026-01-10" }.amount, 0.001)
        assertEquals(600.0, localCardEvents.first { it.date == "2026-01-12" }.amount, 0.001)

        val planLocal = CashFlowCalendarEngine.buildPaychequePlan(
            snapshot = snapshot,
            today = today,
            forecast = null
        )
        val localPlanCards = planLocal.cycleBillEvents.filter { it.kind == CalendarEventKind.CARD_DUE }
        assertEquals(2, localPlanCards.size)
    }

    // --- Item 5: Expected pay status helper ---

    @Test
    fun expectedPayStatus_showsRealPaychequesNoteOrConfiguredAmountOrNotSet() {
        assertEquals(
            "Not used now: your real paycheques are used",
            SettingsStatus.expectedPay(
                expectedPayAmount = 2000.0,
                expectedPayNextDate = "2026-01-07",
                usesRealPaycheques = true
            )
        )
        assertEquals(
            "$2,000 · Next Jan 7",
            SettingsStatus.expectedPay(
                expectedPayAmount = 2000.0,
                expectedPayNextDate = "2026-01-07",
                usesRealPaycheques = false
            )
        )
        assertEquals(
            "Not set",
            SettingsStatus.expectedPay(
                expectedPayAmount = null,
                expectedPayNextDate = null,
                usesRealPaycheques = false
            )
        )
    }

    // --- Item 6: Ledger summary totals label ---

    @Test
    fun formatLedgerTotalsCaption_handlesAllTimeThisMonthCustomDatesAndFilters() {
        val today = LocalDate.of(2026, 1, 15)

        val allRange = resolveLedgerDateRange(LedgerDatePreset.ALL, "", "", today)
        assertEquals(
            "All time · paid only",
            formatLedgerTotalsCaption(LedgerDatePreset.ALL, allRange, hasNonDateFilter = false)
        )
        assertEquals(
            "All time · paid only · filtered",
            formatLedgerTotalsCaption(LedgerDatePreset.ALL, allRange, hasNonDateFilter = true)
        )

        val thisMonthRange = resolveLedgerDateRange(LedgerDatePreset.THIS_MONTH, "", "", today)
        assertEquals(
            "This Month · paid only",
            formatLedgerTotalsCaption(LedgerDatePreset.THIS_MONTH, thisMonthRange, hasNonDateFilter = false)
        )

        val customRange = resolveLedgerDateRange(LedgerDatePreset.CUSTOM, "2026-01-01", "2026-01-31", today)
        assertEquals(
            "Jan 1 – Jan 31 · paid only",
            formatLedgerTotalsCaption(LedgerDatePreset.CUSTOM, customRange, hasNonDateFilter = false)
        )
        assertEquals(
            "Jan 1 – Jan 31 · paid only · filtered",
            formatLedgerTotalsCaption(LedgerDatePreset.CUSTOM, customRange, hasNonDateFilter = true)
        )
    }

    // --- Item 9: Subscriptions badge counts only repeating bills ---

    @Test
    fun repeatingBillsDueCount_excludesOneTimeBillsAndCards() {
        val today = LocalDate.of(2026, 1, 2)
        val txs = listOf(
            Transaction(
                id = "one-time",
                name = "Dentist",
                amount = 200.0,
                type = TransactionType.EXPENSE,
                category = "Health",
                date = "2026-01-03",
                accountType = AccountType.CHECKING,
                isPaid = false,
                recurrence = Recurrence.NONE
            ),
            Transaction(
                id = "sub-1",
                name = "Netflix",
                amount = 18.99,
                type = TransactionType.EXPENSE,
                category = "Subscriptions",
                date = "2026-01-04",
                accountType = AccountType.CHECKING,
                isPaid = false,
                recurrence = Recurrence.MONTHLY
            ),
            Transaction(
                id = "sub-2",
                name = "Gym",
                amount = 25.0,
                type = TransactionType.EXPENSE,
                category = "Health",
                date = "2026-01-05",
                accountType = AccountType.CHECKING,
                isPaid = false,
                recurrence = Recurrence.WEEKLY
            )
        )
        val cards = listOf(
            CreditCard(
                id = "card-1",
                name = "Visa",
                currentBalance = 500.0,
                creditLimit = 3000.0,
                dueDate = "2026-01-04"
            )
        )

        val reminders = BillReminderEngine.evaluate(
            transactions = txs,
            creditCards = cards,
            leadDays = 5,
            today = today
        )
        assertEquals(4, reminders.size)
        assertEquals(2, BillReminderEngine.repeatingBillsDueCount(reminders))
    }
}
