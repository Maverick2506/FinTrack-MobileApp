package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.FinTrackSettings
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.domain.ForecastEngine
import com.example.domain.OverviewMonth
import com.example.ui.screens.HomeMonthlyCashFlowDisplay
import com.example.ui.screens.OverviewCurrentMonthCard
import com.example.ui.screens.OverviewHeroAndNetBalance
import com.example.ui.screens.OverviewMonthBar
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DashboardOverviewMonthUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleTx(
        id: String,
        date: String,
        type: TransactionType,
        amount: Double
    ): Transaction = Transaction(
        id = id,
        name = "Tx $id",
        amount = amount,
        type = type,
        category = "General",
        date = date,
        accountId = "checking",
        accountName = "Primary Checking",
        accountType = AccountType.CHECKING,
        isPaid = true,
        recurrence = Recurrence.NONE
    )

    @Test
    fun switchingMonthsUpdatesHeroAndNetBalanceAndTodayRestoresSafeToSpend() {
        val currentMonth = YearMonth.of(2026, 12)
        val today = LocalDate.of(2026, 12, 20)
        val transactions = listOf(
            // Oct 2026: net = +500
            sampleTx("oct_in", "2026-10-05", TransactionType.INCOME, 2000.0),
            sampleTx("oct_out", "2026-10-12", TransactionType.EXPENSE, 1500.0),
            // Nov 2026: net = +775 (3214 - 2439); Net balance = 500 + 775 = 1275
            sampleTx("nov_in", "2026-11-05", TransactionType.INCOME, 3214.0),
            sampleTx("nov_out", "2026-11-12", TransactionType.EXPENSE, 2439.0),
            // Dec 2026: net = +100
            sampleTx("dec_in", "2026-12-05", TransactionType.INCOME, 1100.0),
            sampleTx("dec_out", "2026-12-10", TransactionType.EXPENSE, 1000.0),
            // Jan 2027: net = -250; Net balance = 100 + (-250) = -150
            sampleTx("jan_in", "2027-01-05", TransactionType.INCOME, 1000.0),
            sampleTx("jan_out", "2027-01-15", TransactionType.EXPENSE, 1250.0)
        )
        val forecast = ForecastEngine.compute(FinTrackSettings(checkingBalance = 2500.0), transactions)

        composeTestRule.setContent {
            MaterialTheme {
                var selectedMonth by remember { mutableStateOf(currentMonth) }
                val isCurrentMonth = OverviewMonth.isCurrentMonth(selectedMonth, currentMonth)
                val otherMetrics = if (!isCurrentMonth) {
                    OverviewMonth.computeLocalMetrics(transactions, selectedMonth)
                } else {
                    null
                }
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    OverviewMonthBar(
                        selectedMonth = selectedMonth,
                        isCurrentMonth = isCurrentMonth,
                        onPrevMonth = { selectedMonth = selectedMonth.minusMonths(1) },
                        onNextMonth = { selectedMonth = selectedMonth.plusMonths(1) },
                        onResetToCurrentMonth = { selectedMonth = currentMonth }
                    )
                    Spacer(Modifier.height(14.dp))
                    OverviewHeroAndNetBalance(
                        selectedMonth = selectedMonth,
                        currentTorontoMonth = currentMonth,
                        forecast = forecast,
                        checkingBalance = 2500.0,
                        today = today,
                        otherMonthMetrics = otherMetrics
                    )
                    if (isCurrentMonth) {
                        Spacer(Modifier.height(14.dp))
                        OverviewCurrentMonthCard(
                            selectedMonth = selectedMonth,
                            cashFlow = HomeMonthlyCashFlowDisplay(
                                income = 1100.0,
                                expenses = 1000.0,
                                net = 100.0
                            ),
                            netBalance = 980.25,
                            isNetBalanceLoading = false
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        // Current month starts with Safe to spend + current Month card containing Net balance
        composeTestRule.onNodeWithText("Safe to spend").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_net_balance_value").assertTextEquals("$980.25")
        composeTestRule.onNodeWithTag("dashboard_net_balance_caption")
            .assertTextEquals("Net balance, with November")

        // Tap previous month -> November 2026
        composeTestRule.onNodeWithTag("prev_month_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("overview_month_hero_label")
            .assertIsDisplayed()
            .assertTextEquals("Net in November")
        composeTestRule.onNodeWithTag("overview_month_hero_pill")
            .assertIsDisplayed()
            .assertTextEquals("Past month")
        composeTestRule.onNodeWithTag("overview_month_net_value")
            .assertIsDisplayed()
            .assertTextEquals("$775.00")
        composeTestRule.onNodeWithTag("overview_month_hero_caption")
            .assertIsDisplayed()
            .assertTextEquals("In $3,214 · Out $2,439")
        composeTestRule.onNodeWithTag("dashboard_net_balance_value")
            .assertTextEquals("$1,275.00")
        composeTestRule.onNodeWithTag("dashboard_net_balance_caption")
            .assertTextEquals("October + November")
        composeTestRule.onNodeWithText("Safe to spend").assertDoesNotExist()
        composeTestRule.onNodeWithTag("overview_current_month_card").assertDoesNotExist()

        // Tap Today -> returns to Safe to spend
        composeTestRule.onNodeWithText("Today").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Safe to spend").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_net_balance_value").assertTextEquals("$980.25")
        composeTestRule.onNodeWithTag("dashboard_net_balance_caption")
            .assertTextEquals("Net balance, with November")

        // Tap next month -> January 2027 (cross-year label & caption, Planned pill, negative net)
        composeTestRule.onNodeWithTag("next_month_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("overview_month_hero_label")
            .assertTextEquals("Net in January 2027")
        composeTestRule.onNodeWithTag("overview_month_hero_pill")
            .assertTextEquals("Planned")
        composeTestRule.onNodeWithTag("overview_month_net_value")
            .assertTextEquals("-$250.00")
        composeTestRule.onNodeWithTag("dashboard_net_balance_value")
            .assertTextEquals("-$150.00")
        composeTestRule.onNodeWithTag("dashboard_net_balance_caption")
            .assertTextEquals("December 2026 + January 2027")
    }

    @Test
    fun otherMonthHeaderAndLargeNegativeAmountsFitAt360dpAnd13FontScale() {
        val currentMonth = YearMonth.of(2026, 12)
        val pastMonth = YearMonth.of(2025, 9)
        val transactions = listOf(
            sampleTx("aug_out", "2025-08-10", TransactionType.EXPENSE, 10000.0),
            sampleTx("sep_in", "2025-09-05", TransactionType.INCOME, 5000.0),
            sampleTx("sep_out", "2025-09-12", TransactionType.EXPENSE, 128456.78)
        )
        val metrics = OverviewMonth.computeLocalMetrics(transactions, pastMonth)
        val forecast = ForecastEngine.compute(FinTrackSettings(), transactions)

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(density = 1f, fontScale = 1.3f)
            ) {
                MaterialTheme {
                    Box(
                        modifier = Modifier
                            .width(360.dp)
                            .padding(horizontal = 20.dp)
                    ) {
                        Column {
                            OverviewMonthBar(
                                selectedMonth = pastMonth,
                                isCurrentMonth = false,
                                onPrevMonth = {},
                                onNextMonth = {},
                                onResetToCurrentMonth = {}
                            )
                            Spacer(Modifier.height(14.dp))
                            OverviewHeroAndNetBalance(
                                selectedMonth = pastMonth,
                                currentTorontoMonth = currentMonth,
                                forecast = forecast,
                                checkingBalance = 0.0,
                                otherMonthMetrics = metrics
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        val todayBounds = composeTestRule
            .onNodeWithTag("overview_today_button")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Today tap target height (${todayBounds.bottom - todayBounds.top}) >= 48.dp",
            (todayBounds.bottom - todayBounds.top) >= 48.dp
        )

        val netValueBounds = composeTestRule
            .onNodeWithTag("overview_month_net_value")
            .assertIsDisplayed()
            .assertTextEquals("-$123,456.78")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Expected hero net amount right (${netValueBounds.right}) <= 340.dp content edge",
            netValueBounds.right <= 340.dp
        )

        val netBalanceCardBounds = composeTestRule
            .onNodeWithTag("dashboard_net_balance_card")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val netBalanceValueBounds = composeTestRule
            .onNodeWithTag("dashboard_net_balance_value")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Net balance value (${netBalanceValueBounds.right}) inside card (${netBalanceCardBounds.right})",
            netBalanceValueBounds.right <= netBalanceCardBounds.right
        )
    }
}
