package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.CreditCard
import com.example.data.model.Debt
import com.example.data.model.FinTrackSettings
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.Recurrence
import com.example.data.model.SavingsGoal
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.domain.BudgetAlert
import com.example.domain.BudgetAlertSeverity
import com.example.domain.CashForecast
import com.example.domain.ForecastDayItem
import com.example.domain.ForecastDayPoint
import com.example.domain.PaymentReminder
import com.example.domain.ReminderKind
import com.example.domain.ReminderUrgency
import com.example.ui.components.ExpenseCategoryBreakdownCard
import com.example.ui.screens.DashboardScreenContent
import com.example.ui.screens.HomeMonthlyCashFlowDisplay
import com.example.ui.screens.OverviewCurrentMonthCard
import com.example.ui.screens.OverviewDueBillsCard
import com.example.ui.screens.OverviewHeroAndNetBalance
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.BackendConnectionState
import com.example.ui.viewmodel.CategorySpendingItem
import com.example.ui.viewmodel.FinTrackUiState
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class DashboardOverviewV39UiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun bill(
        id: String,
        name: String,
        date: String,
        amount: Double,
        accountName: String = "Primary Checking",
        accountType: AccountType = AccountType.CHECKING
    ): Transaction = Transaction(
        id = id,
        name = name,
        amount = amount,
        type = TransactionType.EXPENSE,
        category = "Bills",
        date = date,
        accountId = accountName.lowercase().replace(" ", "_"),
        accountName = accountName,
        accountType = accountType,
        isPaid = false,
        recurrence = Recurrence.MONTHLY
    )

    private fun sevenUpcomingBills(): List<Transaction> = listOf(
        bill("b1", "Hydro", "2026-12-30", 110.00),
        bill("b2", "Rent", "2026-12-31", 700.00),
        bill("b3", "Netflix", "2026-12-31", 22.99, "RBC Visa", AccountType.CREDIT_CARD),
        bill("b4", "Internet", "2027-01-01", 85.00),
        bill("b5", "Phone", "2027-01-02", 64.50, "RBC Visa", AccountType.CREDIT_CARD),
        bill("b6", "Gym", "2027-01-03", 45.00),
        bill("b7", "Cloud Storage", "2027-01-04", 12.99, "RBC Visa", AccountType.CREDIT_CARD)
    )

    private fun sampleForecast(): CashForecast = CashForecast(
        safeToSpend = 39.22,
        lowestBalance = 189.22,
        lowestDate = "2027-01-05",
        nextPayday = "2027-01-06",
        nextPayAmount = 1504.0,
        buffer = 150.0,
        isLow = false,
        startBalance = 1173.53,
        days = listOf(
            ForecastDayPoint(
                date = "2026-12-30",
                balance = 1173.53,
                delta = 0.0,
                items = emptyList()
            ),
            ForecastDayPoint(
                date = "2027-01-05",
                balance = 189.22,
                delta = -984.31,
                items = listOf(
                    ForecastDayItem(title = "Bills", amount = -984.31, type = "expense")
                )
            ),
            ForecastDayPoint(
                date = "2027-01-06",
                balance = 1693.22,
                delta = 1504.0,
                items = listOf(
                    ForecastDayItem(title = "Paycheque", amount = 1504.0, type = "income")
                )
            )
        )
    )

    @Test
    fun overviewRemovesBannersShows3Of7BillsExpandsAndMarksPaid() {
        val today = LocalDate.of(2026, 12, 30)
        val currentMonth = YearMonth.of(2026, 12)
        val bills = sevenUpcomingBills()
        val markedIds = mutableListOf<String>()
        var calendarOpenedCount = 0

        val snapshot = FinTrackSnapshot(
            settings = FinTrackSettings(
                checkingBalance = 1173.53,
                expectedPayAmount = 1504.0,
                forecastBuffer = 150.0
            ),
            transactions = bills,
            savingsGoals = listOf(
                SavingsGoal(id = "g1", name = "Emergency", targetAmount = 1000.0, currentAmount = 500.0)
            ),
            creditCards = listOf(
                CreditCard(id = "c1", name = "RBC Visa", currentBalance = 350.0, creditLimit = 5000.0)
            ),
            debts = listOf(
                Debt(
                    id = "d1",
                    name = "Car Loan",
                    totalAmount = 5000.0,
                    totalRemaining = 1699.35,
                    monthlyPayment = 250.0,
                    isActive = true
                )
            )
        )

        val uiState = FinTrackUiState(
            snapshot = snapshot,
            selectedMonth = currentMonth,
            currentTorontoMonth = currentMonth,
            checkingBalance = 1173.53,
            dashboardNetBalance = 1420.50,
            monthIncome = 3214.0,
            monthExpenses = 2439.0,
            upcomingBills = bills,
            forecast = sampleForecast(),
            visibleBudgetAlerts = listOf(
                BudgetAlert(
                    category = "Dining",
                    spent = 250.0,
                    limit = 200.0,
                    percentUsed = 125.0,
                    remaining = -50.0,
                    severity = BudgetAlertSeverity.EXCEEDED,
                    yearMonth = currentMonth
                )
            ),
            paymentReminders = listOf(
                PaymentReminder(
                    id = "rem1",
                    transactionId = "b1",
                    title = "Hydro",
                    amount = 110.0,
                    dueDate = "2026-12-30",
                    daysUntilDue = 0,
                    kind = ReminderKind.BILL,
                    urgency = ReminderUrgency.DUE_TODAY,
                    accountName = "Primary Checking",
                    category = "Bills"
                )
            ),
            spendingByCategory = listOf(
                CategorySpendingItem("Rent", 1200.0, null, 1),
                CategorySpendingItem("Groceries", 420.0, 500.0, 4),
                CategorySpendingItem("Utilities", 180.0, null, 2),
                CategorySpendingItem("Transit", 150.0, null, 3),
                CategorySpendingItem("Health", 120.0, null, 2),
                CategorySpendingItem("Dining", 95.0, 100.0, 3)
            )
        )

        composeTestRule.setContent {
            MaterialTheme {
                DashboardScreenContent(
                    uiState = uiState,
                    connectionState = BackendConnectionState(authMode = AuthMode.OFFLINE_LOCAL),
                    today = today,
                    onMarkTransactionPaid = { markedIds.add(it) },
                    onNavigateToCalendar = { calendarOpenedCount++ }
                )
            }
        }
        composeTestRule.waitForIdle()

        // 1. Bill reminder banner and Budget warning banner are gone from Overview
        composeTestRule.onNodeWithTag("upcoming_reminders_banner").assertDoesNotExist()
        composeTestRule.onNodeWithTag("budget_warning_banner").assertDoesNotExist()
        composeTestRule.onNodeWithText("Edit pay").assertDoesNotExist()
        composeTestRule.onNodeWithText("Set pay").assertDoesNotExist()

        // 2. Safe to spend breakdown line and Calendar button
        composeTestRule.onNodeWithTag("safe_to_spend_breakdown")
            .assertIsDisplayed()
            .assertTextEquals("$1,173.53 checking \u2212 $984.31 bills \u2212 $150 cushion")
        composeTestRule.onNodeWithText("Calendar").assertIsDisplayed()

        // 3. Due by payday: 3 of 7 bills shown initially, "Show 4 more" reveals the rest
        composeTestRule.onNodeWithTag("overview_lazy_column")
            .performScrollToNode(hasTestTag("overview_due_bills_card"))
        composeTestRule.onNodeWithText("Due by payday").assertIsDisplayed()
        composeTestRule.onNodeWithTag("due_bills_count_label").assertTextEquals("7 bills")
        composeTestRule.onNodeWithTag("due_bill_row_b1").assertExists()
        composeTestRule.onNodeWithTag("due_bill_row_b2").assertExists()
        composeTestRule.onNodeWithTag("due_bill_row_b3").assertExists()
        composeTestRule.onNodeWithTag("due_bill_row_b4").assertDoesNotExist()
        composeTestRule.onNodeWithTag("due_bill_row_b7").assertDoesNotExist()

        composeTestRule.onNodeWithTag("overview_lazy_column")
            .performScrollToNode(hasTestTag("due_bills_toggle_more_button"))
        composeTestRule.onNodeWithTag("due_bills_toggle_more_button")
            .assertIsDisplayed()
            .assertTextEquals("Show 4 more")
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("due_bill_row_b4").assertExists()
        composeTestRule.onNodeWithTag("due_bill_row_b7").assertExists()
        composeTestRule.onNodeWithTag("overview_lazy_column")
            .performScrollToNode(hasTestTag("due_bills_toggle_more_button"))
        composeTestRule.onNodeWithTag("due_bills_toggle_more_button").assertTextEquals("Show less")

        // 4. Marking a bill paid calls the same callback
        composeTestRule.onNodeWithTag("overview_lazy_column")
            .performScrollToNode(hasTestTag("mark_bill_paid_b1"))
        composeTestRule.onNodeWithTag("mark_bill_paid_b1").performClick()
        assertEquals(listOf("b1"), markedIds)

        // 5. Scroll to Accounts -> singular labels
        composeTestRule.onNodeWithTag("overview_lazy_column")
            .performScrollToNode(hasTestTag("debt_kpi_card"))
        composeTestRule.onNodeWithText("1 active goal").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 card").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 account").assertIsDisplayed()

        // 6. Scroll to Spending and budgets -> renamed chart, separate Budgets removed
        composeTestRule.onNodeWithTag("overview_lazy_column")
            .performScrollToNode(hasTestTag("dashboard_category_breakdown_card"))
        composeTestRule.onNodeWithText("Spending and budgets").assertIsDisplayed()
        composeTestRule.onNodeWithText("Budgets").assertDoesNotExist()

        // 7. Scroll to 60-day forecast -> Upcoming cash events removed, tapping chart opens Calendar
        composeTestRule.onNodeWithTag("overview_lazy_column")
            .performScrollToNode(hasTestTag("dashboard_forecast_chart_card"))
        composeTestRule.onNodeWithText("Upcoming cash events").assertDoesNotExist()
        composeTestRule.onNodeWithTag("dashboard_forecast_chart_card").performClick()
        assertEquals(1, calendarOpenedCount)
    }

    @Test
    fun compactSpendingAndBudgetsIncludesNearAndOverBudgetOutsideTop5() {
        val items = listOf(
            CategorySpendingItem("Rent", 1500.0, null, 1),
            CategorySpendingItem("Groceries", 500.0, 600.0, 6),
            CategorySpendingItem("Utilities", 250.0, null, 3),
            CategorySpendingItem("Transit", 200.0, null, 4),
            CategorySpendingItem("Health", 150.0, null, 2),
            CategorySpendingItem("Dining", 92.0, 100.0, 4), // 6th, near limit (92% >= 80%)
            CategorySpendingItem("Coffee", 60.0, 50.0, 5),  // 7th, over limit (120%)
            CategorySpendingItem("Misc", 20.0, 200.0, 1)    // 8th, well under limit -> omitted
        )

        composeTestRule.setContent {
            MaterialTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    ExpenseCategoryBreakdownCard(
                        items = items,
                        totalExpenses = items.sumOf { it.amount },
                        monthLabel = "Dec 2026",
                        warningThresholdPercent = 80,
                        compact = true,
                        title = "Spending and budgets"
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("category_breakdown_title")
            .assertIsDisplayed()
            .assertTextEquals("Spending and budgets")
        composeTestRule.onNodeWithTag("category_legend_row_dining")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("category_legend_row_coffee")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("category_legend_row_misc").assertDoesNotExist()
        composeTestRule.onNodeWithText("$92 / $100 budget").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("$60 / $50 budget").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun v39CardsFitWithoutClippingAndMeetTouchTargetsAt360dpAt13FontScale() {
        assertV39CardsFitAtWidth(360)
    }

    @Test
    fun v39CardsFitWithoutClippingAndMeetTouchTargetsAt412dpAt13FontScale() {
        assertV39CardsFitAtWidth(412)
    }

    private fun assertV39CardsFitAtWidth(widthDp: Int) {
        val today = LocalDate.of(2026, 12, 30)
        val currentMonth = YearMonth.of(2026, 12)
        val bills = sevenUpcomingBills()

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(density = 1f, fontScale = 1.3f)
            ) {
                MaterialTheme {
                    Box(
                        modifier = Modifier
                            .width(widthDp.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                    ) {
                        Column {
                            OverviewHeroAndNetBalance(
                                selectedMonth = currentMonth,
                                currentTorontoMonth = currentMonth,
                                forecast = sampleForecast().copy(safeToSpend = 123456.78),
                                checkingBalance = 125000.0,
                                today = today,
                                otherMonthMetrics = null
                            )
                            Spacer(Modifier.height(12.dp))
                            OverviewDueBillsCard(
                                bills = bills,
                                selectedMonth = currentMonth,
                                currentTorontoMonth = currentMonth,
                                nextPaydayIso = "2027-01-06",
                                today = today,
                                onEditBill = {},
                                onMarkPaid = {}
                            )
                            Spacer(Modifier.height(12.dp))
                            OverviewCurrentMonthCard(
                                selectedMonth = currentMonth,
                                cashFlow = HomeMonthlyCashFlowDisplay(
                                    income = 14500.0,
                                    expenses = 12340.0,
                                    net = 2160.0
                                ),
                                netBalance = -12345.67,
                                isNetBalanceLoading = false
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        val contentRight = (widthDp - 20).dp

        val heroBounds = composeTestRule
            .onNodeWithTag("safe_to_spend_value")
            .performScrollTo()
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Safe to spend right (${heroBounds.right}) exceeded $contentRight at ${widthDp}dp",
            heroBounds.right <= contentRight
        )

        val markPaidBounds = composeTestRule
            .onNodeWithTag("mark_bill_paid_b1")
            .performScrollTo()
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Mark paid height (${markPaidBounds.bottom - markPaidBounds.top}) < 48.dp at ${widthDp}dp",
            (markPaidBounds.bottom - markPaidBounds.top) >= 48.dp
        )
        assertTrue(
            "Mark paid width (${markPaidBounds.right - markPaidBounds.left}) < 48.dp at ${widthDp}dp",
            (markPaidBounds.right - markPaidBounds.left) >= 48.dp
        )

        val showMoreBounds = composeTestRule
            .onNodeWithTag("due_bills_toggle_more_button")
            .performScrollTo()
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Show more height (${showMoreBounds.bottom - showMoreBounds.top}) < 48.dp at ${widthDp}dp",
            (showMoreBounds.bottom - showMoreBounds.top) >= 48.dp
        )

        val monthCardBounds = composeTestRule
            .onNodeWithTag("overview_current_month_card")
            .performScrollTo()
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val netBalanceValueBounds = composeTestRule
            .onNodeWithTag("dashboard_net_balance_value")
            .performScrollTo()
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Net balance value (${netBalanceValueBounds.right}) overflowed card (${monthCardBounds.right}) at ${widthDp}dp",
            netBalanceValueBounds.right <= monthCardBounds.right
        )
    }
}
