package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.data.model.AppThemePreset
import com.example.data.model.Recurrence
import com.example.domain.PaychequeCyclePlan
import com.example.ui.components.BillReminderSettingsCard
import com.example.ui.components.CompactSummaryBar
import com.example.ui.components.LedgerDatePreset
import com.example.ui.components.MoreMenuSheetContent
import com.example.ui.components.MoreTileEntry
import com.example.ui.components.PaychequeCycleHeroCard
import com.example.ui.components.SummaryMetric
import com.example.ui.components.formatLedgerTotalsCaption
import com.example.ui.components.resolveLedgerDateRange
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Rose400
import com.example.ui.theme.Zinc100
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.BackendConnectionState
import com.example.ui.viewmodel.BiometricLockState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp")
class Version39Part2UiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun samplePlan(usingRealPaycheques: Boolean) = PaychequeCyclePlan(
        cycleStart = LocalDate.of(2025, 12, 23),
        cycleEnd = LocalDate.of(2026, 1, 5),
        nextPayday = LocalDate.of(2026, 1, 6),
        cycleDays = 14,
        daysRemaining = 4,
        cadenceLabel = "Bi-Weekly",
        isPayConfigured = true,
        paychequeAmount = 2150.0,
        rolloverEnabled = true,
        totalRolloverDelta = 0.0,
        effectiveCyclePool = 2150.0,
        committedBillsTotal = 600.0,
        spentSoFarTotal = 300.0,
        unpaidBillsRemainingTotal = 300.0,
        plannedSavingsTarget = 430.0,
        plannedNeedsTarget = 1075.0,
        plannedWantsTarget = 645.0,
        safeDiscretionaryLeft = 1120.0,
        needsPercent = 50,
        wantsPercent = 30,
        savingsPercent = 20,
        cycleBillEvents = emptyList(),
        categoryRollovers = emptyList(),
        usingRealPaycheques = usingRealPaycheques
    )

    @Test
    fun settingsForecastAndPay_showsExpectedPayRowAndOpensDialog_at360dpAnd13xFont() {
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                MaterialTheme {
                    MoreMenuSheetContent(
                        primaryTiles = listOf(
                            MoreTileEntry(SubscriptionsRoute, "Subscriptions", Icons.Outlined.Repeat, badgeCount = 2, testTagKey = "subscriptions")
                        ),
                        utilityTiles = listOf(
                            MoreTileEntry(MonthReportRoute, "Month report", Icons.Outlined.Assessment, testTagKey = "month_report"),
                            MoreTileEntry(RulesRoute, "Rules", Icons.Outlined.AutoFixHigh, testTagKey = "rules"),
                            MoreTileEntry(TrashRoute, "Trash", Icons.Outlined.DeleteOutline, testTagKey = "trash")
                        ),
                        selectedTheme = AppThemePreset.entries.first(),
                        initialTabSettings = true,
                        biometricLockState = BiometricLockState(),
                        connectionState = BackendConnectionState(authMode = AuthMode.CONNECTED),
                        expectedPayAmount = 2000.0,
                        expectedPayCadence = Recurrence.BI_WEEKLY,
                        expectedPayNextDate = "2026-01-07",
                        usesRealPaycheques = true,
                        onSelectTheme = {},
                        onNavigate = {},
                        onToggleBiometricLock = {},
                        onSelectRelockTimeout = {},
                        onLockNow = {},
                        onOpenDeviceSecuritySettings = {},
                        onSyncNow = {},
                        onSignOut = {},
                        onSignOutAllDevices = {},
                        onOpenBackendLogin = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Expand "Forecast and pay" section
        composeTestRule.onNodeWithText("Forecast and pay").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Expected pay").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_expected_pay_status")
            .performScrollTo()
            .assertTextContains("Not used now: your real paycheques are used")

        composeTestRule.onNodeWithTag("settings_expected_pay_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp")
    fun settingsForecastAndPay_clickingExpectedPayOpensExpectedPayDialog() {
        composeTestRule.setContent {
            MaterialTheme {
                MoreMenuSheetContent(
                    primaryTiles = listOf(
                        MoreTileEntry(SubscriptionsRoute, "Subscriptions", Icons.Outlined.Repeat, badgeCount = 2, testTagKey = "subscriptions")
                    ),
                    utilityTiles = listOf(
                        MoreTileEntry(MonthReportRoute, "Month report", Icons.Outlined.Assessment, testTagKey = "month_report"),
                        MoreTileEntry(RulesRoute, "Rules", Icons.Outlined.AutoFixHigh, testTagKey = "rules"),
                        MoreTileEntry(TrashRoute, "Trash", Icons.Outlined.DeleteOutline, testTagKey = "trash")
                    ),
                    selectedTheme = AppThemePreset.entries.first(),
                    initialTabSettings = true,
                    biometricLockState = BiometricLockState(),
                    connectionState = BackendConnectionState(authMode = AuthMode.CONNECTED),
                    expectedPayAmount = 2000.0,
                    expectedPayCadence = Recurrence.BI_WEEKLY,
                    expectedPayNextDate = "2026-01-07",
                    usesRealPaycheques = false,
                    onSelectTheme = {},
                    onNavigate = {},
                    onToggleBiometricLock = {},
                    onSelectRelockTimeout = {},
                    onLockNow = {},
                    onOpenDeviceSecuritySettings = {},
                    onSyncNow = {},
                    onSignOut = {},
                    onSignOutAllDevices = {},
                    onOpenBackendLogin = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Forecast and pay").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_expected_pay_status")
            .performScrollTo()
            .assertTextContains("$2,000 · Next Jan 7")

        composeTestRule.onNodeWithTag("settings_expected_pay_button")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithTag("settings_expected_pay_button").performClick()
        repeat(5) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeTestRule.mainClock.advanceTimeByFrame()
        }

        composeTestRule.onNodeWithText("Expected Paycheque").assertExists()
        composeTestRule.onNodeWithTag("expected_pay_date_input").assertExists()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w412dp-h915dp")
    fun paychequeHeroCard_hidesEditPayWhenRealPaychequesUsed_at412dpAnd13xFont() {
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                MaterialTheme {
                    PaychequeCycleHeroCard(
                        plan = samplePlan(usingRealPaycheques = true),
                        onToggleRollover = {},
                        onEditPaySchedule = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("paycheque_edit_schedule_button").assertDoesNotExist()
    }

    @Test
    fun paychequeHeroCard_showsEditPayWhenExpectedPayUsed_at360dpAnd13xFont() {
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                MaterialTheme {
                    PaychequeCycleHeroCard(
                        plan = samplePlan(usingRealPaycheques = false),
                        onToggleRollover = {},
                        onEditPaySchedule = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("paycheque_edit_schedule_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun billReminderSettingsCard_showsAllowNotificationsButtonWith48dpTarget_at360dpAnd13xFont() {
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                MaterialTheme {
                    BillReminderSettingsCard(
                        remindersEnabled = false,
                        leadDays = 3,
                        activeReminderCount = 2,
                        hasNotificationPermission = false,
                        onToggleReminders = {},
                        onSelectLeadDays = {},
                        onRequestPermission = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bill_reminders_allow_notifications_button")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun ledgerTotalsBar_displaysCaptionAndNetWithoutNetCleared_at360dpAnd13xFont() {
        val caption = formatLedgerTotalsCaption(
            preset = LedgerDatePreset.THIS_MONTH,
            resolvedRange = resolveLedgerDateRange(LedgerDatePreset.THIS_MONTH, "", "", LocalDate.of(2026, 1, 15)),
            hasNonDateFilter = true
        )
        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.3f)) {
                MaterialTheme {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(text = caption, modifier = Modifier.testTag("ledger_totals_caption"))
                        CompactSummaryBar(
                            items = listOf(
                                SummaryMetric("Income", "+$3,200", Emerald400),
                                SummaryMetric("Expenses", "-$1,450", Rose400),
                                SummaryMetric("Net", "+$1,750", Zinc100)
                            )
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ledger_totals_caption")
            .assertIsDisplayed()
            .assertTextContains("This Month · paid only · filtered")
        composeTestRule.onNodeWithText("NET").assertIsDisplayed()
        composeTestRule.onNodeWithText("NET CLEARED").assertDoesNotExist()
    }
}
