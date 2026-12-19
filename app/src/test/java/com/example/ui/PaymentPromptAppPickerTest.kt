package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.data.ObservedAppRecord
import com.example.domain.PaymentNotificationParser
import com.example.ui.components.AddPaymentPromptAppDialogContent
import com.example.ui.components.ResolvedAppInfo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PaymentPromptAppPickerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun searchFindsAppByRealNameAfterNamesLoadLateWithoutReopeningDialog() {
        val observed = listOf(
            ObservedAppRecord("com.xyz.bankapp", 1_766_100_005_000L),
            ObservedAppRecord("com.other.chat", 1_766_100_001_000L)
        )
        var resolvedApps by mutableStateOf<Map<String, ResolvedAppInfo>>(emptyMap())

        composeTestRule.setContent {
            MaterialTheme {
                AddPaymentPromptAppDialogContent(
                    observedApps = observed,
                    enabledPackages = PaymentNotificationParser.DEFAULT_ENABLED_PACKAGES,
                    resolvedApps = resolvedApps,
                    onEnablePackage = {},
                    onClearDisabledObservedApps = {},
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Search by real app name BEFORE PackageManager finishes loading
        composeTestRule.onNodeWithTag("payment_prompts_app_search_input")
            .performTextInput("Maple")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_prompts_search_empty_state").assertIsDisplayed()

        // Names finish loading late while the dialog stays open
        resolvedApps = mapOf(
            "com.xyz.bankapp" to ResolvedAppInfo("com.xyz.bankapp", "Maple Bank", null, true),
            "com.other.chat" to ResolvedAppInfo("com.other.chat", "Chat App", null, true)
        )
        composeTestRule.waitForIdle()

        // Dialog immediately recalculates and displays the matching app by real name
        composeTestRule.onNodeWithTag("picker_payment_app_com_xyz_bankapp").assertIsDisplayed()
        composeTestRule.onNodeWithText("Maple Bank").assertIsDisplayed()
    }

    @Test
    fun searchAlsoRecalculatesWhenSnapshotStateMapIsMutatedInPlace() {
        val observed = listOf(
            ObservedAppRecord("com.maple.mobile", 1_766_100_005_000L)
        )
        val stateMap = mutableStateMapOf<String, ResolvedAppInfo>()

        composeTestRule.setContent {
            MaterialTheme {
                AddPaymentPromptAppDialogContent(
                    observedApps = observed,
                    enabledPackages = PaymentNotificationParser.DEFAULT_ENABLED_PACKAGES,
                    resolvedApps = stateMap,
                    onEnablePackage = {},
                    onClearDisabledObservedApps = {},
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_prompts_app_search_input")
            .performTextInput("Northern Credit")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("payment_prompts_search_empty_state").assertIsDisplayed()

        // Mutate the same SnapshotStateMap instance in-place
        stateMap["com.maple.mobile"] = ResolvedAppInfo("com.maple.mobile", "Northern Credit Union", null, true)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("picker_payment_app_com_maple_mobile").assertIsDisplayed()
        composeTestRule.onNodeWithText("Northern Credit Union").assertIsDisplayed()
    }

    @Test
    fun searchAndManualEntryRemainVisibleAndUsableAt360x640WithKeyboardOpen() {
        // Simulate 360x640dp screen with ~300dp soft keyboard + system bars open (340dp remaining height)
        val manyApps = (1..20).map { idx ->
            ObservedAppRecord("com.seen.app$idx", 1_766_100_000_000L + idx * 1_000L)
        }
        val addedPackages = mutableListOf<String>()

        composeTestRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 340.dp)) {
                    AddPaymentPromptAppDialogContent(
                        observedApps = manyApps,
                        enabledPackages = PaymentNotificationParser.DEFAULT_ENABLED_PACKAGES,
                        resolvedApps = emptyMap(),
                        onEnablePackage = { addedPackages.add(it) },
                        onClearDisabledObservedApps = {},
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_prompts_app_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_payment_app_package_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("confirm_add_payment_app_package_button").assertIsDisplayed()

        // Verify manual entry and Add button are actually usable while constrained
        composeTestRule.onNodeWithTag("add_payment_app_package_input")
            .performTextInput("com.mybank.canada")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("confirm_add_payment_app_package_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("com.mybank.canada"), addedPackages)
    }
}
