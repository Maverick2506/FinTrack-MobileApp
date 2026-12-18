package com.example.data.remote

import com.example.data.model.AccountType
import com.example.data.model.CategoryBudget
import com.example.data.model.CategoryRule
import com.example.data.model.CreditCard
import com.example.data.model.Debt
import com.example.data.model.FinTrackSettings
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.Recurrence
import com.example.data.model.RegisteredAccountType
import com.example.data.model.SavingsGoal
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Instant

data class AdvisorMessage(
    val id: String,
    val isUser: Boolean,
    val text: String
)

data class FinancialAdviceCardData(
    val headline: String,
    val bullets: List<String>
)

/**
 * Coordinates all API calls and DTO mapping against Maverick2506/Fintrack-backend.
 */
class FinTrackBackendSync(
    val authStore: SecureAuthStore,
    private val client: FinTrackRemoteClient
) {

    fun isAuthenticated(): Boolean = !authStore.getToken().isNullOrBlank()

    fun isOfflineModeSelected(): Boolean = authStore.isOfflineModeSelected()

    fun setOfflineMode(enabled: Boolean) {
        authStore.setOfflineModeSelected(enabled)
    }

    fun getBaseUrl(): String = authStore.getBaseUrl()

    fun updateBaseUrl(rawUrl: String): String? = authStore.saveBaseUrl(rawUrl)

    fun resetBaseUrl(): String = authStore.resetBaseUrl()

    fun formatError(throwable: Throwable): String = client.formatError(throwable)

    suspend fun testHealth(): Result<HealthResponse> = withContext(Dispatchers.IO) {
        runCatching { client.service().getHealth() }
    }

    suspend fun login(password: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val response = client.service().login(LoginRequest(password = password))
            if (response.token.isBlank()) {
                throw IllegalStateException("Server did not return a session token.")
            }
            authStore.saveToken(response.token)
        }
    }

    fun signOutLocal() {
        authStore.clearToken()
        authStore.setOfflineModeSelected(false)
    }

    suspend fun signOutAllDevices(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            client.service().signOutAll()
            authStore.clearToken()
            authStore.setOfflineModeSelected(false)
        }
    }

    suspend fun fetchFullSnapshot(existingSettings: FinTrackSettings): Result<FinTrackSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                val api = client.service()
                coroutineScope {
                    val dashboardDef = async { api.getDashboard() }
                    val ledgerDef = async { api.getLedger(from = "2020-01-01") }
                    val trashDef = async { runCatching { api.getTrash() }.getOrDefault(emptyList()) }
                    val cardsDef = async { api.getCreditCards() }
                    val debtsDef = async { api.getDebts() }
                    val goalsDef = async { api.getSavingsGoals() }
                    val rulesDef = async { runCatching { api.getRules() }.getOrDefault(emptyList()) }
                    val budgetsDef = async { runCatching { api.getBudgets() }.getOrDefault(emptyList()) }
                    val bufferDef = async { runCatching { api.getForecastBuffer() }.getOrNull() }
                    val payDef = async { runCatching { api.getPaySettings() }.getOrNull() }
                    val interestDef = async { runCatching { api.getDebtInterest() }.getOrNull() }

                    val dashboard = dashboardDef.await()
                    val ledger = ledgerDef.await()
                    val trash = trashDef.await()
                    val cards = cardsDef.await().map { it.toDomain() }
                    val debts = debtsDef.await().map { it.toDomain() }
                    val goals = goalsDef.await().map { it.toDomain() }
                    val rules = rulesDef.await().map { it.toDomain() }
                    val budgets = budgetsDef.await().map { CategoryBudget(it.category, it.monthlyLimit) }
                    val buffer = bufferDef.await()?.buffer ?: 200.0
                    val expectedPay = payDef.await()?.expectedPay
                    val debtInterest = interestDef.await()?.enabled ?: true

                    val activeTx = ledger.rows.map { it.toDomain(isTrashed = false) }
                    val trashedTx = trash.map { it.toDomain(isTrashed = true) }

                    val checkingBal = dashboard.checkingAccount?.currentBalance
                        ?: dashboard.balancesSummary?.checking
                        ?: 0.0

                    FinTrackSnapshot(
                        transactions = activeTx + trashedTx,
                        creditCards = cards,
                        debts = debts,
                        savingsGoals = goals,
                        budgets = budgets,
                        rules = rules,
                        settings = FinTrackSettings(
                            checkingBalance = checkingBal,
                            forecastBuffer = buffer,
                            expectedPayAmount = expectedPay?.amount,
                            expectedPayCadence = Recurrence.fromKey(expectedPay?.cadence ?: "bi-weekly"),
                            expectedPayNextDate = expectedPay?.nextDate,
                            debtInterestEnabled = debtInterest,
                            budgetWarningThresholdPercent = existingSettings.budgetWarningThresholdPercent,
                            budgetNotificationsEnabled = existingSettings.budgetNotificationsEnabled,
                            billRemindersEnabled = existingSettings.billRemindersEnabled,
                            billReminderLeadDays = existingSettings.billReminderLeadDays,
                            recentQuickAdds = existingSettings.recentQuickAdds,
                            allocationRules = existingSettings.allocationRules,
                            autoAllocateIncomeEnabled = existingSettings.autoAllocateIncomeEnabled,
                            investmentAccounts = existingSettings.investmentAccounts,
                            netWorthHistory = existingSettings.netWorthHistory,
                            paychequeRolloverEnabled = existingSettings.paychequeRolloverEnabled,
                            paychequeNeedsPercent = existingSettings.paychequeNeedsPercent,
                            paychequeWantsPercent = existingSettings.paychequeWantsPercent,
                            paychequeSavingsPercent = existingSettings.paychequeSavingsPercent,
                            appTheme = existingSettings.appTheme
                        )
                    )
                }
            }
        }

    // --- Mutations ---

    suspend fun upsertTransaction(tx: Transaction, isNew: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val api = client.service()
                val recKey = tx.recurrence.toApiKey()
                val cleanNotes = tx.notes.trim().takeIf { it.isNotEmpty() }
                val cleanTags = tx.tags.takeIf { it.isNotEmpty() }

                if (isNew) {
                    if (tx.type == TransactionType.INCOME) {
                        api.createPaycheque(
                            CreatePaychequeRequest(
                                name = tx.name,
                                amount = tx.amount,
                                paymentDate = tx.date,
                                recurrence = recKey,
                                notes = cleanNotes,
                                tags = cleanTags
                            )
                        )
                    } else {
                        api.createExpense(
                            CreateExpenseRequest(
                                name = tx.name,
                                amount = tx.amount,
                                dueDate = tx.date,
                                category = tx.category,
                                isPaid = tx.isPaid,
                                creditCardId = if (tx.accountType == AccountType.CREDIT_CARD) tx.accountId else null,
                                recurrence = recKey,
                                notes = cleanNotes,
                                tags = cleanTags
                            )
                        )
                    }
                } else {
                    api.updateExpense(
                        id = tx.id,
                        request = UpdateExpenseRequest(
                            name = tx.name,
                            amount = tx.amount,
                            dueDate = tx.date,
                            category = tx.category,
                            isPaid = tx.isPaid,
                            creditCardId = if (tx.accountType == AccountType.CREDIT_CARD) tx.accountId else null,
                            recurrence = recKey,
                            notes = cleanNotes,
                            tags = cleanTags
                        )
                    )
                }
                Unit
            }
        }

    suspend fun markTransactionPaid(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            client.service().updateExpense(id, UpdateExpenseRequest(isPaid = true))
            Unit
        }
    }

    suspend fun softDeleteTransaction(tx: Transaction): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val api = client.service()
            val response = if (tx.type == TransactionType.INCOME) {
                api.deletePaycheque(tx.id)
            } else {
                api.deleteExpense(tx.id)
            }
            if (!response.isSuccessful) {
                throw retrofit2.HttpException(response)
            }
        }
    }

    suspend fun restoreTransaction(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            client.service().restoreExpenses(RestoreExpensesRequest(ids = listOf(id)))
            Unit
        }
    }

    suspend fun cancelSubscription(tx: Transaction): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val seriesKey = tx.recurringGroupId ?: tx.id
            client.service().cancelSubscription(seriesKey)
            Unit
        }
    }

    suspend fun syncCheckingBalance(targetBalance: Double): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            client.service().updateChecking(UpdateCheckingRequest(balance = targetBalance))
            Unit
        }
    }

    suspend fun upsertCreditCard(card: CreditCard, isNew: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val api = client.service()
                if (isNew) {
                    api.createCreditCard(
                        CreateCreditCardRequest(
                            name = card.name,
                            creditLimit = card.creditLimit,
                            currentBalance = card.currentBalance,
                            dueDate = card.dueDate,
                            statementDay = card.statementDay
                        )
                    )
                } else {
                    api.updateCreditCard(
                        id = card.id,
                        request = UpdateCreditCardRequest(
                            name = card.name,
                            creditLimit = card.creditLimit,
                            currentBalance = card.currentBalance,
                            dueDate = card.dueDate,
                            statementDay = card.statementDay
                        )
                    )
                }
                Unit
            }
        }

    suspend fun payCreditCard(cardId: String, amount: Double): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            client.service().payCreditCard(cardId, PaymentAmountRequest(amount))
            Unit
        }
    }

    suspend fun reconcileAccount(accountId: String, targetBalance: Double): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                client.service().reconcileAccount(
                    id = accountId,
                    request = ReconcileAccountRequest(actualBalance = targetBalance)
                )
                Unit
            }
        }

    suspend fun deleteCreditCard(cardId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = client.service().deleteCreditCard(cardId)
            if (!resp.isSuccessful) throw retrofit2.HttpException(resp)
        }
    }

    suspend fun upsertDebt(debt: Debt, isNew: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val api = client.service()
            val freqKey = debt.paymentFrequency.toApiKey().takeIf { it != "none" } ?: "monthly"
            if (isNew) {
                api.createDebt(
                    CreateDebtRequest(
                        name = debt.name,
                        totalAmount = debt.totalAmount,
                        monthlyPayment = debt.monthlyPayment.takeIf { it > 0.0 },
                        autoPay = debt.autoPay,
                        paymentFrequency = freqKey,
                        interestRate = debt.interestRate
                    )
                )
            } else {
                api.updateDebt(
                    id = debt.id,
                    request = UpdateDebtRequest(
                        name = debt.name,
                        totalAmount = debt.totalAmount,
                        totalRemaining = debt.totalRemaining,
                        monthlyPayment = debt.monthlyPayment,
                        autoPay = debt.autoPay,
                        paymentFrequency = freqKey,
                        interestRate = debt.interestRate
                    )
                )
            }
            Unit
        }
    }

    suspend fun payDebt(debtId: String, amount: Double): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            client.service().payDebt(debtId, PaymentAmountRequest(amount))
            Unit
        }
    }

    suspend fun deleteDebt(debtId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = client.service().deleteDebt(debtId)
            if (!resp.isSuccessful) throw retrofit2.HttpException(resp)
        }
    }

    suspend fun toggleDebtInterest(enabled: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            client.service().setDebtInterest(DebtInterestSettingDto(enabled))
            Unit
        }
    }

    suspend fun upsertSavingsGoal(goal: SavingsGoal, isNew: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val api = client.service()
                if (isNew) {
                    api.createSavingsGoal(
                        CreateSavingsGoalRequest(
                            name = goal.name,
                            targetAmount = goal.targetAmount,
                            currentAmount = goal.currentAmount,
                            targetDate = goal.targetDate,
                            registeredType = goal.registeredType?.name,
                            contributionRoom = goal.contributionRoom
                        )
                    )
                } else {
                    api.updateSavingsGoal(
                        id = goal.id,
                        request = UpdateSavingsGoalRequest(
                            name = goal.name,
                            targetAmount = goal.targetAmount,
                            currentAmount = goal.currentAmount,
                            targetDate = goal.targetDate,
                            registeredType = goal.registeredType?.name,
                            contributionRoom = goal.contributionRoom
                        )
                    )
                }
                Unit
            }
        }

    suspend fun contributeToGoal(goalId: String, amount: Double): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                client.service().contributeToSavingsGoal(goalId, PaymentAmountRequest(amount))
                Unit
            }
        }

    suspend fun deleteSavingsGoal(goalId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = client.service().deleteSavingsGoal(goalId)
            if (!resp.isSuccessful) throw retrofit2.HttpException(resp)
        }
    }

    suspend fun saveBudget(category: String, limit: Double): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                client.service().setBudget(category, SetBudgetRequest(monthlyLimit = limit))
                Unit
            }
        }

    suspend fun deleteBudget(category: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = client.service().deleteBudget(category)
            if (!resp.isSuccessful) throw retrofit2.HttpException(resp)
        }
    }

    suspend fun upsertRule(
        rule: CategoryRule,
        creditCards: List<CreditCard>,
        isNew: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val api = client.service()
            val matchedCardId = rule.accountName?.let { name ->
                creditCards.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id
            }
            val body = CreateRuleRequest(
                match = rule.matchText,
                category = rule.category,
                accountId = matchedCardId
            )
            if (isNew) {
                api.createRule(body)
            } else {
                api.updateRule(rule.id, body)
            }
            Unit
        }
    }

    suspend fun deleteRule(ruleId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val resp = client.service().deleteRule(ruleId)
            if (!resp.isSuccessful) throw retrofit2.HttpException(resp)
        }
    }

    suspend fun updateForecastBuffer(buffer: Double): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            client.service().setForecastBuffer(SetForecastBufferRequest(buffer))
            Unit
        }
    }

    suspend fun updateExpectedPay(
        amount: Double?,
        cadence: Recurrence,
        nextDate: String?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val api = client.service()
            if (amount == null || nextDate.isNullOrBlank()) {
                val resp = api.clearExpectedPay()
                if (!resp.isSuccessful && resp.code() != 404) throw retrofit2.HttpException(resp)
            } else {
                val cadenceKey = when (cadence) {
                    Recurrence.WEEKLY -> "weekly"
                    Recurrence.MONTHLY -> "monthly"
                    else -> "bi-weekly"
                }
                api.setExpectedPay(
                    SetExpectedPayRequest(
                        nextDate = nextDate,
                        cadence = cadenceKey,
                        amount = amount
                    )
                )
            }
            Unit
        }
    }

    // --- Backend Gemini AI ---

    suspend fun categorizeExpense(name: String): Result<CategorizeExpenseResponse> =
        withContext(Dispatchers.IO) {
            runCatching { client.service().categorizeExpense(CategorizeExpenseRequest(name)) }
        }

    suspend fun askAdvisor(
        message: String,
        history: List<AdvisorMessage>
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dtoHistory = history.takeLast(8).map {
                ChatMessageDto(role = if (it.isUser) "user" else "model", text = it.text)
            }
            val resp = client.service().chatAdvisor(
                ChatAdvisorRequest(message = message, history = dtoHistory)
            )
            resp.reply.ifBlank { "No response returned by advisor." }
        }
    }

    suspend fun fetchFinancialAdvice(force: Boolean = false): Result<FinancialAdviceCardData> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = client.service().getFinancialAdvice(FinancialAdviceRequest(force = force))
                parseAdviceElement(raw)
            }
        }

    // --- Mappers ---

    private fun parseAdviceElement(element: JsonElement): FinancialAdviceCardData {
        val obj = element as? JsonObject ?: return FinancialAdviceCardData(
            headline = element.toString(),
            bullets = emptyList()
        )
        val headline = (obj["headline"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["summary"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["overview"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["advice"] as? JsonPrimitive)?.contentOrNull
            ?: "Monthly Financial Insights"

        val bullets = mutableListOf<String>()
        val listKeys = listOf("tips", "recommendations", "insights", "actionItems", "actions", "bullets")
        for (key in listKeys) {
            val arr = obj[key] as? JsonArray ?: continue
            arr.forEach { item ->
                when (item) {
                    is JsonPrimitive -> item.contentOrNull?.takeIf { it.isNotBlank() }?.let { bullets.add(it) }
                    is JsonObject -> {
                        val title = (item["title"] as? JsonPrimitive)?.contentOrNull
                            ?: (item["label"] as? JsonPrimitive)?.contentOrNull
                        val detail = (item["detail"] as? JsonPrimitive)?.contentOrNull
                            ?: (item["description"] as? JsonPrimitive)?.contentOrNull
                            ?: (item["action"] as? JsonPrimitive)?.contentOrNull
                            ?: (item["text"] as? JsonPrimitive)?.contentOrNull
                        val combined = listOfNotNull(title, detail)
                            .filter { it.isNotBlank() }
                            .joinToString(": ")
                        if (combined.isNotBlank()) bullets.add(combined)
                    }
                    else -> Unit
                }
            }
            if (bullets.isNotEmpty()) break
        }
        return FinancialAdviceCardData(headline = headline, bullets = bullets.take(5))
    }

    private fun LedgerRowDto.toDomain(isTrashed: Boolean): Transaction {
        val txType = when (type.lowercase()) {
            "income" -> TransactionType.INCOME
            "transfer" -> TransactionType.TRANSFER
            else -> TransactionType.EXPENSE
        }
        val acctType = when {
            creditCardId != null || fromAccountType.equals("CREDIT_CARD", ignoreCase = true) -> AccountType.CREDIT_CARD
            fromAccountType.equals("DEBT", ignoreCase = true) -> AccountType.DEBT
            fromAccountType.equals("SAVINGS_GOAL", ignoreCase = true) -> AccountType.SAVINGS_GOAL
            else -> AccountType.CHECKING
        }
        val acctId = creditCardId ?: fromAccountId ?: "checking"
        val acctName = fromAccount ?: if (acctType == AccountType.CHECKING) "Primary Checking" else "Account"
        val deletedMillis = if (isTrashed) {
            deletedAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                ?: System.currentTimeMillis()
        } else null

        return Transaction(
            id = id,
            name = name,
            amount = amount,
            type = txType,
            category = category.ifBlank { "Other" },
            date = date,
            accountId = acctId,
            accountName = acctName,
            accountType = acctType,
            toAccountId = targetAccountId,
            toAccountName = toAccount,
            isPaid = isPaid,
            recurrence = Recurrence.fromKey(recurrence),
            recurringGroupId = recurringGroupId,
            notes = notes.orEmpty(),
            tags = tags.orEmpty(),
            deletedAt = deletedMillis
        )
    }

    private fun CreditCardDto.toDomain(): CreditCard = CreditCard(
        id = id,
        name = name,
        currentBalance = if (currentBalance != 0.0) currentBalance else initialBalance,
        creditLimit = creditLimit,
        dueDate = dueDate,
        statementDay = statementDay,
        apr = interestRate ?: 19.99
    )

    private fun DebtDto.toDomain(): Debt = Debt(
        id = id,
        name = name,
        totalAmount = if (totalAmount > 0.0) totalAmount else totalRemaining,
        totalRemaining = totalRemaining,
        monthlyPayment = monthlyPayment ?: 0.0,
        paymentFrequency = Recurrence.fromKey(paymentFrequency),
        interestRate = interestRate,
        autoPay = autoPay,
        isActive = isActive && !isArchived && !isPaidDown && totalRemaining > 0.0
    )

    private fun SavingsGoalDto.toDomain(): SavingsGoal = SavingsGoal(
        id = id,
        name = name,
        currentAmount = if (currentAmount != 0.0) currentAmount else initialBalance,
        targetAmount = when {
            goalAmount > 0.0 -> goalAmount
            (targetAmount ?: 0.0) > 0.0 -> targetAmount!!
            else -> 0.0
        },
        targetDate = targetDate ?: dueDate,
        registeredType = registeredType?.uppercase()?.let { raw ->
            RegisteredAccountType.entries.firstOrNull { it.name == raw }
        },
        contributionRoom = contributionRoom,
        contributedLast90Days = contributedLast90Days
    )

    private fun RuleDto.toDomain(): CategoryRule = CategoryRule(
        id = id,
        matchText = match,
        category = category ?: "Other",
        accountName = accountName
    )

    private fun Recurrence.toApiKey(): String = when (this) {
        Recurrence.NONE -> "none"
        Recurrence.WEEKLY -> "weekly"
        Recurrence.BI_WEEKLY -> "bi-weekly"
        Recurrence.MONTHLY -> "monthly"
        Recurrence.YEARLY -> "yearly"
    }
}
