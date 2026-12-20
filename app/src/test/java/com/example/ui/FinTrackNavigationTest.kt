package com.example.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.testing.TestNavHostController
import com.example.widget.WidgetIntents
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FinTrackNavigationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var navController: TestNavHostController

    @Composable
    private fun NavigationHarness() {
        val context = LocalContext.current
        val controller = androidx.compose.runtime.remember {
            TestNavHostController(context).apply {
                navigatorProvider.addNavigator(ComposeNavigator())
            }
        }
        navController = controller

        Column {
            // Top-level tabs mirroring NavigationBar / NavigationRail in FinTrackApp
            Button(
                onClick = { controller.navigateTopLevelTab(OverviewRoute) },
                modifier = Modifier.testTag("nav_tab_overview")
            ) { Text("Overview") }
            Button(
                onClick = { controller.navigateTopLevelTab(LedgerRoute) },
                modifier = Modifier.testTag("nav_tab_ledger")
            ) { Text("Ledger") }
            Button(
                onClick = { controller.navigateTopLevelTab(AnalyticsRoute) },
                modifier = Modifier.testTag("nav_tab_analytics")
            ) { Text("Analytics") }
            Button(
                onClick = { controller.navigateTopLevelTab(DebtsRoute) },
                modifier = Modifier.testTag("nav_tab_debts")
            ) { Text("Debts") }
            Button(
                onClick = { controller.popBackStack() },
                modifier = Modifier.testTag("top_bar_back_button")
            ) { Text("Back") }

            NavHost(
                navController = controller,
                startDestination = OverviewRoute
            ) {
                composable<OverviewRoute> {
                    Column {
                        Text("Overview Screen", modifier = Modifier.testTag("screen_overview"))
                        Button(
                            onClick = { controller.navigateSecondaryPage(SubscriptionsRoute) },
                            modifier = Modifier.testTag("overview_open_subscriptions")
                        ) { Text("Subscriptions") }
                        Button(
                            onClick = { controller.navigateSecondaryPage(CalendarRoute) },
                            modifier = Modifier.testTag("overview_open_6d_plan")
                        ) { Text("6d plan") }
                    }
                }
                composable<LedgerRoute> {
                    var savedFilter by rememberSaveable { mutableStateOf("All") }
                    Column {
                        Text("Ledger Screen: $savedFilter", modifier = Modifier.testTag("screen_ledger"))
                        Button(
                            onClick = { savedFilter = "Groceries" },
                            modifier = Modifier.testTag("ledger_set_filter")
                        ) { Text("Filter Groceries") }
                        Button(
                            onClick = { controller.navigateSecondaryPage(TrashRoute) },
                            modifier = Modifier.testTag("ledger_open_trash")
                        ) { Text("Trash") }
                    }
                }
                composable<AnalyticsRoute> {
                    Text("Analytics Screen", modifier = Modifier.testTag("screen_analytics"))
                }
                composable<DebtsRoute> {
                    Text("Debts Screen", modifier = Modifier.testTag("screen_debts"))
                }
                composable<SubscriptionsRoute> {
                    Column {
                        Text("Subscriptions Screen", modifier = Modifier.testTag("screen_subscriptions"))
                        Button(
                            onClick = { controller.navigateSecondaryPage(QuickAddRoute) },
                            modifier = Modifier.testTag("header_quick_add_button")
                        ) { Text("Quick Add") }
                    }
                }
                composable<CalendarRoute> {
                    Text("Calendar Screen", modifier = Modifier.testTag("screen_calendar"))
                }
                composable<TrashRoute> {
                    Text("Trash Screen", modifier = Modifier.testTag("screen_trash"))
                }
                composable<QuickAddRoute> {
                    Text("Quick Add Screen", modifier = Modifier.testTag("screen_quick_add"))
                }
                composable<SavingsRoute> { Text("Savings") }
                composable<CreditCardsRoute> { Text("Cards") }
                composable<RulesRoute> { Text("Rules") }
                composable<AdvisorRoute> { Text("Advisor") }
                composable<ReceiptScannerRoute> { Text("Receipt") }
                composable<NetWorthRoute> { Text("Net Worth") }
                composable<MonthReportRoute> { Text("Month Report") }
                composable<ReviewRoute> { Text("Review") }
            }
        }
    }

    private fun setUpNavHost() {
        composeTestRule.setContent { NavigationHarness() }
        composeTestRule.waitForIdle()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(OverviewRoute::class) == true)
    }

    @Test
    fun overview_subscriptions_overviewTab_showsOverview() {
        setUpNavHost()

        composeTestRule.onNodeWithTag("overview_open_subscriptions").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("screen_subscriptions").assertIsDisplayed()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(SubscriptionsRoute::class) == true)

        composeTestRule.onNodeWithTag("nav_tab_overview").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("screen_overview").assertIsDisplayed()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(OverviewRoute::class) == true)
    }

    @Test
    fun overview_6dPlan_overviewTab_showsOverview() {
        setUpNavHost()

        composeTestRule.onNodeWithTag("overview_open_6d_plan").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("screen_calendar").assertIsDisplayed()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(CalendarRoute::class) == true)

        composeTestRule.onNodeWithTag("nav_tab_overview").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("screen_overview").assertIsDisplayed()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(OverviewRoute::class) == true)
    }

    @Test
    fun overview_subscriptions_ledgerTab_overviewTab_showsOverview() {
        setUpNavHost()

        composeTestRule.onNodeWithTag("overview_open_subscriptions").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("screen_subscriptions").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_ledger").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("screen_ledger").assertIsDisplayed()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(LedgerRoute::class) == true)

        composeTestRule.onNodeWithTag("nav_tab_overview").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("screen_overview").assertIsDisplayed()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(OverviewRoute::class) == true)
    }

    @Test
    fun ledger_trash_ledgerTab_showsLedger() {
        setUpNavHost()

        composeTestRule.onNodeWithTag("nav_tab_ledger").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("screen_ledger").assertIsDisplayed()

        composeTestRule.onNodeWithTag("ledger_open_trash").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("screen_trash").assertIsDisplayed()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(TrashRoute::class) == true)

        composeTestRule.onNodeWithTag("nav_tab_ledger").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("screen_ledger").assertIsDisplayed()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(LedgerRoute::class) == true)
    }

    @Test
    fun ledgerStateIsPreservedAndSecondaryPagesAreNotRestored() {
        setUpNavHost()

        // Navigate to Ledger and set saved filter state
        composeTestRule.onNodeWithTag("nav_tab_ledger").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ledger_set_filter").performClick()
        composeTestRule.waitForIdle()

        // Open Trash from Ledger, then switch to Overview tab
        composeTestRule.onNodeWithTag("ledger_open_trash").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("screen_trash").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_tab_overview").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("screen_overview").assertIsDisplayed()

        // Switch back to Ledger tab: Ledger should be shown (NOT Trash) with saved filter intact
        composeTestRule.onNodeWithTag("nav_tab_ledger").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(LedgerRoute::class) == true)
        composeTestRule.onNodeWithTag("screen_ledger")
            .assertIsDisplayed()
            .assertTextEquals("Ledger Screen: Groceries")
    }

    @Test
    fun backFromSecondaryPagesReturnsToPreviousPage() {
        setUpNavHost()

        // Overview > Subscriptions > QuickAdd > Back -> Subscriptions > Back -> Overview
        composeTestRule.onNodeWithTag("overview_open_subscriptions").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("header_quick_add_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(QuickAddRoute::class) == true)

        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(SubscriptionsRoute::class) == true)

        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(OverviewRoute::class) == true)

        // Overview > 6d plan (Calendar) > Back -> Overview
        composeTestRule.onNodeWithTag("overview_open_6d_plan").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(CalendarRoute::class) == true)

        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(OverviewRoute::class) == true)

        // Ledger > Trash > Back -> Ledger
        composeTestRule.onNodeWithTag("nav_tab_ledger").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ledger_open_trash").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(TrashRoute::class) == true)

        composeTestRule.onNodeWithTag("top_bar_back_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(LedgerRoute::class) == true)
    }

    @Test
    fun widgetTapBeforeNavGraphIsReady_doesNotCrashAndNavigatesOnceGraphAttaches() {
        // 1. Before NavHost sets its graph on a cold start, navigation helper safely returns false
        val uninitializedController = TestNavHostController(RuntimeEnvironment.getApplication()).apply {
            navigatorProvider.addNavigator(ComposeNavigator())
        }
        assertFalse(uninitializedController.isGraphReady())
        assertFalse(uninitializedController.navigateToWidgetDestinationIfReady(WidgetIntents.DEST_QUICK_ADD))
        assertFalse(uninitializedController.navigateToWidgetDestinationIfReady(WidgetIntents.DEST_SUBSCRIPTIONS))
        assertFalse(uninitializedController.navigateToWidgetDestinationIfReady(WidgetIntents.DEST_LEDGER))

        // 2. Cold start with a pending widget destination waits until NavHost attaches its graph
        var pendingWidgetDest by mutableStateOf<String?>(WidgetIntents.DEST_QUICK_ADD)
        var consumedCount = 0

        composeTestRule.setContent {
            val context = LocalContext.current
            val controller = androidx.compose.runtime.remember {
                TestNavHostController(context).apply {
                    navigatorProvider.addNavigator(ComposeNavigator())
                }
            }
            navController = controller
            val backStackEntry by controller.currentBackStackEntryAsState()
            val isNavGraphReady = backStackEntry?.destination != null

            LaunchedEffect(pendingWidgetDest, isNavGraphReady) {
                val dest = pendingWidgetDest?.trim()?.takeIf { it.isNotEmpty() } ?: return@LaunchedEffect
                if (!isNavGraphReady) return@LaunchedEffect
                if (controller.navigateToWidgetDestinationIfReady(dest)) {
                    consumedCount += 1
                    pendingWidgetDest = null
                }
            }

            NavHost(
                navController = controller,
                startDestination = OverviewRoute
            ) {
                composable<OverviewRoute> { Text("Overview", modifier = Modifier.testTag("cold_overview")) }
                composable<QuickAddRoute> { Text("Quick Add", modifier = Modifier.testTag("cold_quick_add")) }
                composable<SubscriptionsRoute> { Text("Subscriptions", modifier = Modifier.testTag("cold_subs")) }
                composable<LedgerRoute> { Text("Ledger", modifier = Modifier.testTag("cold_ledger")) }
            }
        }

        composeTestRule.waitForIdle()
        assertTrue(navController.isGraphReady())
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(QuickAddRoute::class) == true)
        assertTrue(consumedCount == 1)
        composeTestRule.onNodeWithTag("cold_quick_add").assertIsDisplayed()

        // Subsequent widget taps also route cleanly to Subscriptions and Ledger
        composeTestRule.runOnIdle { pendingWidgetDest = WidgetIntents.DEST_SUBSCRIPTIONS }
        composeTestRule.waitForIdle()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(SubscriptionsRoute::class) == true)
        composeTestRule.onNodeWithTag("cold_subs").assertIsDisplayed()

        composeTestRule.runOnIdle { pendingWidgetDest = WidgetIntents.DEST_LEDGER }
        composeTestRule.waitForIdle()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute(LedgerRoute::class) == true)
        composeTestRule.onNodeWithTag("cold_ledger").assertIsDisplayed()
    }
}
