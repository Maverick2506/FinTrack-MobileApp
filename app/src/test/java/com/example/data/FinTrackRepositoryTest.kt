package com.example.data

import com.example.data.model.AccountType
import com.example.data.model.AppThemePreset
import com.example.data.model.CreditCard
import com.example.data.model.Debt
import com.example.data.model.FinTrackSettings
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.InvestmentAccount
import com.example.data.model.SavingsGoal
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.isAdjustment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FinTrackRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun newRepo(seed: FinTrackSnapshot? = null): Pair<FinTrackRepository, File> {
        val file = File(tempFolder.newFolder(), "fintrack_store_v1.json")
        val repo = FinTrackRepository(
            storeFile = file,
            ioDispatcher = Dispatchers.Unconfined,
            onPersistError = {}
        )
        if (seed != null) {
            repo.replaceSnapshot(seed)
        }
        return repo to file
    }

    private fun baseSnapshot(): FinTrackSnapshot = FinTrackSnapshot(
        creditCards = listOf(
            CreditCard(id = "card-1", name = "Visa", currentBalance = 200.0, creditLimit = 3000.0),
            CreditCard(id = "card-2", name = "Amex", currentBalance = 500.0, creditLimit = 5000.0)
        ),
        savingsGoals = listOf(
            SavingsGoal(
                id = "goal-1",
                name = "Emergency",
                currentAmount = 1000.0,
                targetAmount = 5000.0,
                contributedLast90Days = 300.0
            ),
            SavingsGoal(
                id = "goal-2",
                name = "Travel",
                currentAmount = 250.0,
                targetAmount = 2000.0,
                contributedLast90Days = 50.0
            )
        ),
        debts = listOf(
            Debt(
                id = "debt-1",
                name = "Car Loan",
                totalAmount = 10000.0,
                totalRemaining = 500.0,
                monthlyPayment = 250.0,
                isActive = true
            )
        ),
        settings = FinTrackSettings(checkingBalance = 2000.0)
    )

    @Test
    fun creditCardPayment_overpayment_softDeleteAndRestore_isExactRoundTrip() {
        val (repo, _) = newRepo(baseSnapshot())

        // Overpay card-1 (balance 200, pay 350 -> internal credit -150)
        repo.payCreditCard("card-1", 350.0)
        val afterPay = repo.snapshot.value
        assertEquals(1650.0, afterPay.settings.checkingBalance, 0.001)
        assertEquals(-150.0, afterPay.creditCards.first { it.id == "card-1" }.currentBalance, 0.001)

        val txId = afterPay.transactions.first().id
        repo.softDeleteTransaction(txId)
        val afterDelete = repo.snapshot.value
        assertEquals(2000.0, afterDelete.settings.checkingBalance, 0.001)
        assertEquals(200.0, afterDelete.creditCards.first { it.id == "card-1" }.currentBalance, 0.001)

        repo.restoreTransaction(txId)
        val afterRestore = repo.snapshot.value
        assertEquals(1650.0, afterRestore.settings.checkingBalance, 0.001)
        assertEquals(-150.0, afterRestore.creditCards.first { it.id == "card-1" }.currentBalance, 0.001)
    }

    @Test
    fun savingsContribution_andMultiContribution_deleteAndRestoreReversesGoalAndChecking() {
        val (repo, _) = newRepo(baseSnapshot())

        repo.contributeToGoal("goal-1", 400.0)
        val afterSingle = repo.snapshot.value
        assertEquals(1600.0, afterSingle.settings.checkingBalance, 0.001)
        val goalAfter = afterSingle.savingsGoals.first { it.id == "goal-1" }
        assertEquals(1400.0, goalAfter.currentAmount, 0.001)
        assertEquals(700.0, goalAfter.contributedLast90Days, 0.001)

        val singleTxId = afterSingle.transactions.first().id
        repo.softDeleteTransaction(singleTxId)
        val afterDelete = repo.snapshot.value
        assertEquals(2000.0, afterDelete.settings.checkingBalance, 0.001)
        val goalReverted = afterDelete.savingsGoals.first { it.id == "goal-1" }
        assertEquals(1000.0, goalReverted.currentAmount, 0.001)
        assertEquals(300.0, goalReverted.contributedLast90Days, 0.001)

        repo.contributeMultipleGoals(listOf("goal-1" to 100.0, "goal-2" to 150.0))
        val afterMulti = repo.snapshot.value
        assertEquals(1750.0, afterMulti.settings.checkingBalance, 0.001)
        assertEquals(1100.0, afterMulti.savingsGoals.first { it.id == "goal-1" }.currentAmount, 0.001)
        assertEquals(400.0, afterMulti.savingsGoals.first { it.id == "goal-2" }.currentAmount, 0.001)
    }

    @Test
    fun payDebt_recordsTransfer_deactivatesOnPayoff_andReactivatesOnDelete() {
        val (repo, _) = newRepo(baseSnapshot())

        repo.payDebt("debt-1", 500.0)
        val afterPay = repo.snapshot.value
        val tx = afterPay.transactions.first()
        assertEquals(TransactionType.TRANSFER, tx.type)
        assertEquals("debt-1", tx.toAccountId)
        assertEquals(1500.0, afterPay.settings.checkingBalance, 0.001)

        val debtAfter = afterPay.debts.first { it.id == "debt-1" }
        assertEquals(0.0, debtAfter.totalRemaining, 0.001)
        assertFalse(debtAfter.isActive)

        repo.softDeleteTransaction(tx.id)
        val afterDelete = repo.snapshot.value
        assertEquals(2000.0, afterDelete.settings.checkingBalance, 0.001)
        val debtRestored = afterDelete.debts.first { it.id == "debt-1" }
        assertEquals(500.0, debtRestored.totalRemaining, 0.001)
        assertTrue(debtRestored.isActive)
    }

    @Test
    fun syncCreditCardBalance_upAndDown_neverCreatesNegativeAmountAndReversesCleanly() {
        val (repo, _) = newRepo(baseSnapshot())

        // Balance decreases from 200 -> 120
        repo.syncCreditCardBalance("card-1", 120.0)
        val afterDown = repo.snapshot.value
        val downTx = afterDown.transactions.first()
        assertTrue(downTx.amount > 0.0)
        assertEquals(80.0, downTx.amount, 0.001)
        assertTrue(downTx.isAdjustment())
        assertEquals(TransactionType.TRANSFER, downTx.type)
        assertEquals(120.0, afterDown.creditCards.first { it.id == "card-1" }.currentBalance, 0.001)
        assertEquals(2000.0, afterDown.settings.checkingBalance, 0.001)

        // Deleting decrease adjustment restores card to 200 without touching checking
        repo.softDeleteTransaction(downTx.id)
        assertEquals(200.0, repo.snapshot.value.creditCards.first { it.id == "card-1" }.currentBalance, 0.001)
        assertEquals(2000.0, repo.snapshot.value.settings.checkingBalance, 0.001)

        // Balance increases from 200 -> 265.50
        repo.syncCreditCardBalance("card-1", 265.50)
        val afterUp = repo.snapshot.value
        val upTx = afterUp.transactions.first()
        assertEquals(65.50, upTx.amount, 0.001)
        assertTrue(upTx.isAdjustment())
        assertEquals(TransactionType.EXPENSE, upTx.type)
        assertEquals(265.50, afterUp.creditCards.first { it.id == "card-1" }.currentBalance, 0.001)

        repo.softDeleteTransaction(upTx.id)
        assertEquals(200.0, repo.snapshot.value.creditCards.first { it.id == "card-1" }.currentBalance, 0.001)
    }

    @Test
    fun upsertTransaction_editAmountAndDestination_reversesOldAndAppliesNew() {
        val (repo, _) = newRepo(baseSnapshot())

        val initialTransfer = Transaction(
            id = "tx-edit-1",
            name = "Card Payment",
            amount = 100.0,
            type = TransactionType.TRANSFER,
            category = "Debt",
            date = "2026-05-01",
            accountId = "checking",
            accountName = "Primary Checking",
            accountType = AccountType.CHECKING,
            toAccountId = "card-1",
            toAccountName = "Visa",
            isPaid = true
        )
        repo.upsertTransaction(initialTransfer, isNew = true)
        assertEquals(1900.0, repo.snapshot.value.settings.checkingBalance, 0.001)
        assertEquals(100.0, repo.snapshot.value.creditCards.first { it.id == "card-1" }.currentBalance, 0.001)

        // Edit to transfer 250 to goal-1 instead
        val edited = initialTransfer.copy(
            amount = 250.0,
            toAccountId = "goal-1",
            toAccountName = "Emergency"
        )
        repo.upsertTransaction(edited, isNew = false)
        val state = repo.snapshot.value
        assertEquals(1750.0, state.settings.checkingBalance, 0.001)
        assertEquals(200.0, state.creditCards.first { it.id == "card-1" }.currentBalance, 0.001)
        assertEquals(1250.0, state.savingsGoals.first { it.id == "goal-1" }.currentAmount, 0.001)
        assertEquals(550.0, state.savingsGoals.first { it.id == "goal-1" }.contributedLast90Days, 0.001)
    }

    @Test
    fun corruptStoreFile_isBackedUpOnLoadInsteadOfSilentlyWiped() {
        val dir = tempFolder.newFolder()
        val storeFile = File(dir, "fintrack_store_v1.json")
        storeFile.writeText("{ not valid json !!!")

        val errors = mutableListOf<Throwable>()
        val repo = FinTrackRepository(
            storeFile = storeFile,
            ioDispatcher = Dispatchers.Unconfined,
            onPersistError = { errors.add(it) }
        )

        assertTrue(errors.isNotEmpty())
        assertEquals(0.0, repo.snapshot.value.settings.checkingBalance, 0.001)
        val backups = dir.listFiles { f -> f.name.startsWith("fintrack_store_v1.corrupt-") }.orEmpty()
        assertEquals(1, backups.size)
        assertEquals("{ not valid json !!!", backups.first().readText())
    }

    @Test
    fun mergeRemoteSnapshot_preservesLocalOnlySettingsAtomically() = runBlocking {
        val local = baseSnapshot().copy(
            settings = FinTrackSettings(
                checkingBalance = 100.0,
                budgetWarningThresholdPercent = 90,
                appTheme = AppThemePreset.MIDNIGHT_INDIGO,
                investmentAccounts = listOf(
                    InvestmentAccount(id = "inv-1", name = "TFSA", currentValue = 12000.0)
                ),
                recentQuickAdds = listOf("15 coffee")
            )
        )
        val (repo, _) = newRepo(local)

        val remote = FinTrackSnapshot(
            settings = FinTrackSettings(
                checkingBalance = 4321.50,
                forecastBuffer = 750.0,
                appTheme = AppThemePreset.WEALTHSIMPLE_LIGHT
            )
        )
        repo.mergeRemoteSnapshot(remote)
        repo.awaitPersisted()

        val merged = repo.snapshot.value
        assertEquals(4321.50, merged.settings.checkingBalance, 0.001)
        assertEquals(750.0, merged.settings.forecastBuffer, 0.001)
        assertEquals(90, merged.settings.budgetWarningThresholdPercent)
        assertEquals(AppThemePreset.MIDNIGHT_INDIGO, merged.settings.appTheme)
        assertEquals(1, merged.settings.investmentAccounts.size)
        assertNotNull(merged.settings.recentQuickAdds.firstOrNull())
    }

    @Test
    fun debtPayment_editAmountFrom150To175_updatesDebtTo325AndCheckingTo1825() {
        val (repo, _) = newRepo(baseSnapshot())

        val payment = Transaction(
            id = "tx-debt-pay-1",
            name = "Payment for Car Loan",
            amount = 150.0,
            type = TransactionType.TRANSFER,
            category = "Debt",
            date = "2026-05-05",
            accountId = "checking",
            accountName = "Primary Checking",
            accountType = AccountType.CHECKING,
            toAccountId = "debt-1",
            toAccountName = "Car Loan",
            isPaid = true,
            recurringGroupId = "rg-car-loan"
        )
        repo.upsertTransaction(payment, isNew = true)

        assertEquals(1850.0, repo.snapshot.value.settings.checkingBalance, 0.001)
        assertEquals(350.0, repo.snapshot.value.debts.first { it.id == "debt-1" }.totalRemaining, 0.001)

        val existing = repo.snapshot.value.transactions.first { it.id == "tx-debt-pay-1" }
        val edited = existing.copy(amount = 175.0)
        repo.upsertTransaction(edited, isNew = false)

        val afterEdit = repo.snapshot.value
        assertEquals(1825.0, afterEdit.settings.checkingBalance, 0.001)
        assertEquals(325.0, afterEdit.debts.first { it.id == "debt-1" }.totalRemaining, 0.001)
        val savedTx = afterEdit.transactions.first { it.id == "tx-debt-pay-1" }
        assertEquals("debt-1", savedTx.toAccountId)
        assertEquals("rg-car-loan", savedTx.recurringGroupId)
    }

    @Test
    fun pastDatedCardCharge_alreadyInCardBalance_doesNotAlterCardBalance() {
        val (repo, _) = newRepo(baseSnapshot())

        val historicalCharge = Transaction(
            id = "tx-hist-1",
            name = "Past Coffee",
            amount = 12.50,
            type = TransactionType.EXPENSE,
            category = "Food & Drink",
            date = "2026-04-01",
            accountId = "card-1",
            accountName = "Visa",
            accountType = AccountType.CREDIT_CARD,
            isPaid = true
        )
        repo.upsertTransaction(historicalCharge, isNew = true, applyBalanceEffect = false)

        assertEquals(200.0, repo.snapshot.value.creditCards.first { it.id == "card-1" }.currentBalance, 0.001)
        assertTrue(repo.snapshot.value.transactions.any { it.id == "tx-hist-1" })
    }

    @Test
    fun mergeRemoteSnapshot_onlyPreservesSavedMonthlyTotalsWhenMonthMatchesCurrentMonth() = runBlocking {
        val dec2026 = java.time.YearMonth.of(2026, 12)
        val jan2027 = java.time.YearMonth.of(2027, 1)

        val initialDec = baseSnapshot().copy(
            dashboardMonthIncome = 2100.00,
            dashboardMonthSpending = 1990.11,
            dashboardMonthSummaryMonth = "2026-12"
        )
        val (repo, _) = newRepo(initialDec)

        // Same month (Dec 2026) with missing remote summary -> preserves Dec totals
        repo.mergeRemoteSnapshot(FinTrackSnapshot(), currentMonth = dec2026)
        assertEquals(2100.00, repo.snapshot.value.dashboardMonthIncome!!, 0.001)
        assertEquals(1990.11, repo.snapshot.value.dashboardMonthSpending!!, 0.001)
        assertEquals("2026-12", repo.snapshot.value.dashboardMonthSummaryMonth)

        // New month (Jan 2027) with missing remote summary -> clears Dec totals instead of reusing them
        repo.mergeRemoteSnapshot(FinTrackSnapshot(), currentMonth = jan2027)
        assertEquals(null, repo.snapshot.value.dashboardMonthIncome)
        assertEquals(null, repo.snapshot.value.dashboardMonthSpending)
        assertEquals(null, repo.snapshot.value.dashboardMonthSummaryMonth)

        // Legacy data without month tag -> never preserved on missing remote summary
        val (legacyRepo, _) = newRepo(
            baseSnapshot().copy(
                dashboardMonthIncome = 2100.00,
                dashboardMonthSpending = 1990.11,
                dashboardMonthSummaryMonth = null
            )
        )
        legacyRepo.mergeRemoteSnapshot(FinTrackSnapshot(), currentMonth = dec2026)
        assertEquals(null, legacyRepo.snapshot.value.dashboardMonthIncome)
        assertEquals(null, legacyRepo.snapshot.value.dashboardMonthSpending)
        assertEquals(null, legacyRepo.snapshot.value.dashboardMonthSummaryMonth)

        // New month (Jan 2027) with fresh remote summary -> stores Jan totals and "2027-01"
        repo.mergeRemoteSnapshot(
            FinTrackSnapshot(
                dashboardMonthIncome = 1750.00,
                dashboardMonthSpending = 310.00,
                dashboardMonthSummaryMonth = "2027-01"
            ),
            currentMonth = jan2027
        )
        assertEquals(1750.00, repo.snapshot.value.dashboardMonthIncome!!, 0.001)
        assertEquals(310.00, repo.snapshot.value.dashboardMonthSpending!!, 0.001)
        assertEquals("2027-01", repo.snapshot.value.dashboardMonthSummaryMonth)
    }
}
