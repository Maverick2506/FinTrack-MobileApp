package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.ui.screens.DashboardNetBalanceSummary
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DashboardNetBalanceUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun loadingStateNeverShowsZeroAndShowsPlaceholder() {
        composeTestRule.setContent {
            MaterialTheme {
                DashboardNetBalanceSummary(
                    netBalance = null,
                    isLoading = true
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Net balance").assertIsDisplayed()
        composeTestRule.onNodeWithText("Last month + this month").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_net_balance_value").assertTextEquals("—")
    }

    @Test
    fun missingValueShowsDash() {
        composeTestRule.setContent {
            MaterialTheme {
                DashboardNetBalanceSummary(
                    netBalance = null,
                    isLoading = false
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("dashboard_net_balance_value").assertTextEquals("—")
    }

    @Test
    fun negativeLargeAmountFitsAt360dpWidthAnd13FontScale() {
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
                        DashboardNetBalanceSummary(
                            netBalance = -123456.78,
                            isLoading = false
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        val cardBounds = composeTestRule
            .onNodeWithTag("dashboard_net_balance_card")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val valueNode = composeTestRule
            .onNodeWithTag("dashboard_net_balance_value")
            .assertIsDisplayed()
            .assertTextEquals("-$123,456.78")
        val valueBounds = valueNode.getUnclippedBoundsInRoot()

        assertTrue(
            "Expected Net balance value (${valueBounds.right}) to fit inside card (${cardBounds.right})",
            valueBounds.right <= cardBounds.right
        )
    }
}
