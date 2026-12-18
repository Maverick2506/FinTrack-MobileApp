package com.example.data

import android.content.Context
import com.example.data.model.AccountType
import com.example.data.model.AllocationMode
import com.example.data.model.AppThemePreset
import com.example.data.model.CategoryBudget
import com.example.data.model.CategoryRule
import com.example.data.model.CreditCard
import com.example.data.model.Debt
import com.example.data.model.FinTrackSettings
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.InvestmentAccount
import com.example.data.model.InvestmentCategory
import com.example.data.model.NetWorthSnapshotPoint
import com.example.data.model.Recurrence
import com.example.data.model.RegisteredAccountType
import com.example.data.model.SavingsAllocationRule
import com.example.data.model.SavingsGoal
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.domain.FormatUtils
import com.example.domain.NetWorthEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.round

class FinTrackRepository(context: Context) {

    private val storeFile = File(context.filesDir, "fintrack_store_v1.json")
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = false
        encodeDefaults = true
    }

    private val _snapshot = MutableStateFlow(loadFromDisk())
    val snapshot: StateFlow<FinTrackSnapshot> = _snapshot.asStateFlow()

    private fun loadFromDisk(): FinTrackSnapshot {
        return runCatching {
            if (storeFile.exists()) {
                json.decodeFromString<FinTrackSnapshot>(storeFile.readText())
            } else {
                FinTrackSnapshot()
            }
        }.getOrElse { FinTrackSnapshot() }
    }

    private fun persist(next: FinTrackSnapshot) {
        ioScope.launch {
            runCatching {
                val tmp = File(storeFile.parentFile, "fintrack_store_v1.tmp")
                tmp.writeText(json.encodeToString(next))
                tmp.renameTo(storeFile)
            }
        }
    }

    private fun mutate(transform: (FinTrackSnapshot) -> FinTrackSnapshot) {
        var updated: FinTrackSnapshot? = null
        _snapshot.update { current ->
            transform(current).also { updated = it }
        }
        updated?.let { persist(it) }
    }

    fun replaceSnapshot(next: FinTrackSnapshot) {
        _snapshot.value = next
        persist(next)
    }

    private fun roundCents(v: Double): Double = round(v * 100.0) / 100.0

    // --- Transactions ---

    fun upsertTransaction(tx: Transaction, isNew: Boolean) {
        mutate { state ->
            val previous = state.transactions.firstOrNull { it.id == tx.id }
            var checking = state.settings.checkingBalance
            var cards = state.creditCards

            // Reverse previous balance impact if editing a paid transaction
            if (!isNew && previous != null && previous.isPaid && previous.deletedAt == null) {
                val (c, updatedCards) = applyBalanceDelta(checking, cards, previous, reverse = true)
                checking = c
                cards = updatedCards
            }

            // Apply new balance impact if paid
            if (tx.isPaid && tx.deletedAt == null) {
                val (c, updatedCards) = applyBalanceDelta(checking, cards, tx, reverse = false)
                checking = c
                cards = updatedCards
            }

            val nextTransactions = if (isNew) {
                listOf(tx) + state.transactions
            } else {
                state.transactions.map { if (it.id == tx.id) tx else it }
            }

            state.copy(
                transactions = nextTransactions,
                creditCards = cards,
                settings = state.settings.copy(checkingBalance = roundCents(checking))
            )
        }
    }

    fun markTransactionPaid(id: String) {
        mutate { state ->
            val target = state.transactions.firstOrNull { it.id == id && !it.isPaid } ?: return@mutate state
            val (checking, cards) = applyBalanceDelta(
                state.settings.checkingBalance,
                state.creditCards,
                target,
                reverse = false
            )
            state.copy(
                transactions = state.transactions.map { if (it.id == id) it.copy(isPaid = true) else it },
                creditCards = cards,
                settings = state.settings.copy(checkingBalance = roundCents(checking))
            )
        }
    }

    fun softDeleteTransaction(id: String) {
        val now = System.currentTimeMillis()
        mutate { state ->
            val target = state.transactions.firstOrNull { it.id == id && it.deletedAt == null } ?: return@mutate state
            val (checking, cards) = if (target.isPaid) {
                applyBalanceDelta(state.settings.checkingBalance, state.creditCards, target, reverse = true)
            } else {
                state.settings.checkingBalance to state.creditCards
            }
            state.copy(
                transactions = state.transactions.map { if (it.id == id) it.copy(deletedAt = now) else it },
                creditCards = cards,
                settings = state.settings.copy(checkingBalance = roundCents(checking))
            )
        }
    }

    fun restoreTransaction(id: String) {
        mutate { state ->
            val target = state.transactions.firstOrNull { it.id == id && it.deletedAt != null } ?: return@mutate state
            val (checking, cards) = if (target.isPaid) {
                applyBalanceDelta(state.settings.checkingBalance, state.creditCards, target, reverse = false)
            } else {
                state.settings.checkingBalance to state.creditCards
            }
            state.copy(
                transactions = state.transactions.map { if (it.id == id) it.copy(deletedAt = null) else it },
                creditCards = cards,
                settings = state.settings.copy(checkingBalance = roundCents(checking))
            )
        }
    }

    fun permanentlyDeleteTransaction(id: String) {
        mutate { state ->
            state.copy(transactions = state.transactions.filterNot { it.id == id })
        }
    }

    fun emptyTrash() {
        mutate { state ->
            state.copy(transactions = state.transactions.filter { it.deletedAt == null })
        }
    }

    fun cancelSubscription(transactionId: String) {
        mutate { state ->
            state.copy(
                transactions = state.transactions.map {
                    if (it.id == transactionId) it.copy(recurrence = Recurrence.NONE) else it
                }
            )
        }
    }

    fun addQuickAddHistory(entry: String) {
        val trimmed = entry.trim()
        if (trimmed.isEmpty()) return
        mutate { state ->
            val updated = (listOf(trimmed) + state.settings.recentQuickAdds.filterNot {
                it.equals(trimmed, ignoreCase = true)
            }).take(6)
            state.copy(settings = state.settings.copy(recentQuickAdds = updated))
        }
    }

    // --- Checking Statement Sync ---

    fun syncCheckingBalance(targetBalance: Double) {
        mutate { state ->
            val diff = roundCents(targetBalance - state.settings.checkingBalance)
            if (kotlin.math.abs(diff) < 0.005) return@mutate state
            val adjustment = Transaction(
                id = UUID.randomUUID().toString(),
                name = "Statement Balance Adjustment",
                amount = kotlin.math.abs(diff),
                type = if (diff > 0) TransactionType.INCOME else TransactionType.EXPENSE,
                category = "Adjustment",
                date = FormatUtils.torontoTodayStr(),
                accountId = "checking",
                accountName = "Primary Checking",
                accountType = AccountType.CHECKING,
                isPaid = true
            )
            state.copy(
                transactions = listOf(adjustment) + state.transactions,
                settings = state.settings.copy(checkingBalance = roundCents(targetBalance))
            )
        }
    }

    // --- Credit Cards ---

    fun upsertCreditCard(card: CreditCard) {
        mutate { state ->
            val exists = state.creditCards.any { it.id == card.id }
            val next = if (exists) {
                state.creditCards.map { if (it.id == card.id) card else it }
            } else {
                state.creditCards + card
            }
            state.copy(creditCards = next)
        }
    }

    fun payCreditCard(cardId: String, amount: Double) {
        if (amount <= 0.0) return
        mutate { state ->
            val card = state.creditCards.firstOrNull { it.id == cardId } ?: return@mutate state
            val payAmt = roundCents(amount)
            val tx = Transaction(
                id = UUID.randomUUID().toString(),
                name = "${card.name} Payment",
                amount = payAmt,
                type = TransactionType.TRANSFER,
                category = "Debt",
                date = FormatUtils.torontoTodayStr(),
                accountId = "checking",
                accountName = "Primary Checking",
                accountType = AccountType.CHECKING,
                toAccountId = card.id,
                toAccountName = card.name,
                isPaid = true
            )
            state.copy(
                transactions = listOf(tx) + state.transactions,
                creditCards = state.creditCards.map {
                    if (it.id == cardId) it.copy(currentBalance = roundCents(max(0.0, it.currentBalance - payAmt)))
                    else it
                },
                settings = state.settings.copy(
                    checkingBalance = roundCents(state.settings.checkingBalance - payAmt)
                )
            )
        }
    }

    fun syncCreditCardBalance(cardId: String, targetBalance: Double) {
        mutate { state ->
            val card = state.creditCards.firstOrNull { it.id == cardId } ?: return@mutate state
            val diff = roundCents(targetBalance - card.currentBalance)
            if (kotlin.math.abs(diff) < 0.005) return@mutate state
            val adjustment = Transaction(
                id = UUID.randomUUID().toString(),
                name = "${card.name} Statement Sync",
                amount = diff,
                type = TransactionType.EXPENSE,
                category = "Adjustment",
                date = FormatUtils.torontoTodayStr(),
                accountId = card.id,
                accountName = card.name,
                accountType = AccountType.CREDIT_CARD,
                isPaid = true
            )
            state.copy(
                transactions = listOf(adjustment) + state.transactions,
                creditCards = state.creditCards.map {
                    if (it.id == cardId) it.copy(currentBalance = roundCents(max(0.0, targetBalance))) else it
                }
            )
        }
    }

    fun deleteCreditCard(cardId: String) {
        mutate { state ->
            state.copy(creditCards = state.creditCards.filterNot { it.id == cardId })
        }
    }

    // --- Debts ---

    fun upsertDebt(debt: Debt) {
        mutate { state ->
            val exists = state.debts.any { it.id == debt.id }
            val next = if (exists) {
                state.debts.map { if (it.id == debt.id) debt else it }
            } else {
                state.debts + debt
            }
            state.copy(debts = next)
        }
    }

    fun payDebt(debtId: String, amount: Double) {
        if (amount <= 0.0) return
        mutate { state ->
            val debt = state.debts.firstOrNull { it.id == debtId } ?: return@mutate state
            val payAmt = roundCents(amount)
            val newRemaining = roundCents(max(0.0, debt.totalRemaining - payAmt))
            val tx = Transaction(
                id = UUID.randomUUID().toString(),
                name = "${debt.name} Payment",
                amount = payAmt,
                type = TransactionType.EXPENSE,
                category = "Debt",
                date = FormatUtils.torontoTodayStr(),
                accountId = "checking",
                accountName = "Primary Checking",
                accountType = AccountType.CHECKING,
                toAccountId = debt.id,
                toAccountName = debt.name,
                isPaid = true
            )
            state.copy(
                transactions = listOf(tx) + state.transactions,
                debts = state.debts.map {
                    if (it.id == debtId) it.copy(
                        totalRemaining = newRemaining,
                        isActive = newRemaining > 0.0
                    ) else it
                },
                settings = state.settings.copy(
                    checkingBalance = roundCents(state.settings.checkingBalance - payAmt)
                )
            )
        }
    }

    fun syncDebtBalance(debtId: String, targetBalance: Double) {
        mutate { state ->
            val newBal = roundCents(max(0.0, targetBalance))
            state.copy(
                debts = state.debts.map {
                    if (it.id == debtId) it.copy(totalRemaining = newBal, isActive = newBal > 0.0) else it
                }
            )
        }
    }

    fun deleteDebt(debtId: String) {
        mutate { state ->
            state.copy(debts = state.debts.filterNot { it.id == debtId })
        }
    }

    fun toggleDebtInterest(enabled: Boolean) {
        mutate { state ->
            state.copy(settings = state.settings.copy(debtInterestEnabled = enabled))
        }
    }

    // --- Savings Goals ---

    fun upsertSavingsGoal(goal: SavingsGoal) {
        mutate { state ->
            val exists = state.savingsGoals.any { it.id == goal.id }
            val next = if (exists) {
                state.savingsGoals.map { if (it.id == goal.id) goal else it }
            } else {
                state.savingsGoals + goal
            }
            state.copy(savingsGoals = next)
        }
    }

    fun contributeToGoal(goalId: String, amount: Double) {
        if (amount <= 0.0) return
        mutate { state ->
            val goal = state.savingsGoals.firstOrNull { it.id == goalId } ?: return@mutate state
            val amt = roundCents(amount)
            val tx = Transaction(
                id = UUID.randomUUID().toString(),
                name = "Transfer to ${goal.name}",
                amount = amt,
                type = TransactionType.TRANSFER,
                category = "Savings Transfer",
                date = FormatUtils.torontoTodayStr(),
                accountId = "checking",
                accountName = "Primary Checking",
                accountType = AccountType.CHECKING,
                toAccountId = goal.id,
                toAccountName = goal.name,
                isPaid = true
            )
            state.copy(
                transactions = listOf(tx) + state.transactions,
                savingsGoals = state.savingsGoals.map {
                    if (it.id == goalId) it.copy(
                        currentAmount = roundCents(it.currentAmount + amt),
                        contributedLast90Days = roundCents(it.contributedLast90Days + amt)
                    ) else it
                },
                settings = state.settings.copy(
                    checkingBalance = roundCents(state.settings.checkingBalance - amt)
                )
            )
        }
    }

    fun deleteSavingsGoal(goalId: String) {
        mutate { state ->
            state.copy(
                savingsGoals = state.savingsGoals.filterNot { it.id == goalId },
                settings = state.settings.copy(
                    allocationRules = state.settings.allocationRules.filterNot { it.goalId == goalId }
                )
            )
        }
    }

    fun contributeMultipleGoals(splits: List<Pair<String, Double>>, notePrefix: String = "Auto-allocate") {
        val valid = splits.filter { it.second > 0.0 }
        if (valid.isEmpty()) return
        mutate { state ->
            val today = FormatUtils.torontoTodayStr()
            val goalsById = state.savingsGoals.associateBy { it.id }
            val newTransactions = mutableListOf<Transaction>()
            val addedPerGoal = mutableMapOf<String, Double>()
            var totalDeducted = 0.0

            for ((goalId, rawAmount) in valid) {
                val goal = goalsById[goalId] ?: continue
                val amt = roundCents(rawAmount)
                if (amt <= 0.0) continue
                totalDeducted = roundCents(totalDeducted + amt)
                addedPerGoal[goalId] = roundCents((addedPerGoal[goalId] ?: 0.0) + amt)
                newTransactions.add(
                    Transaction(
                        id = UUID.randomUUID().toString(),
                        name = "$notePrefix → ${goal.name}",
                        amount = amt,
                        type = TransactionType.TRANSFER,
                        category = "Savings Transfer",
                        date = today,
                        accountId = "checking",
                        accountName = "Primary Checking",
                        accountType = AccountType.CHECKING,
                        toAccountId = goal.id,
                        toAccountName = goal.name,
                        isPaid = true
                    )
                )
            }

            if (newTransactions.isEmpty()) return@mutate state
            state.copy(
                transactions = newTransactions + state.transactions,
                savingsGoals = state.savingsGoals.map { goal ->
                    val addAmt = addedPerGoal[goal.id] ?: 0.0
                    if (addAmt > 0.0) {
                        goal.copy(
                            currentAmount = roundCents(goal.currentAmount + addAmt),
                            contributedLast90Days = roundCents(goal.contributedLast90Days + addAmt)
                        )
                    } else goal
                },
                settings = state.settings.copy(
                    checkingBalance = roundCents(state.settings.checkingBalance - totalDeducted)
                )
            )
        }
    }

    fun upsertAllocationRule(rule: SavingsAllocationRule) {
        mutate { state ->
            val existing = state.settings.allocationRules
            val exists = existing.any { it.id == rule.id }
            val next = if (exists) {
                existing.map { if (it.id == rule.id) rule else it }
            } else {
                existing + rule
            }
            state.copy(settings = state.settings.copy(allocationRules = next))
        }
    }

    fun toggleAllocationRule(ruleId: String, enabled: Boolean) {
        mutate { state ->
            val next = state.settings.allocationRules.map {
                if (it.id == ruleId) it.copy(enabled = enabled) else it
            }
            state.copy(settings = state.settings.copy(allocationRules = next))
        }
    }

    fun deleteAllocationRule(ruleId: String) {
        mutate { state ->
            val next = state.settings.allocationRules.filterNot { it.id == ruleId }
            state.copy(settings = state.settings.copy(allocationRules = next))
        }
    }

    fun updateAutoAllocateIncomeEnabled(enabled: Boolean) {
        mutate { state ->
            state.copy(settings = state.settings.copy(autoAllocateIncomeEnabled = enabled))
        }
    }

    // --- Investment Accounts & Net Worth History ---

    fun upsertInvestmentAccount(account: InvestmentAccount) {
        mutate { state ->
            val existing = state.settings.investmentAccounts
            val exists = existing.any { it.id == account.id }
            val nextAccounts = if (exists) {
                existing.map { if (it.id == account.id) account else it }
            } else {
                existing + account
            }
            val intermediate = state.copy(
                settings = state.settings.copy(investmentAccounts = nextAccounts)
            )
            appendOrUpdateTodayNetWorth(intermediate)
        }
    }

    fun updateInvestmentValue(accountId: String, newValue: Double) {
        val clean = roundCents(max(0.0, newValue))
        val today = FormatUtils.torontoTodayStr()
        mutate { state ->
            val nextAccounts = state.settings.investmentAccounts.map {
                if (it.id == accountId) it.copy(currentValue = clean, lastUpdatedDate = today) else it
            }
            val intermediate = state.copy(
                settings = state.settings.copy(investmentAccounts = nextAccounts)
            )
            appendOrUpdateTodayNetWorth(intermediate)
        }
    }

    fun deleteInvestmentAccount(accountId: String) {
        mutate { state ->
            val nextAccounts = state.settings.investmentAccounts.filterNot { it.id == accountId }
            val intermediate = state.copy(
                settings = state.settings.copy(investmentAccounts = nextAccounts)
            )
            appendOrUpdateTodayNetWorth(intermediate)
        }
    }

    fun recordTodayNetWorthSnapshot() {
        mutate { state -> appendOrUpdateTodayNetWorth(state) }
    }

    fun upsertNetWorthSnapshot(point: NetWorthSnapshotPoint) {
        mutate { state ->
            val clean = point.copy(
                netWorth = roundCents(point.netWorth),
                totalAssets = roundCents(max(0.0, point.totalAssets)),
                totalLiabilities = roundCents(max(0.0, point.totalLiabilities)),
                investmentsValue = roundCents(max(0.0, point.investmentsValue)),
                cashAndSavings = roundCents(max(0.0, point.cashAndSavings))
            )
            val updatedHistory = (state.settings.netWorthHistory
                .filterNot { it.date == clean.date } + clean)
                .sortedBy { it.date }
                .takeLast(365)
            state.copy(
                settings = state.settings.copy(netWorthHistory = updatedHistory)
            )
        }
    }

    fun deleteNetWorthSnapshot(date: String) {
        mutate { state ->
            val updatedHistory = state.settings.netWorthHistory.filterNot { it.date == date }
            state.copy(
                settings = state.settings.copy(netWorthHistory = updatedHistory)
            )
        }
    }

    fun updatePaychequeRolloverEnabled(enabled: Boolean) {
        mutate { state ->
            state.copy(settings = state.settings.copy(paychequeRolloverEnabled = enabled))
        }
    }

    fun updatePaychequeSplitPercentages(needsPct: Int, wantsPct: Int, savingsPct: Int) {
        mutate { state ->
            state.copy(
                settings = state.settings.copy(
                    paychequeNeedsPercent = needsPct.coerceIn(10, 85),
                    paychequeWantsPercent = wantsPct.coerceIn(5, 70),
                    paychequeSavingsPercent = savingsPct.coerceIn(5, 70)
                )
            )
        }
    }

    fun updateAppTheme(preset: AppThemePreset) {
        mutate { state ->
            state.copy(settings = state.settings.copy(appTheme = preset))
        }
    }

    private fun appendOrUpdateTodayNetWorth(state: FinTrackSnapshot): FinTrackSnapshot {
        val point = NetWorthEngine.buildPointForSnapshot(state)
        val updatedHistory = (state.settings.netWorthHistory
            .filterNot { it.date == point.date } + point)
            .sortedBy { it.date }
            .takeLast(365)
        return state.copy(
            settings = state.settings.copy(netWorthHistory = updatedHistory)
        )
    }

    // --- Budgets, Rules, Forecast Settings ---

    fun saveBudget(category: String, monthlyLimit: Double) {
        mutate { state ->
            val others = state.budgets.filterNot { it.category == category }
            state.copy(budgets = others + CategoryBudget(category, roundCents(monthlyLimit)))
        }
    }

    fun deleteBudget(category: String) {
        mutate { state ->
            state.copy(budgets = state.budgets.filterNot { it.category == category })
        }
    }

    fun upsertRule(rule: CategoryRule) {
        mutate { state ->
            val exists = state.rules.any { it.id == rule.id }
            val next = if (exists) {
                state.rules.map { if (it.id == rule.id) rule else it }
            } else {
                state.rules + rule
            }
            state.copy(rules = next)
        }
    }

    fun deleteRule(ruleId: String) {
        mutate { state ->
            state.copy(rules = state.rules.filterNot { it.id == ruleId })
        }
    }

    fun updateForecastBuffer(buffer: Double) {
        mutate { state ->
            state.copy(settings = state.settings.copy(forecastBuffer = roundCents(max(0.0, buffer))))
        }
    }

    fun updateExpectedPay(amount: Double?, cadence: Recurrence, nextDate: String?) {
        mutate { state ->
            state.copy(
                settings = state.settings.copy(
                    expectedPayAmount = amount?.let { roundCents(it) },
                    expectedPayCadence = cadence,
                    expectedPayNextDate = nextDate
                )
            )
        }
    }

    fun updateBudgetWarningThreshold(percent: Int) {
        val clamped = percent.coerceIn(50, 99)
        mutate { state ->
            state.copy(settings = state.settings.copy(budgetWarningThresholdPercent = clamped))
        }
    }

    fun updateBudgetNotificationsEnabled(enabled: Boolean) {
        mutate { state ->
            state.copy(settings = state.settings.copy(budgetNotificationsEnabled = enabled))
        }
    }

    fun updateBillRemindersEnabled(enabled: Boolean) {
        mutate { state ->
            state.copy(settings = state.settings.copy(billRemindersEnabled = enabled))
        }
    }

    fun updateBillReminderLeadDays(days: Int) {
        val clamped = days.coerceIn(1, 30)
        mutate { state ->
            state.copy(settings = state.settings.copy(billReminderLeadDays = clamped))
        }
    }

    // Optional user-triggered sample budget so first-time users can explore charts if desired
    fun loadSampleWorkspace() {
        val today = FormatUtils.torontoToday()
        val card1Id = "card-cobalt"
        val card2Id = "card-visa"
        val sample = FinTrackSnapshot(
            creditCards = listOf(
                CreditCard(
                    id = card1Id,
                    name = "Amex Cobalt",
                    currentBalance = 642.80,
                    creditLimit = 5000.0,
                    dueDate = today.plusDays(11).toString(),
                    statementDay = 15,
                    apr = 20.99
                ),
                CreditCard(
                    id = card2Id,
                    name = "TD Cash Back Visa",
                    currentBalance = 215.40,
                    creditLimit = 3500.0,
                    dueDate = today.plusDays(18).toString(),
                    statementDay = 22,
                    apr = 19.99
                )
            ),
            debts = listOf(
                Debt(
                    id = "debt-auto",
                    name = "Auto Loan",
                    totalAmount = 18000.0,
                    totalRemaining = 8450.0,
                    monthlyPayment = 385.0,
                    paymentFrequency = Recurrence.MONTHLY,
                    interestRate = 5.49,
                    autoPay = true
                ),
                Debt(
                    id = "debt-student",
                    name = "Student Loan",
                    totalAmount = 12000.0,
                    totalRemaining = 4120.0,
                    monthlyPayment = 210.0,
                    paymentFrequency = Recurrence.MONTHLY,
                    interestRate = 7.20,
                    autoPay = false
                )
            ),
            savingsGoals = listOf(
                SavingsGoal(
                    id = "goal-ef",
                    name = "Emergency Fund",
                    currentAmount = 6400.0,
                    targetAmount = 10000.0,
                    targetDate = today.plusMonths(9).toString(),
                    registeredType = RegisteredAccountType.TFSA,
                    contributionRoom = 14000.0,
                    contributedLast90Days = 1350.0
                ),
                SavingsGoal(
                    id = "goal-home",
                    name = "Home Down Payment",
                    currentAmount = 4800.0,
                    targetAmount = 16000.0,
                    targetDate = today.plusMonths(18).toString(),
                    registeredType = RegisteredAccountType.FHSA,
                    contributionRoom = 8000.0,
                    contributedLast90Days = 1500.0
                )
            ),
            budgets = listOf(
                CategoryBudget("Food & Drink", 550.0),
                CategoryBudget("Essentials", 1600.0),
                CategoryBudget("Transportation", 220.0),
                CategoryBudget("Subscription", 120.0),
                CategoryBudget("Shopping", 300.0)
            ),
            rules = listOf(
                CategoryRule("rule-1", "No Frills", "Food & Drink", "Amex Cobalt"),
                CategoryRule("rule-2", "Toronto Hydro", "Essentials", "Primary Checking"),
                CategoryRule("rule-3", "Presto", "Transportation", "TD Cash Back Visa")
            ),
            transactions = listOf(
                Transaction(
                    id = "tx-1",
                    name = "Bi-weekly Paycheque",
                    amount = 2350.0,
                    type = TransactionType.INCOME,
                    category = "Income",
                    date = today.minusDays(4).toString(),
                    isPaid = true,
                    recurrence = Recurrence.BI_WEEKLY
                ),
                Transaction(
                    id = "tx-2",
                    name = "Rent",
                    amount = 1450.0,
                    type = TransactionType.EXPENSE,
                    category = "Essentials",
                    date = today.withDayOfMonth(1).toString(),
                    isPaid = true,
                    recurrence = Recurrence.MONTHLY
                ),
                Transaction(
                    id = "tx-3",
                    name = "No Frills Groceries",
                    amount = 128.45,
                    type = TransactionType.EXPENSE,
                    category = "Food & Drink",
                    date = today.minusDays(1).toString(),
                    accountId = card1Id,
                    accountName = "Amex Cobalt",
                    accountType = AccountType.CREDIT_CARD,
                    isPaid = true
                ),
                Transaction(
                    id = "tx-4",
                    name = "Toronto Hydro",
                    amount = 114.20,
                    type = TransactionType.EXPENSE,
                    category = "Essentials",
                    date = today.plusDays(3).toString(),
                    isPaid = false,
                    recurrence = Recurrence.MONTHLY
                ),
                Transaction(
                    id = "tx-5",
                    name = "Bell Fiber Internet",
                    amount = 79.10,
                    type = TransactionType.EXPENSE,
                    category = "Essentials",
                    date = today.plusDays(6).toString(),
                    isPaid = false,
                    recurrence = Recurrence.MONTHLY
                ),
                Transaction(
                    id = "tx-6",
                    name = "Spotify Duo",
                    amount = 16.94,
                    type = TransactionType.EXPENSE,
                    category = "Subscription",
                    date = today.minusDays(2).toString(),
                    accountId = card1Id,
                    accountName = "Amex Cobalt",
                    accountType = AccountType.CREDIT_CARD,
                    isPaid = true,
                    recurrence = Recurrence.MONTHLY
                ),
                Transaction(
                    id = "tx-7",
                    name = "Netflix Standard",
                    amount = 18.63,
                    type = TransactionType.EXPENSE,
                    category = "Subscription",
                    date = today.plusDays(8).toString(),
                    accountId = card2Id,
                    accountName = "TD Cash Back Visa",
                    accountType = AccountType.CREDIT_CARD,
                    isPaid = false,
                    recurrence = Recurrence.MONTHLY
                ),
                Transaction(
                    id = "tx-8",
                    name = "Presto Transit Reload",
                    amount = 60.00,
                    type = TransactionType.EXPENSE,
                    category = "Transportation",
                    date = today.minusDays(3).toString(),
                    accountId = card2Id,
                    accountName = "TD Cash Back Visa",
                    accountType = AccountType.CREDIT_CARD,
                    isPaid = true
                ),
                Transaction(
                    id = "tx-9",
                    name = "Coffee & Lunch",
                    amount = 24.50,
                    type = TransactionType.EXPENSE,
                    category = "Food & Drink",
                    date = today.toString(),
                    accountId = card1Id,
                    accountName = "Amex Cobalt",
                    accountType = AccountType.CREDIT_CARD,
                    isPaid = true,
                    tags = listOf("work")
                )
            ),
            settings = FinTrackSettings(
                checkingBalance = 3280.50,
                forecastBuffer = 500.0,
                expectedPayAmount = 2350.0,
                expectedPayCadence = Recurrence.BI_WEEKLY,
                expectedPayNextDate = today.plusDays(10).toString(),
                debtInterestEnabled = true,
                recentQuickAdds = listOf("24.50 lunch cobalt", "60 presto visa"),
                allocationRules = listOf(
                    SavingsAllocationRule(
                        id = "alloc-ef",
                        goalId = "goal-ef",
                        mode = AllocationMode.PERCENTAGE,
                        value = 10.0,
                        enabled = true,
                        stopAtTarget = true
                    ),
                    SavingsAllocationRule(
                        id = "alloc-home",
                        goalId = "goal-home",
                        mode = AllocationMode.PERCENTAGE,
                        value = 12.0,
                        enabled = true,
                        stopAtTarget = true
                    )
                ),
                autoAllocateIncomeEnabled = true,
                investmentAccounts = listOf(
                    InvestmentAccount(
                        id = "inv-tfsa-etf",
                        name = "Wealthsimple TFSA ETFs",
                        institution = "Wealthsimple",
                        category = InvestmentCategory.REGISTERED,
                        currentValue = 18450.0,
                        costBasis = 15200.0,
                        tickerOrNotes = "XEQT · VFV core index portfolio",
                        lastUpdatedDate = today.toString()
                    ),
                    InvestmentAccount(
                        id = "inv-rrsp-index",
                        name = "Questrade RRSP Growth",
                        institution = "Questrade",
                        category = InvestmentCategory.RETIREMENT,
                        currentValue = 24800.0,
                        costBasis = 20500.0,
                        tickerOrNotes = "VGRO · Automated monthly contributions",
                        lastUpdatedDate = today.toString()
                    ),
                    InvestmentAccount(
                        id = "inv-crypto",
                        name = "Digital Assets",
                        institution = "Ledger Vault",
                        category = InvestmentCategory.CRYPTO,
                        currentValue = 3150.0,
                        costBasis = 2600.0,
                        tickerOrNotes = "BTC · ETH long-term hold",
                        lastUpdatedDate = today.toString()
                    )
                ),
                netWorthHistory = listOf(
                    NetWorthSnapshotPoint(
                        date = today.minusMonths(5).toString(),
                        netWorth = 34200.0,
                        totalAssets = 50800.0,
                        totalLiabilities = 16600.0,
                        investmentsValue = 38100.0,
                        cashAndSavings = 12700.0
                    ),
                    NetWorthSnapshotPoint(
                        date = today.minusMonths(4).toString(),
                        netWorth = 36850.0,
                        totalAssets = 52900.0,
                        totalLiabilities = 16050.0,
                        investmentsValue = 39800.0,
                        cashAndSavings = 13100.0
                    ),
                    NetWorthSnapshotPoint(
                        date = today.minusMonths(3).toString(),
                        netWorth = 38900.0,
                        totalAssets = 54400.0,
                        totalLiabilities = 15500.0,
                        investmentsValue = 41200.0,
                        cashAndSavings = 13200.0
                    ),
                    NetWorthSnapshotPoint(
                        date = today.minusMonths(2).toString(),
                        netWorth = 41600.0,
                        totalAssets = 56600.0,
                        totalLiabilities = 15000.0,
                        investmentsValue = 43050.0,
                        cashAndSavings = 13550.0
                    ),
                    NetWorthSnapshotPoint(
                        date = today.minusMonths(1).toString(),
                        netWorth = 44750.0,
                        totalAssets = 59200.0,
                        totalLiabilities = 14450.0,
                        investmentsValue = 44900.0,
                        cashAndSavings = 14300.0
                    ),
                    NetWorthSnapshotPoint(
                        date = today.toString(),
                        netWorth = 47488.35,
                        totalAssets = 60880.50,
                        totalLiabilities = 13392.15,
                        investmentsValue = 46400.0,
                        cashAndSavings = 14480.50
                    )
                )
            )
        )
        mutate { sample }
    }

    private fun applyBalanceDelta(
        checking: Double,
        cards: List<CreditCard>,
        tx: Transaction,
        reverse: Boolean
    ): Pair<Double, List<CreditCard>> {
        val sign = if (reverse) -1.0 else 1.0
        var nextChecking = checking
        var nextCards = cards

        when (tx.type) {
            TransactionType.INCOME -> {
                if (tx.accountType == AccountType.CHECKING) {
                    nextChecking += sign * tx.amount
                }
            }
            TransactionType.EXPENSE -> {
                if (tx.accountType == AccountType.CHECKING) {
                    nextChecking -= sign * tx.amount
                } else if (tx.accountType == AccountType.CREDIT_CARD) {
                    nextCards = cards.map { card ->
                        if (card.id == tx.accountId) {
                            card.copy(currentBalance = roundCents(max(0.0, card.currentBalance + sign * tx.amount)))
                        } else card
                    }
                }
            }
            TransactionType.TRANSFER -> {
                if (tx.accountType == AccountType.CHECKING) {
                    nextChecking -= sign * tx.amount
                }
            }
        }
        return roundCents(nextChecking) to nextCards
    }
}
