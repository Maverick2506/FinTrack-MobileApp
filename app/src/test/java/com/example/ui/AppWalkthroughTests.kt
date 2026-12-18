package com.example.ui

import android.content.Context
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.MainActivity
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.TransactionType
import com.example.ui.viewmodel.FinTrackViewModel
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Shared setup: runs the real app on a simulated Android device (Robolectric) in a fresh, temporary
 * sandbox, in offline mode. No real data is read or written and nothing talks to the real backend.
 */
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xxhdpi")
abstract class AppTestBase {

    @get:Rule
    val compose = createEmptyComposeRule()

    protected lateinit var scenario: ActivityScenario<MainActivity>
    protected lateinit var vm: FinTrackViewModel
    protected val context: Context get() = ApplicationProvider.getApplicationContext()
    protected val diskJson = Json { ignoreUnknownKeys = true }

    @Before
    fun launch() {
        // Start with the biometric lock off, as a first-time user would.
        context.getSharedPreferences("fintrack_backend_auth_v1", Context.MODE_PRIVATE)
            .edit().clear().putBoolean("biometric_lock_enabled", false).commit()
        File(context.filesDir, "fintrack_store_v1.json").delete()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { vm = ViewModelProvider(it)[FinTrackViewModel::class.java] }
        compose.waitForIdle()
        val loginShown = compose.onAllNodes(hasTestTag("continue_offline_button"))
            .fetchSemanticsNodes().isNotEmpty()
        if (loginShown) {
            compose.onNodeWithTag("continue_offline_button").performScrollTo().performClick()
        } else {
            vm.continueOffline()
        }
        compose.waitForIdle()
        // Each test class runs in its own JVM (see forkEvery in app/build.gradle.kts), so every
        // scenario starts from an empty, offline workspace.
        assertEquals(0, vm.uiState.value.snapshot.transactions.size)
    }

    @After
    fun close() {
        scenario.close()
    }

    protected fun snap(): FinTrackSnapshot {
        compose.waitForIdle()
        return vm.uiState.value.snapshot
    }

    protected fun checking() = snap().settings.checkingBalance

    protected fun back() {
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    protected fun quickAdd(text: String) {
        compose.onNodeWithTag("quick_add_input").performTextInput(text)
        compose.waitForIdle()
        compose.onNodeWithTag("quick_add_submit_button").performScrollTo().performClick()
        compose.waitForIdle()
    }
}

/** Quick Add through the real UI, the ledger, delete/restore, and saving to disk. */
@RunWith(AndroidJUnit4::class)
class QuickAddFlowTest : AppTestBase() {

    @Test
    fun quickAdd_ledger_deleteRestore_andSavedToDisk() {
        val start = snap()
        val base = start.settings.checkingBalance // 0.0 in a fresh workspace

        compose.onNodeWithTag("header_quick_add_button").performClick()
        compose.waitForIdle()
        quickAdd("+2100 paycheque")
        quickAdd("45.50 groceries")

        val s = snap()
        assertEquals(start.transactions.size + 2, s.transactions.size)
        assertEquals(base + 2054.50, s.settings.checkingBalance, 0.001)

        // The expense shows up in the ledger
        compose.onNodeWithTag("nav_tab_ledger").performClick()
        compose.waitForIdle()
        assertTrue(
            "groceries row not shown in ledger",
            compose.onAllNodesWithText("Groceries", substring = false, ignoreCase = true, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        )

        // Delete moves money back; restore takes it out again
        val grocery = s.transactions.first { it.type == TransactionType.EXPENSE && it.name.equals("groceries", ignoreCase = true) }
        vm.deleteTransaction(grocery.id)
        assertEquals(base + 2100.0, checking(), 0.001)
        assertNotNull(snap().transactions.first { it.id == grocery.id }.deletedAt)
        vm.restoreTransaction(grocery.id)
        assertEquals(base + 2054.50, checking(), 0.001)

        // Data is written to the (temporary) app storage file
        val file = File(context.filesDir, "fintrack_store_v1.json")
        val deadline = System.currentTimeMillis() + 5_000
        var onDisk: FinTrackSnapshot? = null
        while (System.currentTimeMillis() < deadline) {
            onDisk = runCatching {
                diskJson.decodeFromString<FinTrackSnapshot>(file.readText())
            }.getOrNull()
            if (onDisk != null && onDisk.settings.checkingBalance == base + 2054.50 &&
                onDisk.transactions.firstOrNull { it.id == grocery.id }?.deletedAt == null &&
                onDisk.transactions.any { it.id == grocery.id }
            ) break
            Thread.sleep(50)
        }
        assertEquals(base + 2054.50, onDisk!!.settings.checkingBalance, 0.001)
        assertEquals(start.transactions.size + 2, onDisk.transactions.size)
    }
}

/** Card, debt and savings transfers on sample data, and exact reversal on delete. */
@RunWith(AndroidJUnit4::class)
class TransfersFlowTest : AppTestBase() {

