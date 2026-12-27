package com.example.data.remote

import com.example.data.model.AccountType
import com.example.data.model.CardScheduledPayment
import com.example.data.model.CategoryBudget
import com.example.data.model.CategoryRule
import com.example.data.model.CreditCard
import com.example.data.model.CreditCardFundBill
import com.example.data.model.CreditCardStatementInfo
import com.example.data.model.Debt
import com.example.data.model.FinTrackSettings
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.Recurrence
import com.example.data.model.RegisteredAccountType
import com.example.data.model.SavingsGoal
import com.example.data.model.SinkingFundInfo
import com.example.data.model.SinkingFundLinkedBill
import com.example.data.model.SinkingFundMonthlyTransfer
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.domain.FormatUtils
import com.example.domain.OverviewMonthServerSummary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.IOException
import java.time.Instant
import java.time.YearMonth
import java.util.UUID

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
class FinTrackBackendSync internal constructor(
    private val authStoreOrNull: SecureAuthStore?,
    private val clientOrNull: FinTrackRemoteClient?,
    private val apiProvider: () -> FinTrackApiService,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    constructor(
        authStore: SecureAuthStore,
        client: FinTrackRemoteClient
    ) : this(
        authStoreOrNull = authStore,
        clientOrNull = client,
        apiProvider = { client.service() },
        ioDispatcher = Dispatchers.IO
    )

    val authStore: SecureAuthStore
        get() = requireNotNull(authStoreOrNull) { "SecureAuthStore is not configured" }

    fun isAuthenticated(): Boolean = !authStore.getToken().isNullOrBlank()

    fun isOfflineModeSelected(): Boolean = authStore.isOfflineModeSelected()

    fun setOfflineMode(enabled: Boolean) {
        authStore.setOfflineModeSelected(enabled)
    }

    fun getBaseUrl(): String = authStore.getBaseUrl()

    fun updateBaseUrl(rawUrl: String): String? = authStore.saveBaseUrl(rawUrl)

    fun resetBaseUrl(): String = authStore.resetBaseUrl()

    private val errorJson = kotlinx.serialization.json.Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun formatError(throwable: Throwable): String {
        clientOrNull?.let { return it.formatError(throwable) }
        if (throwable is retrofit2.HttpException) {
            val rawBody = runCatching { throwable.response()?.errorBody()?.string() }.getOrNull()
            val parsed = rawBody?.let {
                runCatching { errorJson.decodeFromString<ApiErrorResponse>(it) }.getOrNull()
            }
            val serverMsg = parsed?.bestMessage()
            if (serverMsg != null) return serverMsg
        }
        return throwable.localizedMessage.orEmpty()
    }

    fun isNoConnectionError(throwable: Throwable): Boolean {
        var cur: Throwable? = throwable
        while (cur != null) {
            if (cur is retrofit2.HttpException) return false
            if (cur is IOException) return true
            cur = cur.cause
        }
        return false
    }

    suspend fun testHealth(): Result<HealthResponse> = withContext(ioDispatcher) {
        runSuspendCatching { apiProvider().getHealth() }
    }

    suspend fun login(password: String): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            val response = apiProvider().login(LoginRequest(password = password))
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

    suspend fun signOutAllDevices(): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().signOutAll()
            authStore.clearToken()
            authStore.setOfflineModeSelected(false)
        }
    }

    suspend fun fetchFullSnapshot(
        currentSnapshot: FinTrackSnapshot,
        currentMonth: YearMonth = FormatUtils.torontoYearMonth()
    ): Result<FinTrackSnapshot> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                val existingSettings = currentSnapshot.settings
                val api = apiProvider()
                val requestedMonthKey = currentMonth.toString()
                coroutineScope {
                    val dashboardDef = async {
                        api.getDashboard(
                            year = currentMonth.year,
                            month = currentMonth.monthValue
                        )
                    }
                    val ledgerDef = async { api.getLedger(from = "2020-01-01") }
                    val trashDef = async { runSuspendCatching { api.getTrash() }.getOrNull() }
                    val cardsDef = async { api.getCreditCards() }
                    val debtsDef = async { api.getDebts() }
                    val goalsDef = async { api.getSavingsGoals() }
                    val rulesDef = async { runSuspendCatching { api.getRules() }.getOrNull() }
                    val budgetsDef = async { runSuspendCatching { api.getBudgets() }.getOrNull() }
                    val bufferDef = async { runSuspendCatching { api.getForecastBuffer() }.getOrNull() }
                    val payDef = async { runSuspendCatching { api.getPaySettings() }.getOrNull() }
                    val interestDef = async { runSuspendCatching { api.getDebtInterest() }.getOrNull() }

                    val dashboard = dashboardDef.await()
                    val ledger = ledgerDef.await()
                    val trashResult = trashDef.await()
                    val cards = cardsDef.await().map { it.toDomain() }
                    val debts = debtsDef.await().map { it.toDomain() }
                    val goals = goalsDef.await().map { it.toDomain() }
                    val rules = rulesDef.await()?.map { it.toDomain() } ?: currentSnapshot.rules
                    val budgets = budgetsDef.await()?.map { CategoryBudget(it.category, it.monthlyLimit) }
                        ?: currentSnapshot.budgets
                    val buffer = bufferDef.await()?.buffer ?: existingSettings.forecastBuffer
                    val payResponse = payDef.await()
                    val expectedPayAmount = if (payResponse != null) {
                        payResponse.expectedPay?.amount
                    } else {
                        existingSettings.expectedPayAmount
                    }
                    val expectedPayCadence = if (payResponse != null) {
                        Recurrence.fromKey(payResponse.expectedPay?.cadence ?: "bi-weekly")
                    } else {
                        existingSettings.expectedPayCadence
                    }
                    val expectedPayNextDate = if (payResponse != null) {
                        payResponse.expectedPay?.nextDate
                    } else {
                        existingSettings.expectedPayNextDate
                    }
                    val debtInterest = interestDef.await()?.enabled ?: existingSettings.debtInterestEnabled

                    val activeTx = ledger.rows.map { it.toDomain(isTrashed = false) }
                    val trashedTx = trashResult?.map { it.toDomain(isTrashed = true) }
                        ?: currentSnapshot.transactions.filter { it.deletedAt != null }

                    val hasChecking = dashboard.checkingAccount != null || dashboard.balancesSummary != null
                    val checkingBal = dashboard.checkingAccount?.currentBalance
                        ?: dashboard.balancesSummary?.checking
                        ?: 0.0
                    val dashboardNetBalance = FinTrackParityParsers.computeDashboardNetBalance(
                        dashboard.monthlySummary
                    )
                    val savedMatchesRequestedMonth =
                        currentSnapshot.dashboardMonthSummaryMonth != null &&
                            currentSnapshot.dashboardMonthSummaryMonth == requestedMonthKey
                    val parsedMonthIncome = FinTrackParityParsers.parseDashboardMonthIncome(
                        dashboard.monthlySummary
                    )
                    val parsedMonthSpending = FinTrackParityParsers.parseDashboardMonthSpending(
                        dashboard.monthlySummary
                    )
                    val dashboardMonthIncome = parsedMonthIncome
                        ?: if (savedMatchesRequestedMonth) currentSnapshot.dashboardMonthIncome else null
                    val dashboardMonthSpending = parsedMonthSpending
                        ?: if (savedMatchesRequestedMonth) currentSnapshot.dashboardMonthSpending else null
                    val dashboardMonthSummaryMonth = if (
                        dashboardMonthIncome != null || dashboardMonthSpending != null
                    ) {
                        requestedMonthKey
                    } else {
                        null
                    }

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
                            expectedPayAmount = expectedPayAmount,
                            expectedPayCadence = expectedPayCadence,
                            expectedPayNextDate = expectedPayNextDate,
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
                        ),
                        dashboardNetBalance = dashboardNetBalance,
                        dashboardMonthIncome = dashboardMonthIncome,
                        dashboardMonthSpending = dashboardMonthSpending,
                        dashboardMonthSummaryMonth = dashboardMonthSummaryMonth,
                        hasDashboardChecking = hasChecking
                    )
                }
            }
        }

    suspend fun fetchMonthlyDashboardSummary(
        month: YearMonth
    ): Result<OverviewMonthServerSummary> = withContext(ioDispatcher) {
        runSuspendCatching {
            val dashboard = apiProvider().getDashboard(
                year = month.year,
                month = month.monthValue
            )
            val summary = dashboard.monthlySummary
            val income = FinTrackParityParsers.parseDashboardMonthIncome(summary)
            val expenses = FinTrackParityParsers.parseDashboardMonthSpending(summary)
            val netFlow = summary?.netFlow?.takeIf { it.isFinite() }
            val netBalance = FinTrackParityParsers.computeDashboardNetBalance(summary)
            OverviewMonthServerSummary(
                month = month,
                income = income,
                expenses = expenses,
                netFlow = netFlow,
                netBalance = netBalance
            )
        }
    }

    // --- Mutations ---

    fun buildCreatePaychequeRequest(
        tx: Transaction,
        clientRef: String
    ): CreatePaychequeRequest {
        val recKey = tx.recurrence.toApiKey()
        val cleanNotes = tx.notes.trim().takeIf { it.isNotEmpty() }
        val cleanTags = tx.tags.takeIf { it.isNotEmpty() }
        return CreatePaychequeRequest(
            name = tx.name,
            amount = tx.amount,
            paymentDate = tx.date,
            recurrence = recKey,
            notes = cleanNotes,
            tags = cleanTags,
            clientRef = clientRef
        )
    }

    fun buildCreateExpenseRequest(
        tx: Transaction,
        clientRef: String,
        applyToBalance: Boolean? = null
    ): CreateExpenseRequest {
        val recKey = tx.recurrence.toApiKey()
        val cleanNotes = tx.notes.trim().takeIf { it.isNotEmpty() }
        val cleanTags = tx.tags.takeIf { it.isNotEmpty() }
        val hasTarget = !tx.toAccountId.isNullOrBlank()
        val taxExclusive = tx.isTaxExclusive == true
        val sendAmount = if (taxExclusive) (tx.baseAmount ?: tx.amount) else tx.amount
        val sendTaxExclusive = if (taxExclusive) true else null
        val sendTaxRate = if (taxExclusive) tx.taxRate else null
        val sendBaseAmount = if (taxExclusive) (tx.baseAmount ?: tx.amount) else null
        return CreateExpenseRequest(
            name = tx.name,
            amount = sendAmount,
            dueDate = tx.date,
            category = tx.category,
            isPaid = tx.isPaid,
            creditCardId = if (!hasTarget && tx.accountType == AccountType.CREDIT_CARD) tx.accountId else null,
            targetAccountId = tx.toAccountId?.takeIf { it.isNotBlank() },
            applyToBalance = applyToBalance,
            isTaxExclusive = sendTaxExclusive,
            taxRate = sendTaxRate,
            baseAmount = sendBaseAmount,
            recurrence = recKey,
            recurringGroupId = tx.recurringGroupId?.takeIf { it.isNotBlank() },
            notes = cleanNotes,
            tags = cleanTags,
            clientRef = clientRef
        )
    }

    fun buildUpdateExpenseRequest(
        tx: Transaction,
        clearTargetAccount: Boolean = false,
        clearCreditCard: Boolean = false
    ): UpdateExpenseRequest {
        val recKey = tx.recurrence.toApiKey()
        val cleanNotes = tx.notes.trim().takeIf { it.isNotEmpty() }
        val cleanTags = tx.tags.takeIf { it.isNotEmpty() }
        val hasTarget = !tx.toAccountId.isNullOrBlank()
        val taxExclusive = tx.isTaxExclusive == true
        val sendAmount = if (taxExclusive) (tx.baseAmount ?: tx.amount) else tx.amount
        val sendTaxExclusive = when {
            taxExclusive -> true
            tx.isTaxExclusive == false -> false
            else -> null
        }
        val sendTaxRate = if (taxExclusive) tx.taxRate else null
        val sendBaseAmount = if (taxExclusive) (tx.baseAmount ?: tx.amount) else null
        val isIncome = tx.type == TransactionType.INCOME
        val cardId = if (!hasTarget && tx.accountType == AccountType.CREDIT_CARD) tx.accountId else null
        return UpdateExpenseRequest(
            name = tx.name,
            amount = if (isIncome) tx.amount else sendAmount,
            dueDate = if (isIncome) null else tx.date,
            paymentDate = if (isIncome) tx.date else null,
            category = tx.category,
            isPaid = tx.isPaid,
            creditCardId = cardId,
            targetAccountId = tx.toAccountId?.takeIf { it.isNotBlank() },
            isTaxExclusive = if (isIncome) null else sendTaxExclusive,
            taxRate = if (isIncome) null else sendTaxRate,
            baseAmount = if (isIncome) null else sendBaseAmount,
            recurrence = recKey,
            notes = cleanNotes,
            tags = cleanTags,
            clearTargetAccount = clearTargetAccount && !hasTarget,
            clearCreditCard = (clearCreditCard || hasTarget) && cardId == null
        )
    }

    suspend fun upsertTransaction(
        tx: Transaction,
        isNew: Boolean,
        applyToBalance: Boolean? = null,
        clearTargetAccount: Boolean = false,
        clearCreditCard: Boolean = false,
        clientRef: String? = null
    ): Result<Unit> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                val api = apiProvider()
                if (isNew) {
                    val effectiveRef = clientRef?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
                    if (tx.type == TransactionType.INCOME) {
                        api.createPaycheque(buildCreatePaychequeRequest(tx, effectiveRef))
                    } else {
                        api.createExpense(buildCreateExpenseRequest(tx, effectiveRef, applyToBalance))
                    }
                } else {
                    api.updateExpense(
                        id = tx.id,
                        request = buildUpdateExpenseRequest(tx, clearTargetAccount, clearCreditCard)
                    )
                }
                Unit
            }
        }

    suspend fun sendQueuedExpense(request: CreateExpenseRequest): Result<Unit> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                apiProvider().createExpense(request)
                Unit
            }
        }

    suspend fun sendQueuedIncome(request: CreatePaychequeRequest): Result<Unit> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                apiProvider().createPaycheque(request)
                Unit
            }
        }

    suspend fun dryRunUpdateTransaction(
        tx: Transaction,
        clearTargetAccount: Boolean = false,
        clearCreditCard: Boolean = false
    ): Result<EditSeriesDryRunResult> = withContext(ioDispatcher) {
        runSuspendCatching {
            val raw = apiProvider().updateExpense(
                id = tx.id,
                request = buildUpdateExpenseRequest(tx, clearTargetAccount, clearCreditCard),
                dryRun = 1
            )
            FinTrackParityParsers.parseEditSeriesDryRun(raw)
        }
    }

    suspend fun updateTransactionCategory(id: String, category: String): Result<Unit> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                apiProvider().updateExpense(id, UpdateExpenseRequest(category = category))
                Unit
            }
        }

    suspend fun fetchPayees(): Result<List<String>> = withContext(ioDispatcher) {
        runSuspendCatching {
            FinTrackParityParsers.parsePayees(apiProvider().getPayees())
        }
    }

    suspend fun fetchReviewRows(): Result<List<Transaction>> = withContext(ioDispatcher) {
        runSuspendCatching {
            val response = apiProvider().getLedger(from = "2020-01-01", needsReview = true)
            response.rows
                .filter { it.needsReview }
                .map { it.toDomain(isTrashed = false) }
        }
    }

    suspend fun confirmReviewRows(ids: List<String>): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            if (ids.isEmpty()) return@runSuspendCatching
            apiProvider().confirmReviewRows(ConfirmReviewRequest(ids = ids))
            Unit
        }
    }

    suspend fun markTransactionPaid(
        tx: Transaction,
        payFromGoalId: String? = null
    ): Result<MarkPaidSinkingFundResult> = withContext(ioDispatcher) {
        runSuspendCatching {
            val response = apiProvider().updateExpense(
                id = tx.id,
                request = UpdateExpenseRequest(
                    isPaid = true,
                    payFromGoalId = payFromGoalId?.takeIf { it.isNotBlank() }
                )
            )
            FinTrackParityParsers.parseMarkPaidSinkingFund(response)
        }
    }

    suspend fun softDeleteTransaction(tx: Transaction): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            val response = apiProvider().deleteExpense(tx.id)
            if (!response.isSuccessful) {
                throw retrofit2.HttpException(response)
            }
        }
    }

    suspend fun fetchServerForecast(
        days: Int = 60,
        fallbackBuffer: Double = 200.0,
        fallbackBalance: Double = 0.0
    ): Result<com.example.domain.CashForecast> = withContext(ioDispatcher) {
        runSuspendCatching {
            val dto = apiProvider().getForecast(days = days)
            FinTrackParityParsers.parseServerForecast(
                dto = dto,
                fallbackBuffer = fallbackBuffer,
                fallbackBalance = fallbackBalance
            )
        }
    }

    suspend fun restoreTransaction(tx: Transaction): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().restoreExpenses(RestoreExpensesRequest(ids = listOf(tx.id)))
            Unit
        }
    }

    suspend fun restoreTransactions(ids: List<String>): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            if (ids.isEmpty()) return@runSuspendCatching
            apiProvider().restoreExpenses(RestoreExpensesRequest(ids = ids))
            Unit
        }
    }

    suspend fun bulkDeleteTransactions(ids: List<String>): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            if (ids.isEmpty()) return@runSuspendCatching
            apiProvider().bulkDeleteExpenses(BulkDeleteExpensesRequest(ids = ids))
            Unit
        }
    }

    suspend fun previewEndRecurringSeries(
        recurringGroupId: String,
        fallbackTitle: String
    ): Result<EndRecurringPreview> = withContext(ioDispatcher) {
        runSuspendCatching {
            val raw = apiProvider().endRecurringSeries(
                recurringGroupId = recurringGroupId,
                request = JsonObject(mapOf("dryRun" to JsonPrimitive(true)))
            )
            FinTrackParityParsers.parseEndRecurringPreview(
                recurringGroupId = recurringGroupId,
                fallbackTitle = fallbackTitle,
                element = raw
            )
        }
    }

    suspend fun endRecurringSeries(recurringGroupId: String): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().endRecurringSeries(
                recurringGroupId = recurringGroupId,
                request = JsonObject(emptyMap())
            )
            Unit
        }
    }

    suspend fun fetchAccountDeleteImpact(
        accountId: String,
        fallbackName: String,
        fallbackBalance: Double?
    ): Result<AccountDeleteImpact> = withContext(ioDispatcher) {
        runSuspendCatching {
            val raw = apiProvider().getAccountDeleteImpact(accountId)
            FinTrackParityParsers.parseAccountDeleteImpact(
                accountId = accountId,
                fallbackName = fallbackName,
                fallbackBalance = fallbackBalance,
                element = raw
            )
        }
    }

    suspend fun accountFinalPayment(accountId: String): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().accountFinalPayment(accountId, JsonObject(emptyMap()))
            Unit
        }
    }

    suspend fun accountAdjustToZero(accountId: String, reason: String): Result<Unit> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                apiProvider().accountAdjustToZero(accountId, AdjustToZeroRequest(reason = reason))
                Unit
            }
        }

    suspend fun fetchServerSubscriptions(): Result<List<Transaction>> = withContext(ioDispatcher) {
        runSuspendCatching {
            val raw = apiProvider().getSubscriptions()
            FinTrackParityParsers.parseServerSubscriptions(raw)
        }
    }

    suspend fun cancelSubscriptionById(id: String): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().cancelSubscription(id)
            Unit
        }
    }

    suspend fun cancelSubscription(tx: Transaction): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            val seriesKey = tx.recurringGroupId ?: tx.id
            apiProvider().cancelSubscription(seriesKey)
            Unit
        }
    }

    suspend fun fetchSubscriptionSuggestions(): Result<List<SubscriptionSuggestion>> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                val raw = apiProvider().getSubscriptionSuggestions()
                FinTrackParityParsers.parseSubscriptionSuggestions(raw)
            }
        }

    suspend fun acceptSubscriptionSuggestion(id: String): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().acceptSubscriptionSuggestion(id, JsonObject(emptyMap()))
            Unit
        }
    }

    suspend fun dismissSubscriptionSuggestion(id: String): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().dismissSubscriptionSuggestion(id, JsonObject(emptyMap()))
            Unit
        }
    }

    suspend fun fetchServerNetWorthHistory(months: Int = 12): Result<List<com.example.data.model.NetWorthSnapshotPoint>> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                val raw = apiProvider().getNetWorthHistory(months = months)
                FinTrackParityParsers.parseServerNetWorthHistory(raw)
            }
        }

    suspend fun fetchMonthCloseReport(month: String): Result<MonthCloseReportData> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                val raw = apiProvider().getMonthCloseReport(month = month)
                FinTrackParityParsers.parseMonthCloseReport(month = month, element = raw)
            }
        }

    suspend fun fetchMonthCloseCommentary(month: String): Result<String> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                val raw = apiProvider().getMonthCloseCommentary(month = month)
                FinTrackParityParsers.parseMonthCloseCommentary(raw)
            }
        }

    suspend fun exportExpensesCsv(filters: Map<String, String>): Result<ByteArray> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                val resp = apiProvider().exportExpensesCsv(filters)
                if (!resp.isSuccessful) {
                    throw retrofit2.HttpException(resp)
                }
                resp.body()?.bytes() ?: ByteArray(0)
            }
        }

    suspend fun fetchForecastEstimateIncome(): Result<Boolean> = withContext(ioDispatcher) {
        runSuspendCatching { apiProvider().getForecastEstimateIncome().enabled }
    }

    suspend fun setForecastEstimateIncome(enabled: Boolean): Result<Boolean> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().setForecastEstimateIncome(ForecastEstimateIncomeDto(enabled)).enabled
        }
    }

    suspend fun fetchAiUsage(): Result<AiUsageStatus> = withContext(ioDispatcher) {
        runSuspendCatching {
            FinTrackParityParsers.parseAiUsage(apiProvider().getAiUsage())
        }
    }

    suspend fun setAiDailyCap(cap: Int): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().setAiDailyCap(SetAiDailyCapRequest(cap = cap))
            Unit
        }
    }

    suspend fun fetchPaySettingsInfo(): Result<PaySettingsInfo> = withContext(ioDispatcher) {
        runSuspendCatching {
            FinTrackParityParsers.extractPaySettingsInfo(apiProvider().getPaySettings())
        }
    }

    suspend fun setPayTitle(title: String?): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
            val body = JsonObject(
                mapOf("title" to (cleanTitle?.let { JsonPrimitive(it) } ?: JsonNull))
            )
            apiProvider().setPayTitle(body)
            Unit
        }
    }

    suspend fun syncCheckingBalance(targetBalance: Double): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().updateChecking(UpdateCheckingRequest(balance = targetBalance))
            Unit
        }
    }

    suspend fun upsertCreditCard(card: CreditCard, isNew: Boolean): Result<Unit> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                val api = apiProvider()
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

    suspend fun payCreditCard(
        cardId: String,
        amount: Double,
        fundBills: List<PayCardFundBillSelection>? = null
    ): Result<PayCardFundsResult> = withContext(ioDispatcher) {
        runSuspendCatching {
            val response = apiProvider().payCreditCard(
                id = cardId,
                request = PayCreditCardRequest(
                    amount = amount,
                    fundBills = fundBills?.takeIf { it.isNotEmpty() }
                )
            )
            FinTrackParityParsers.parsePayCardFunds(response)
        }
    }

    suspend fun adjustScheduledCardPayment(
        cardId: String,
        transactionId: String,
        payMode: String
    ): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().adjustScheduledCardPayment(
                id = cardId,
                request = ScheduledCardPaymentRequest(
                    transactionId = transactionId,
                    pay = payMode
                )
            )
            Unit
        }
    }

    suspend fun reconcileAccount(accountId: String, targetBalance: Double): Result<Unit> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                apiProvider().reconcileAccount(
                    id = accountId,
                    request = ReconcileAccountRequest(actualBalance = targetBalance)
                )
                Unit
            }
        }

    suspend fun deleteCreditCard(cardId: String): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            val resp = apiProvider().deleteCreditCard(cardId)
            if (!resp.isSuccessful) throw retrofit2.HttpException(resp)
        }
    }

    suspend fun upsertDebt(debt: Debt, isNew: Boolean): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            val api = apiProvider()
            val freqKey = debt.paymentFrequency.toApiKey().takeIf { it != "none" } ?: "monthly"
            val dueDate = if (debt.autoPay) debt.nextDueDate?.takeIf { it.isNotBlank() } else null
            if (isNew) {
                api.createDebt(
                    CreateDebtRequest(
                        name = debt.name,
                        totalAmount = debt.totalAmount,
                        monthlyPayment = debt.monthlyPayment.takeIf { it > 0.0 },
                        autoPay = debt.autoPay,
                        nextDueDate = dueDate,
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
                        nextDueDate = dueDate,
                        paymentFrequency = freqKey,
                        interestRate = debt.interestRate,
                        clearNextDueDate = !debt.autoPay
                    )
                )
            }
            Unit
        }
    }

    suspend fun payDebt(debtId: String, amount: Double): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().payDebt(debtId, PaymentAmountRequest(amount))
            Unit
        }
    }

    suspend fun deleteDebt(debtId: String): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            val resp = apiProvider().deleteDebt(debtId)
            if (!resp.isSuccessful) throw retrofit2.HttpException(resp)
        }
    }

    suspend fun toggleDebtInterest(enabled: Boolean): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().setDebtInterest(DebtInterestSettingDto(enabled))
            Unit
        }
    }

    suspend fun fetchLinkableBills(): Result<Pair<List<LinkableBillOption>, List<LinkableBillOption>>> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                val api = apiProvider()
                coroutineScope {
                    val subsDef = async { runSuspendCatching { api.getSubscriptions() }.getOrNull() }
                    val oneOffDef = async { runSuspendCatching { api.getOneOffBills() }.getOrDefault(emptyList()) }
                    val repeating = subsDef.await()
                        ?.let { FinTrackParityParsers.parseLinkableSubscriptions(it) }
                        .orEmpty()
                    val oneOff = FinTrackParityParsers.parseOneOffBills(oneOffDef.await())
                    repeating to oneOff
                }
            }
        }

    suspend fun setupGoalMonthlyTransfer(goalId: String): Result<Unit> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                apiProvider().setupGoalMonthlyTransfer(goalId)
                Unit
            }
        }

    suspend fun upsertSavingsGoal(
        goal: SavingsGoal,
        isNew: Boolean,
        targetAmountOverride: Double? = goal.targetAmount.takeIf { it > 0.0 },
        linkedRecurringGroupId: String? = goal.linkedRecurringGroupId,
        linkedBillId: String? = null,
        clearTargetAmount: Boolean = false,
        clearLinkedRecurringGroupId: Boolean = false
    ): Result<Unit> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                val api = apiProvider()
                val sendRoomYear = if (goal.registeredType != null) goal.roomYear else null
                val cleanGroupId = linkedRecurringGroupId?.trim()?.takeIf { it.isNotEmpty() }
                val cleanBillId = linkedBillId?.trim()?.takeIf { it.isNotEmpty() }
                if (isNew) {
                    api.createSavingsGoal(
                        CreateSavingsGoalRequest(
                            name = goal.name,
                            targetAmount = targetAmountOverride,
                            currentAmount = goal.currentAmount,
                            targetDate = goal.targetDate,
                            registeredType = goal.registeredType?.name,
                            contributionRoom = goal.contributionRoom,
                            roomYear = sendRoomYear,
                            linkedRecurringGroupId = cleanGroupId,
                            linkedBillId = cleanBillId
                        )
                    )
                } else {
                    api.updateSavingsGoal(
                        id = goal.id,
                        request = UpdateSavingsGoalRequest(
                            name = goal.name,
                            targetAmount = if (clearTargetAmount) null else targetAmountOverride,
                            currentAmount = goal.currentAmount,
                            targetDate = goal.targetDate,
                            registeredType = goal.registeredType?.name,
                            contributionRoom = goal.contributionRoom,
                            roomYear = sendRoomYear,
                            linkedRecurringGroupId = if (clearLinkedRecurringGroupId) null else cleanGroupId,
                            linkedBillId = cleanBillId,
                            clearTargetAmount = clearTargetAmount,
                            clearLinkedRecurringGroupId = clearLinkedRecurringGroupId
                        )
                    )
                }
                Unit
            }
        }

    suspend fun contributeToGoal(goalId: String, amount: Double): Result<Unit> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                apiProvider().contributeToSavingsGoal(goalId, PaymentAmountRequest(amount))
                Unit
            }
        }

    suspend fun deleteSavingsGoal(goalId: String): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            val resp = apiProvider().deleteSavingsGoal(goalId)
            if (!resp.isSuccessful) throw retrofit2.HttpException(resp)
        }
    }

    suspend fun saveBudget(category: String, limit: Double): Result<Unit> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                apiProvider().setBudget(category, SetBudgetRequest(monthlyLimit = limit))
                Unit
            }
        }

    suspend fun deleteBudget(category: String): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            val resp = apiProvider().deleteBudget(category)
            if (!resp.isSuccessful) throw retrofit2.HttpException(resp)
        }
    }

    suspend fun upsertRule(
        rule: CategoryRule,
        creditCards: List<CreditCard>,
        isNew: Boolean
    ): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            val api = apiProvider()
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

    suspend fun deleteRule(ruleId: String): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            val resp = apiProvider().deleteRule(ruleId)
            if (!resp.isSuccessful) throw retrofit2.HttpException(resp)
        }
    }

    suspend fun updateForecastBuffer(buffer: Double): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            apiProvider().setForecastBuffer(SetForecastBufferRequest(buffer))
            Unit
        }
    }

    suspend fun updateExpectedPay(
        amount: Double?,
        cadence: Recurrence,
        nextDate: String?
    ): Result<Unit> = withContext(ioDispatcher) {
        runSuspendCatching {
            val api = apiProvider()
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
        withContext(ioDispatcher) {
            runSuspendCatching { apiProvider().categorizeExpense(CategorizeExpenseRequest(name)) }
        }

    suspend fun askAdvisor(
        message: String,
        history: List<AdvisorMessage>
    ): Result<String> = withContext(ioDispatcher) {
        runSuspendCatching {
            val dtoHistory = history.takeLast(8).map {
                ChatMessageDto(role = if (it.isUser) "user" else "model", text = it.text)
            }
            val resp = apiProvider().chatAdvisor(
                ChatAdvisorRequest(message = message, history = dtoHistory)
            )
            resp.reply.ifBlank { "No response returned by advisor." }
        }
    }

    suspend fun fetchFinancialAdvice(force: Boolean = false): Result<FinancialAdviceCardData> =
        withContext(ioDispatcher) {
            runSuspendCatching {
                val raw = apiProvider().getFinancialAdvice(FinancialAdviceRequest(force = force))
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
            isTaxExclusive = isTaxExclusive,
            taxRate = taxRate,
            baseAmount = baseAmount,
            needsReview = needsReview,
            deletedAt = deletedMillis,
            clientRef = clientRef?.takeIf { it.isNotBlank() }
                ?: clientRefSnake?.takeIf { it.isNotBlank() }
        )
    }

    private fun CreditCardDto.toDomain(): CreditCard = CreditCard(
        id = id,
        name = name,
        currentBalance = if (currentBalance != 0.0) currentBalance else initialBalance,
        creditLimit = creditLimit,
        dueDate = dueDate,
        statementDay = statementDay,
        apr = interestRate ?: 19.99,
        fundBills = fundBills.orEmpty().mapNotNull { fb ->
            val bId = fb.billId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val gId = fb.goalId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            CreditCardFundBill(
                billId = bId,
                title = fb.title?.takeIf { it.isNotBlank() } ?: "Bill",
                date = fb.date?.takeIf { it.isNotBlank() },
                amount = fb.amount ?: 0.0,
                recurringGroupId = fb.recurringGroupId?.takeIf { it.isNotBlank() },
                goalId = gId,
                goalName = fb.goalName?.takeIf { it.isNotBlank() } ?: "Savings Fund",
                saved = fb.saved ?: 0.0,
                use = fb.use ?: 0.0
            )
        },
        statement = statement?.let { st ->
            val sp = st.scheduledPayment?.let { p ->
                val spId = p.id?.takeIf { it.isNotBlank() }
                    ?: p.transactionId?.takeIf { it.isNotBlank() }
                val spAmount = p.amount
                if (spId != null && spAmount != null) {
                    CardScheduledPayment(
                        id = spId,
                        amount = spAmount,
                        date = p.date?.takeIf { it.isNotBlank() }
                            ?: p.dueDate?.takeIf { it.isNotBlank() }
                            ?: p.dueDateSnake?.takeIf { it.isNotBlank() },
                        name = p.name?.takeIf { it.isNotBlank() } ?: p.title?.takeIf { it.isNotBlank() },
                        projectedBalance = p.projectedBalance
                    )
                } else null
            }
            if (st.statementBalance != null || !st.dueDate.isNullOrBlank() || sp != null) {
                CreditCardStatementInfo(
                    statementBalance = st.statementBalance ?: 0.0,
                    dueDate = st.dueDate?.takeIf { it.isNotBlank() },
                    scheduledPayment = sp
                )
            } else null
        }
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
        nextDueDate = nextDueDate?.takeIf { it.isNotBlank() },
        isActive = isActive && !isArchived && !isPaidDown && totalRemaining > 0.0
    )

    private fun SavingsGoalDto.toDomain(): SavingsGoal = SavingsGoal(
        id = id,
        name = name,
        currentAmount = if (currentAmount != 0.0) currentAmount else initialBalance,
        targetAmount = when {
            goalAmount > 0.0 -> goalAmount
            (targetAmountSnake ?: 0.0) > 0.0 -> targetAmountSnake!!
            (targetAmount ?: 0.0) > 0.0 -> targetAmount!!
            else -> 0.0
        },
        targetDate = targetDate ?: dueDate,
        registeredType = registeredType?.uppercase()?.let { raw ->
            RegisteredAccountType.entries.firstOrNull { it.name == raw }
        },
        contributionRoom = contributionRoom,
        roomYear = roomYear,
        contributedLast90Days = contributedLast90Days,
        linkedRecurringGroupId = linkedRecurringGroupId?.takeIf { it.isNotBlank() },
        sinkingFund = sinkingFund?.toDomain()
    )

    private fun SinkingFundDto.toDomain(): SinkingFundInfo = SinkingFundInfo(
        linkedBill = linkedBill?.let { lb ->
            SinkingFundLinkedBill(
                recurringGroupId = lb.recurringGroupId?.takeIf { it.isNotBlank() },
                title = lb.title?.takeIf { it.isNotBlank() } ?: "",
                ended = lb.ended == true,
                oneOff = lb.oneOff == true,
                recurrence = lb.recurrence?.takeIf { it.isNotBlank() },
                amount = lb.amount ?: 0.0,
                nextDate = lb.nextDate?.takeIf { it.isNotBlank() },
                fromChecking = lb.fromChecking != false,
                cardId = lb.cardId?.takeIf { it.isNotBlank() }
            )
        },
        targetAmount = targetAmount ?: 0.0,
        dueDate = dueDate?.takeIf { it.isNotBlank() },
        remaining = remaining ?: 0.0,
        monthly = monthly ?: 0.0,
        saved = saved ?: 0.0,
        ready = ready == true,
        overdue = overdue == true,
        done = done == true,
        paidOn = paidOn?.takeIf { it.isNotBlank() },
        billInForecast = billInForecast == true,
        monthlyTransfer = monthlyTransfer?.let { mt ->
            SinkingFundMonthlyTransfer(
                recurringGroupId = mt.recurringGroupId?.takeIf { it.isNotBlank() },
                amount = mt.amount ?: 0.0,
                dates = mt.dates.orEmpty(),
                until = mt.until?.takeIf { it.isNotBlank() },
                count = mt.count ?: mt.dates?.size ?: 0
            )
        }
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