    @Test
    fun transfers_reverseExactly_onSampleData() {
        vm.loadSampleWorkspace()
        val start = snap()
        val card = start.creditCards.first { it.currentBalance > 200 }
        val debt = start.debts.first { it.isActive && it.totalRemaining > 200 }
        val goal = start.savingsGoals.first()

        vm.payCreditCard(card.id, 100.0)
        vm.payDebt(debt.id, 150.0)
        vm.contributeToGoal(goal.id, 75.0)

        val after = snap()
        assertEquals(start.settings.checkingBalance - 325.0, after.settings.checkingBalance, 0.001)
        assertEquals(card.currentBalance - 100.0, after.creditCards.first { it.id == card.id }.currentBalance, 0.001)
        assertEquals(debt.totalRemaining - 150.0, after.debts.first { it.id == debt.id }.totalRemaining, 0.001)
        assertEquals(goal.currentAmount + 75.0, after.savingsGoals.first { it.id == goal.id }.currentAmount, 0.001)

        // Debt payments must not count as spending
        val newTx = after.transactions.take(3)
        assertTrue(newTx.all { it.type == TransactionType.TRANSFER })

        // Deleting all three restores every balance exactly
        newTx.forEach { vm.deleteTransaction(it.id) }
        val undone = snap()
        assertEquals(start.settings.checkingBalance, undone.settings.checkingBalance, 0.001)
        assertEquals(card.currentBalance, undone.creditCards.first { it.id == card.id }.currentBalance, 0.001)
        assertEquals(debt.totalRemaining, undone.debts.first { it.id == debt.id }.totalRemaining, 0.001)
        assertEquals(goal.currentAmount, undone.savingsGoals.first { it.id == goal.id }.currentAmount, 0.001)

        // Statement sync down and back up leaves the card where it started
        vm.syncCreditCard(card.id, card.currentBalance - 40.0)
        assertEquals(card.currentBalance - 40.0, snap().creditCards.first { it.id == card.id }.currentBalance, 0.001)
        val adj = snap().transactions.first()
        assertTrue(adj.amount > 0)
        vm.deleteTransaction(adj.id)
        assertEquals(card.currentBalance, snap().creditCards.first { it.id == card.id }.currentBalance, 0.001)
    }
}

/** Opens every tab and every More-menu screen with sample data loaded. */
@RunWith(AndroidJUnit4::class)
class AllScreensTest : AppTestBase() {

    @Test
    fun everyScreen_opensWithSampleData() {
        vm.loadSampleWorkspace()
        compose.waitForIdle()

        for (tab in listOf("overview", "ledger", "analytics", "debts", "overview")) {
            compose.onNodeWithTag("nav_tab_$tab").performClick()
            compose.waitForIdle()
        }

        // Every screen in the More menu except the camera-based receipt scanner
        val tiles = listOf(
            "cash-flow_calendar", "net_worth_&_investments", "savings_goals", "credit_cards",
            "subscriptions", "ask_fintrack_ai", "quick_add", "rules", "trash"
        )
        for (tile in tiles) {
            compose.onNodeWithTag("nav_tab_more").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("more_menu_$tile").performScrollTo().performClick()
            compose.waitForIdle()
            back()
        }
    }
}
