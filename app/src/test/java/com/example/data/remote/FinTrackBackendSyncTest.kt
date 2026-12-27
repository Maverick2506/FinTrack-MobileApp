package com.example.data.remote

import com.example.data.model.AccountType
import com.example.data.model.CategoryBudget
import com.example.data.model.CategoryRule
import com.example.data.model.Debt
import com.example.data.model.FinTrackSettings
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.Recurrence
import com.example.data.model.RegisteredAccountType
import com.example.data.model.SavingsGoal
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.domain.SubscriptionActionHelper
import com.example.domain.SubscriptionEditPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException
import java.time.LocalDate

class FinTrackBackendSyncTest {

    private open class StubApiService : FinTrackApiService {
        val createdExpenses = mutableListOf<CreateExpenseRequest>()
        val updatedExpenses = mutableListOf<Pair<String, UpdateExpenseRequest>>()
        val createdDebts = mutableListOf<CreateDebtRequest>()
        val updatedDebts = mutableListOf<Pair<String, UpdateDebtRequest>>()
        val createdGoals = mutableListOf<CreateSavingsGoalRequest>()
        val updatedGoals = mutableListOf<Pair<String, UpdateSavingsGoalRequest>>()
        val payCardRequests = mutableListOf<Pair<String, PayCreditCardRequest>>()
        val scheduledCardPaymentRequests = mutableListOf<Pair<String, ScheduledCardPaymentRequest>>()
        val monthlyTransferGoalIds = mutableListOf<String>()
        val deletedExpenseIds = mutableListOf<String>()
        val bulkDeletedExpenseIds = mutableListOf<String>()
        val restoredExpenseIds = mutableListOf<String>()
        val endRecurringCalls = mutableListOf<Pair<String, JsonObject>>()
        val adjustToZeroCalls = mutableListOf<Pair<String, String>>()
        val finalPaymentIds = mutableListOf<String>()
        val acceptedSuggestionIds = mutableListOf<String>()
        val dismissedSuggestionIds = mutableListOf<String>()
        var lastCsvFilters: Map<String, String> = emptyMap()
        var lastEstimateIncomeSetting: Boolean? = null

        override suspend fun getHealth(): HealthResponse = HealthResponse()
        override suspend fun login(request: LoginRequest): LoginResponse = LoginResponse("tok")
        override suspend fun signOutAll(): SignOutAllResponse = SignOutAllResponse()
        override suspend fun getDashboard(year: Int?, month: Int?): DashboardResponseDto =
            DashboardResponseDto(checkingAccount = CheckingAccountDto(currentBalance = 1500.0))
        override suspend fun getForecast(days: Int): ServerForecastResponseDto =
            ServerForecastResponseDto(
                today = "2026-12-18",
                startBalance = 3000.0,
                buffer = 200.0,
                nextPayday = "2026-12-24",
                safeToSpend = 1650.0,
                lowestPoint = ServerForecastLowestPointDto(date = "2026-12-22", balance = 1850.0),
                days = listOf(
                    ServerForecastDayDto(
                        date = "2026-12-21",
                        balance = 2200.0,
                        items = listOf(
                            ServerForecastItemDto(
                                title = "Visa Statement",
                                amount = -800.0,
                                type = "credit_card",
                                estimated = false
                            )
                        )
                    ),
                    ServerForecastDayDto(
                        date = "2026-12-22",
                        balance = 1850.0,
                        items = listOf(
                            ServerForecastItemDto(
                                title = "Auto Loan",
                                amount = -350.0,
                                type = "debt",
                                estimated = false
                            )
                        )
                    )
                ),
                incomeSource = "expected_pay",
                planningAmount = 2500.0,
                expectedPayActive = true
            )
        override suspend fun updateChecking(request: UpdateCheckingRequest): CheckingAccountDto =
            CheckingAccountDto(currentBalance = request.balance)
        override suspend fun getLedger(
            from: String?,
            to: String?,
            search: String?,
            needsReview: Boolean?
        ): LedgerResponseDto =
            LedgerResponseDto(
                rows = listOf(
                    LedgerRowDto(
                        id = "active-1",
                        name = "Groceries",
                        amount = 50.0,
                        date = "2026-05-01",
                        type = "expense",
                        category = "Food & Drink"
                    )
                )
            )
        override suspend fun getTrash(): List<LedgerRowDto> = emptyList()
        override suspend fun getPayees(): JsonElement = buildJsonArray {}
        override suspend fun createExpense(request: CreateExpenseRequest): JsonElement {
            createdExpenses.add(request)
            return JsonObject(emptyMap())
        }
        override suspend fun updateExpense(
            id: String,
            request: UpdateExpenseRequest,
            dryRun: Int?
        ): JsonElement {
            updatedExpenses.add(id to request)
            return JsonObject(emptyMap())
        }
        override suspend fun deleteExpense(id: String): Response<Unit> {
            deletedExpenseIds.add(id)
            return Response.success(Unit)
        }
        override suspend fun bulkDeleteExpenses(request: BulkDeleteExpensesRequest): JsonElement {
            bulkDeletedExpenseIds.addAll(request.ids)
            return JsonObject(emptyMap())
        }
        override suspend fun restoreExpenses(request: RestoreExpensesRequest): JsonElement {
            restoredExpenseIds.addAll(request.ids)
            return JsonObject(emptyMap())
        }
        override suspend fun endRecurringSeries(
            recurringGroupId: String,
            request: JsonObject
        ): JsonElement {
            endRecurringCalls.add(recurringGroupId to request)
            return buildJsonObject {
                put("affectedCount", 4)
                put("message", "Will delete 4 upcoming occurrences")
            }
        }
        override suspend fun exportExpensesCsv(filters: Map<String, String>): Response<ResponseBody> {
            lastCsvFilters = filters
            return Response.success("Date,Name,Amount\n2026-12-01,Rent,1500.00".toResponseBody("text/csv".toMediaType()))
        }
        override suspend fun createPaycheque(request: CreatePaychequeRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun confirmReviewRows(request: ConfirmReviewRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun getCreditCards(): List<CreditCardDto> = emptyList()
        override suspend fun createCreditCard(request: CreateCreditCardRequest): CreditCardDto = error("unused")
        override suspend fun updateCreditCard(id: String, request: UpdateCreditCardRequest): CreditCardDto = error("unused")
        override suspend fun deleteCreditCard(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun payCreditCard(id: String, request: PayCreditCardRequest): JsonElement {
            payCardRequests.add(id to request)
            return JsonObject(emptyMap())
        }
        override suspend fun adjustScheduledCardPayment(
            id: String,
            request: ScheduledCardPaymentRequest
        ): JsonElement {
            scheduledCardPaymentRequests.add(id to request)
            return JsonObject(emptyMap())
        }
        override suspend fun getDebts(): List<DebtDto> = emptyList()
        override suspend fun createDebt(request: CreateDebtRequest): DebtDto {
            createdDebts.add(request)
            return DebtDto(id = "d-new", name = request.name, nextDueDate = request.nextDueDate)
        }
        override suspend fun updateDebt(id: String, request: UpdateDebtRequest): DebtDto {
            updatedDebts.add(id to request)
            return DebtDto(id = id, name = request.name ?: "", nextDueDate = request.nextDueDate)
        }
        override suspend fun deleteDebt(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun payDebt(id: String, request: PaymentAmountRequest): DebtDto = error("unused")
        override suspend fun getSavingsGoals(): List<SavingsGoalDto> = emptyList()
        override suspend fun createSavingsGoal(request: CreateSavingsGoalRequest): SavingsGoalDto {
            createdGoals.add(request)
            return SavingsGoalDto(id = "g-new", name = request.name, roomYear = request.roomYear)
        }
        override suspend fun updateSavingsGoal(id: String, request: UpdateSavingsGoalRequest): SavingsGoalDto {
            updatedGoals.add(id to request)
            return SavingsGoalDto(id = id, name = request.name ?: "", roomYear = request.roomYear)
        }
        override suspend fun deleteSavingsGoal(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun getOneOffBills(): List<OneOffBillDto> = emptyList()
        override suspend fun contributeToSavingsGoal(id: String, request: PaymentAmountRequest): SavingsGoalDto = error("unused")
        override suspend fun setupGoalMonthlyTransfer(id: String, request: JsonObject): JsonElement {
            monthlyTransferGoalIds.add(id)
            return JsonObject(emptyMap())
        }
        override suspend fun reconcileAccount(id: String, request: ReconcileAccountRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun getAccountDeleteImpact(id: String): JsonElement = buildJsonObject {
            put("accountName", "Travel Visa")
            put("balance", 420.50)
            put("transactionCount", 12)
            put("warning", "Balance is non-zero")
        }
        override suspend fun accountFinalPayment(id: String, request: JsonObject): JsonElement {
            finalPaymentIds.add(id)
            return JsonObject(emptyMap())
        }
        override suspend fun accountAdjustToZero(id: String, request: AdjustToZeroRequest): JsonElement {
            adjustToZeroCalls.add(id to request.reason)
            return JsonObject(emptyMap())
        }
        override suspend fun getSubscriptions(): JsonElement = buildJsonArray {
            add(
                buildJsonObject {
                    put("id", "sub-1")
                    put("name", "Netflix")
                    put("amount", 16.49)
                    put("recurrence", "monthly")
                    put("nextDate", "2026-12-28")
                }
            )
        }
        override suspend fun getSubscriptionSuggestions(): JsonElement = buildJsonArray {
            add(
                buildJsonObject {
                    put("id", "sug-1")
                    put("name", "Spotify")
                    put("amount", 12.99)
                    put("recurrence", "monthly")
                    put("occurrences", 3)
                }
            )
        }
        override suspend fun acceptSubscriptionSuggestion(id: String, request: JsonObject): JsonElement {
            acceptedSuggestionIds.add(id)
            return JsonObject(emptyMap())
        }
        override suspend fun dismissSubscriptionSuggestion(id: String, request: JsonObject): JsonElement {
            dismissedSuggestionIds.add(id)
            return JsonObject(emptyMap())
        }
        override suspend fun getMorningSummary(): Response<MorningSummaryDto> = Response.success<MorningSummaryDto>(204, null)
        override suspend fun getNetWorthHistory(months: Int): JsonElement = buildJsonArray {
            add(
                buildJsonObject {
                    put("month", "2026-11")
                    put("netWorth", 12400.0)
                    put("totalAssets", 15000.0)
                    put("totalLiabilities", 2600.0)
                }
            )
            add(
                buildJsonObject {
                    put("month", "2026-12")
                    put("netWorth", 13150.0)
                    put("totalAssets", 15600.0)
                    put("totalLiabilities", 2450.0)
                }
            )
        }
        override suspend fun getMonthCloseReport(month: String): JsonElement = buildJsonObject {
            put("month", month)
            put("totalIncome", 5000.0)
            put("totalExpenses", 3200.0)
            put("netFlow", 1800.0)
        }
        override suspend fun getMonthCloseCommentary(month: String): JsonElement = buildJsonObject {
            put("commentary", "Strong savings month with $1,800 surplus.")
        }
        override suspend fun getBudgets(month: String?): List<BudgetDto> = emptyList()
        override suspend fun setBudget(category: String, request: SetBudgetRequest): BudgetDto = error("unused")
        override suspend fun deleteBudget(category: String): Response<Unit> = Response.success(Unit)
        override suspend fun getRules(): List<RuleDto> = emptyList()
        override suspend fun createRule(request: CreateRuleRequest): RuleDto = error("unused")
        override suspend fun updateRule(id: String, request: CreateRuleRequest): RuleDto = error("unused")
        override suspend fun deleteRule(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun cancelSubscription(recurringGroupId: String): JsonElement = JsonObject(emptyMap())
        override suspend fun getForecastBuffer(): ForecastBufferDto = ForecastBufferDto(300.0)
        override suspend fun setForecastBuffer(request: SetForecastBufferRequest): ForecastBufferDto = ForecastBufferDto(request.buffer)
        override suspend fun getForecastEstimateIncome(): ForecastEstimateIncomeDto = ForecastEstimateIncomeDto(enabled = true)
        override suspend fun setForecastEstimateIncome(request: ForecastEstimateIncomeDto): ForecastEstimateIncomeDto {
            lastEstimateIncomeSetting = request.enabled
            return request
        }
        override suspend fun getAiUsage(): JsonElement = buildJsonObject {
            put("used", 3)
            put("limit", 20)
            put("remaining", 17)
        }
        override suspend fun setAiDailyCap(request: SetAiDailyCapRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun getPaySettings(): PaySettingsDto = PaySettingsDto()
        override suspend fun setPayTitle(request: JsonObject): JsonElement = request
        override suspend fun setExpectedPay(request: SetExpectedPayRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun clearExpectedPay(): Response<Unit> = Response.success(Unit)
        override suspend fun getDebtInterest(): DebtInterestSettingDto = DebtInterestSettingDto(true)
        override suspend fun setDebtInterest(request: DebtInterestSettingDto): DebtInterestSettingDto = request
        override suspend fun categorizeExpense(request: CategorizeExpenseRequest): CategorizeExpenseResponse =
            CategorizeExpenseResponse("Other")
        override suspend fun chatAdvisor(request: ChatAdvisorRequest): ChatAdvisorResponse = ChatAdvisorResponse("ok")
        override suspend fun getFinancialAdvice(request: FinancialAdviceRequest): JsonElement = JsonObject(emptyMap())
    }

    private fun newSync(api: FinTrackApiService): FinTrackBackendSync = FinTrackBackendSync(
        authStoreOrNull = null,
        clientOrNull = null,
        apiProvider = { api },
        ioDispatcher = Dispatchers.Unconfined
    )

    @Test
    fun fetchFullSnapshot_preservesLocalFallbacksWhenOptionalCallsFail() = runTest {
        val failingOptionalApi = object : StubApiService() {
            override suspend fun getTrash(): List<LedgerRowDto> = throw IOException("trash down")
            override suspend fun getRules(): List<RuleDto> = throw IOException("rules down")
            override suspend fun getBudgets(month: String?): List<BudgetDto> = throw IOException("budgets down")
            override suspend fun getForecastBuffer(): ForecastBufferDto = throw IOException("buffer down")
            override suspend fun getPaySettings(): PaySettingsDto = throw IOException("pay down")
            override suspend fun getDebtInterest(): DebtInterestSettingDto = throw IOException("interest down")
        }

        val existing = FinTrackSnapshot(
            transactions = listOf(
                Transaction(
                    id = "trash-1",
                    name = "Deleted Item",
                    amount = 25.0,
                    date = "2026-04-20",
                    deletedAt = 123456L
                )
            ),
            budgets = listOf(CategoryBudget("Food & Drink", 600.0)),
            rules = listOf(CategoryRule("r1", "Coffee", "Food & Drink")),
            settings = FinTrackSettings(
                checkingBalance = 100.0,
                forecastBuffer = 450.0,
                expectedPayAmount = 2200.0,
                expectedPayCadence = Recurrence.WEEKLY,
                expectedPayNextDate = "2026-05-08",
                debtInterestEnabled = false
            )
        )

        val result = newSync(failingOptionalApi).fetchFullSnapshot(existing)
        assertTrue(result.isSuccess)
        val snap = result.getOrThrow()

        // Required values updated from remote
        assertEquals(1500.0, snap.settings.checkingBalance, 0.001)
        assertTrue(snap.transactions.any { it.id == "active-1" && it.deletedAt == null })

        // Optional values fell back to existing local snapshot instead of defaults/empty
        assertTrue(snap.transactions.any { it.id == "trash-1" && it.deletedAt == 123456L })
        assertEquals(existing.budgets, snap.budgets)
        assertEquals(existing.rules, snap.rules)
        assertEquals(450.0, snap.settings.forecastBuffer, 0.001)
        assertEquals(2200.0, snap.settings.expectedPayAmount!!, 0.001)
        assertEquals(Recurrence.WEEKLY, snap.settings.expectedPayCadence)
        assertEquals("2026-05-08", snap.settings.expectedPayNextDate)
        assertEquals(false, snap.settings.debtInterestEnabled)
    }

    @Test
    fun fetchFullSnapshot_failsEntireSyncWhenRequiredCallFails() = runTest {
        val failingRequiredApi = object : StubApiService() {
            override suspend fun getCreditCards(): List<CreditCardDto> = throw IOException("cards down")
        }

        val result = newSync(failingRequiredApi).fetchFullSnapshot(FinTrackSnapshot())
        assertTrue(result.isFailure)
    }

    @Test(expected = CancellationException::class)
    fun fetchFullSnapshot_rethrowsCancellationException() = runTest {
        val cancellingApi = object : StubApiService() {
            override suspend fun getRules(): List<RuleDto> = throw CancellationException("cancelled")
        }

        newSync(cancellingApi).fetchFullSnapshot(FinTrackSnapshot())
    }

    @Test
    fun allTransactionTypes_useExpenseEndpointsForUpdateMarkPaidDeleteAndRestore() = runTest {
        val api = StubApiService()
        val sync = newSync(api)

        val income = Transaction(
            id = "inc-1",
            name = "Salary",
            amount = 2500.0,
            type = TransactionType.INCOME,
            category = "Income",
            date = "2026-05-01"
        )
        val expense = Transaction(
            id = "exp-1",
            name = "Rent",
            amount = 1500.0,
            type = TransactionType.EXPENSE,
            category = "Essentials",
            date = "2026-05-02"
        )

        sync.upsertTransaction(income, isNew = false)
        sync.markTransactionPaid(income)
        sync.softDeleteTransaction(income)
        sync.restoreTransaction(income)

        sync.upsertTransaction(expense, isNew = false)
        sync.markTransactionPaid(expense)
        sync.softDeleteTransaction(expense)
        sync.restoreTransaction(expense)

        assertEquals(listOf("inc-1", "inc-1", "exp-1", "exp-1"), api.updatedExpenses.map { it.first })
        val incomeEditReq = api.updatedExpenses[0].second
        assertEquals("2026-05-01", incomeEditReq.paymentDate)
        assertEquals(null, incomeEditReq.dueDate)
        val expenseEditReq = api.updatedExpenses[2].second
        assertEquals("2026-05-02", expenseEditReq.dueDate)
        assertEquals(null, expenseEditReq.paymentDate)

        assertEquals(listOf("inc-1", "exp-1"), api.deletedExpenseIds)
        assertEquals(listOf("inc-1", "exp-1"), api.restoredExpenseIds)
    }

    @Test
    fun websiteParityEndpoints_parseAndDispatchCorrectly() = runTest {
        val api = StubApiService()
        val sync = newSync(api)

        // Part 1: Server forecast
        val forecast = sync.fetchServerForecast(days = 60, fallbackBuffer = 200.0, fallbackBalance = 3000.0).getOrThrow()
        assertTrue(forecast.isServerForecast)
        assertEquals(1650.0, forecast.safeToSpend, 0.001)
        assertEquals("2026-12-22", forecast.lowestDate)
        assertEquals(1850.0, forecast.lowestBalance, 0.001)
        assertEquals("2026-12-24", forecast.nextPayday)
        assertEquals(2, forecast.days.size)
        assertEquals("Visa Statement", forecast.days[0].items[0].title)

        // Part 2: End recurring series dry-run + confirm, bulk delete + restore
        val preview = sync.previewEndRecurringSeries("rg-1", "Rent").getOrThrow()
        assertEquals(4, preview.affectedCount)
        assertEquals(JsonPrimitive(true), api.endRecurringCalls[0].second["dryRun"])

        sync.endRecurringSeries("rg-1").getOrThrow()
        assertEquals(JsonObject(emptyMap()), api.endRecurringCalls[1].second)

        sync.bulkDeleteTransactions(listOf("a", "b")).getOrThrow()
        assertEquals(listOf("a", "b"), api.bulkDeletedExpenseIds)
        sync.restoreTransactions(listOf("a", "b")).getOrThrow()
        assertEquals(listOf("a", "b"), api.restoredExpenseIds)

        // Part 3: Account close impact, final payment, adjust to zero
        val impact = sync.fetchAccountDeleteImpact("cc-1", "Travel Visa", 420.50).getOrThrow()
        assertTrue(impact.hasBalance)
        assertEquals(420.50, impact.balance!!, 0.001)
        assertEquals(12, impact.linkedTransactionCount)

        sync.accountFinalPayment("cc-1").getOrThrow()
        assertEquals(listOf("cc-1"), api.finalPaymentIds)
        sync.accountAdjustToZero("cc-1", "written_off").getOrThrow()
        assertEquals(listOf("cc-1" to "written_off"), api.adjustToZeroCalls)

        // Part 4: Server subscriptions & suggestions
        val subs = sync.fetchServerSubscriptions().getOrThrow()
        assertEquals(1, subs.size)
        assertEquals("Netflix", subs[0].name)

        val suggestions = sync.fetchSubscriptionSuggestions().getOrThrow()
        assertEquals(1, suggestions.size)
        assertEquals("Spotify", suggestions[0].name)
        sync.acceptSubscriptionSuggestion("sug-1").getOrThrow()
        sync.dismissSubscriptionSuggestion("sug-1").getOrThrow()
        assertEquals(listOf("sug-1"), api.acceptedSuggestionIds)
        assertEquals(listOf("sug-1"), api.dismissedSuggestionIds)

        // Part 5: Server net worth history
        val history = sync.fetchServerNetWorthHistory(12).getOrThrow()
        assertEquals(2, history.size)
        assertEquals("2026-11-01", history[0].date)
        assertEquals(13150.0, history[1].netWorth, 0.001)

        // Part 6: Month report, AI commentary, CSV export
        val report = sync.fetchMonthCloseReport("2026-12").getOrThrow()
        assertEquals("2026-12", report.month)
        assertTrue(report.summaryFields.any { it.label == "Income" })
        val commentary = sync.fetchMonthCloseCommentary("2026-12").getOrThrow()
        assertTrue(commentary.contains("1,800"))

        val csvBytes = sync.exportExpensesCsv(mapOf("month" to "2026-12", "category" to "Essentials")).getOrThrow()
        assertTrue(csvBytes.decodeToString().contains("Rent,1500.00"))
        assertEquals("2026-12", api.lastCsvFilters["month"])

        // Part 7: Settings parity & AI usage
        val estEnabled = sync.setForecastEstimateIncome(false).getOrThrow()
        assertFalse(estEnabled)
        assertEquals(false, api.lastEstimateIncomeSetting)
        val usage = sync.fetchAiUsage().getOrThrow()
        assertEquals(3, usage.used)
        assertEquals(20, usage.limit)
        assertEquals("3 / 20 today", usage.formattedShort())
    }

    @Test
    fun realBackendSchemas_parseSubscriptionsNetWorthAiUsageEndRecurringAndDeleteImpact() {
        // 1. GET /api/subscriptions
        val subsJson = buildJsonObject {
            put(
                "subscriptions",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("id", "sub-uuid")
                            put("recurringGroupId", "rg-uuid")
                            put("name", "Rent")
                            put("category", "Essentials")
                            put("cadence", "monthly")
                            put("latestAmount", 1500.0)
                            put("monthlyCost", 1500.0)
                            put("annualCost", 18000.0)
                            put("nextDate", "2027-01-01")
                            put("payingAccount", "Visa")
                            put("isCreditCard", true)
                            put("accountId", "card-uuid")
                        }
                    )
                }
            )
        }
        val subs = FinTrackParityParsers.parseServerSubscriptions(subsJson)
        assertEquals(1, subs.size)
        assertEquals(1500.0, subs[0].amount, 0.001)
        assertEquals("Visa", subs[0].accountName)
        assertEquals(AccountType.CREDIT_CARD, subs[0].accountType)

        // 2. GET /api/net-worth-history
        val nwJson = buildJsonObject {
            put(
                "snapshots",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("id", "snap-1")
                            put("date", "2026-11-30")
                            put("checking", 3000.0)
                            put("savings", 400.0)
                            put("debt", 8000.0)
                            put("cards", 800.0)
                            put("netWorth", -5400.0)
                        }
                    )
                }
            )
        }
        val nwHistory = FinTrackParityParsers.parseServerNetWorthHistory(nwJson)
        assertEquals(1, nwHistory.size)
        assertEquals("2026-11-30", nwHistory[0].date)
        assertEquals(-5400.0, nwHistory[0].netWorth, 0.001)

        // 3. GET /api/settings/ai-usage
        val usageJson = buildJsonObject {
            put("date", "2026-12-18")
            put("calls", 12)
            put("cap", 100)
            put("remaining", 88)
        }
        val usage = FinTrackParityParsers.parseAiUsage(usageJson)
        assertEquals(12, usage.used)
        assertEquals(100, usage.limit)
        assertEquals(88, usage.remaining)
        assertEquals("12 / 100 today", usage.formattedShort())

        // 4. POST /api/recurring/{id}/end dryRun
        val dryRunJson = buildJsonObject {
            put("seriesEnded", true)
            put("alreadyEnded", false)
            put("removedUpcomingCount", 1)
            put("removedUpcomingTotal", 1500.0)
            put("dryRun", true)
        }
        val preview = FinTrackParityParsers.parseEndRecurringPreview("rg-1", "Rent", dryRunJson)
        assertEquals(1, preview.affectedCount)
        assertEquals("This will end \"Rent\" and remove 1 upcoming item ($1,500.00).", preview.message)

        val alreadyEndedJson = buildJsonObject {
            put("seriesEnded", true)
            put("alreadyEnded", true)
            put("removedUpcomingCount", 0)
            put("removedUpcomingTotal", 0.0)
            put("dryRun", true)
        }
        val endedPreview = FinTrackParityParsers.parseEndRecurringPreview("rg-1", "Rent", alreadyEndedJson)
        assertTrue(endedPreview.message.contains("already ended", ignoreCase = true))

        // 5. GET /api/accounts/{id}/delete-impact
        val impactJson = buildJsonObject {
            put("id", "cc-1")
            put("name", "Visa")
            put("type", "credit_card")
            put("balance", 800.0)
            put("canRetire", false)
            put(
                "unpaid",
                buildJsonObject {
                    put("count", 2)
                    put("overdueCount", 1)
                    put("upcomingCount", 1)
                    put("total", 245.50)
                    put(
                        "titles",
                        buildJsonArray {
                            add(JsonPrimitive("Netflix"))
                            add(JsonPrimitive("Phone Bill"))
                        }
                    )
                }
            )
            put("series", buildJsonArray {})
        }
        val impact = FinTrackParityParsers.parseAccountDeleteImpact("cc-1", "Visa", 800.0, impactJson)
        assertEquals(false, impact.canRetire)
        assertEquals(2, impact.unpaidCount)
        assertEquals(245.50, impact.unpaidTotal, 0.001)
        assertEquals(listOf("Netflix", "Phone Bill"), impact.unpaidTitles)
    }

    @Test
    fun formParityPayloads_sendTargetAccountApplyToBalanceTaxNextDueDateAndRoomYear() = runTest {
        val wireJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            encodeDefaults = true
            explicitNulls = false
        }
        val api = object : StubApiService() {
            override suspend fun getLedger(
                from: String?,
                to: String?,
                search: String?,
                needsReview: Boolean?
            ): LedgerResponseDto =
                LedgerResponseDto(
                    rows = listOf(
                        LedgerRowDto(
                            id = "tax-1",
                            name = "Hardware",
                            amount = 113.0,
                            date = "2026-12-10",
                            type = "expense",
                            category = "Shopping",
                            isTaxExclusive = true,
                            taxRate = 13.0,
                            baseAmount = 100.0
                        )
                    )
                )

            override suspend fun getDebts(): List<DebtDto> = listOf(
                DebtDto(
                    id = "debt-1",
                    name = "Car Loan",
                    totalAmount = 10000.0,
                    totalRemaining = 4000.0,
                    monthlyPayment = 300.0,
                    autoPay = true,
                    nextDueDate = "2027-01-15"
                )
            )

            override suspend fun getSavingsGoals(): List<SavingsGoalDto> = listOf(
                SavingsGoalDto(
                    id = "goal-1",
                    name = "TFSA",
                    currentAmount = 2000.0,
                    goalAmount = 7000.0,
                    registeredType = "TFSA",
                    contributionRoom = 7000.0,
                    roomYear = 2026
                )
            )
        }
        val sync = newSync(api)

        // 1. Pay towards debt (create) -> targetAccountId set, creditCardId null
        val debtPayment = Transaction(
            id = "tx-dp",
            name = "Payment for Car Loan",
            amount = 150.0,
            type = TransactionType.TRANSFER,
            category = "Debt",
            date = "2026-12-18",
            accountId = "checking",
            accountName = "Primary Checking",
            accountType = AccountType.CHECKING,
            toAccountId = "debt-1",
            toAccountName = "Car Loan"
        )
        sync.upsertTransaction(debtPayment, isNew = true).getOrThrow()
        val createdPay = api.createdExpenses.last()
        assertEquals("debt-1", createdPay.targetAccountId)
        assertNull(createdPay.creditCardId)
        assertEquals("Debt", createdPay.category)

        // 2. Unlink to General debt expense on edit -> explicit "targetAccountId": null in JSON
        val unlinked = debtPayment.copy(type = TransactionType.EXPENSE, toAccountId = null, toAccountName = null)
        sync.upsertTransaction(unlinked, isNew = false, clearTargetAccount = true).getOrThrow()
        val unlinkReq = api.updatedExpenses.last().second
        assertNull(unlinkReq.targetAccountId)
        val unlinkJson = wireJson.parseToJsonElement(wireJson.encodeToString(unlinkReq)).jsonObject
        assertEquals(JsonNull, unlinkJson["targetAccountId"])

        // 3. Past-dated card charge: applyToBalance = true when switch off, omitted when on
        val cardCharge = Transaction(
            id = "tx-cc-1",
            name = "Coffee",
            amount = 6.50,
            type = TransactionType.EXPENSE,
            category = "Food & Drink",
            date = "2026-12-01",
            accountId = "card-1",
            accountName = "Visa",
            accountType = AccountType.CREDIT_CARD
        )
        sync.upsertTransaction(cardCharge, isNew = true, applyToBalance = true).getOrThrow()
        val ccOffJson = wireJson.parseToJsonElement(wireJson.encodeToString(api.createdExpenses.last())).jsonObject
        assertEquals(JsonPrimitive(true), ccOffJson["applyToBalance"])

        sync.upsertTransaction(cardCharge, isNew = true, applyToBalance = null).getOrThrow()
        val ccOnJson = wireJson.parseToJsonElement(wireJson.encodeToString(api.createdExpenses.last())).jsonObject
        assertFalse(ccOnJson.containsKey("applyToBalance"))

        // 4. Tax exclusive expense sends baseAmount as amount, plus isTaxExclusive & taxRate
        val taxed = Transaction(
            id = "tx-tax",
            name = "Desk",
            amount = 113.0,
            type = TransactionType.EXPENSE,
            category = "Shopping",
            date = "2026-12-18",
            isTaxExclusive = true,
            taxRate = 13.0,
            baseAmount = 100.0
        )
        sync.upsertTransaction(taxed, isNew = true).getOrThrow()
        val taxCreate = api.createdExpenses.last()
        assertEquals(true, taxCreate.isTaxExclusive)
        assertEquals(13.0, taxCreate.taxRate!!, 0.001)
        assertEquals(100.0, taxCreate.baseAmount!!, 0.001)
        assertEquals(100.0, taxCreate.amount, 0.001)

        // 5. Debt next_due_date sent when autoPay on, explicit null when off
        val debtOn = Debt(
            id = "debt-1",
            name = "Car Loan",
            totalAmount = 10000.0,
            totalRemaining = 4000.0,
            monthlyPayment = 300.0,
            autoPay = true,
            nextDueDate = "2027-01-15"
        )
        sync.upsertDebt(debtOn, isNew = true).getOrThrow()
        assertEquals("2027-01-15", api.createdDebts.last().nextDueDate)

        sync.upsertDebt(debtOn.copy(autoPay = false, nextDueDate = null), isNew = false).getOrThrow()
        val debtOffReq = api.updatedDebts.last().second
        assertNull(debtOffReq.nextDueDate)
        val debtOffJson = wireJson.parseToJsonElement(wireJson.encodeToString(debtOffReq)).jsonObject
        assertEquals(JsonNull, debtOffJson["next_due_date"])

        // 6. Savings goal roomYear sent on create/update
        val tfsa = SavingsGoal(
            id = "goal-1",
            name = "TFSA",
            currentAmount = 2000.0,
            targetAmount = 7000.0,
            registeredType = RegisteredAccountType.TFSA,
            contributionRoom = 7000.0,
            roomYear = 2026
        )
        sync.upsertSavingsGoal(tfsa, isNew = true).getOrThrow()
        assertEquals(2026, api.createdGoals.last().roomYear)
        sync.upsertSavingsGoal(tfsa.copy(registeredType = null, roomYear = 2026), isNew = false).getOrThrow()
        assertNull(api.updatedGoals.last().second.roomYear)

        // 7. Reading back from fetchFullSnapshot preserves tax fields, nextDueDate, and roomYear
        val snap = sync.fetchFullSnapshot(FinTrackSnapshot()).getOrThrow()
        val loadedTx = snap.transactions.first { it.id == "tax-1" }
        assertEquals(true, loadedTx.isTaxExclusive)
        assertEquals(13.0, loadedTx.taxRate!!, 0.001)
        assertEquals(100.0, loadedTx.baseAmount!!, 0.001)
        assertEquals("2027-01-15", snap.debts.first { it.id == "debt-1" }.nextDueDate)
        assertEquals(2026, snap.savingsGoals.first { it.id == "goal-1" }.roomYear)
    }

    @Test
    fun sinkingFundsAndCardFunds_parseSampleRepliesAndSendPayloads() = runTest {
        val wireJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            encodeDefaults = true
            explicitNulls = false
        }

        // 1. Parse sample GET /api/savings-goals reply with sinkingFund + monthlyTransfer
        val goalsJson = """
            [
              {
                "id": "goal-sf-1",
                "name": "Car Insurance Fund",
                "current_amount": 500,
                "target_amount": null,
                "linkedRecurringGroupId": "rg-ins",
                "sinkingFund": {
                  "linkedBill": {
                    "recurringGroupId": "rg-ins",
                    "title": "Car Insurance",
                    "ended": false,
                    "oneOff": false,
                    "recurrence": "monthly",
                    "amount": 1500,
                    "nextDate": "2027-01-01",
                    "fromChecking": true,
                    "cardId": null
                  },
                  "targetAmount": 1500,
                  "dueDate": "2027-01-01",
                  "remaining": 1000,
                  "monthly": 1000,
                  "saved": 500,
                  "ready": false,
                  "overdue": false,
                  "done": false,
                  "paidOn": null,
                  "billInForecast": false,
                  "monthlyTransfer": {
                    "recurringGroupId": "rg-xfer-1",
                    "amount": 400,
                    "dates": ["2026-12-18", "2027-01-18"],
                    "until": "2027-01-18",
                    "count": 2
                  }
                }
              }
            ]
        """.trimIndent()
        val parsedGoalDtos = wireJson.decodeFromString<List<SavingsGoalDto>>(goalsJson)

        // 2. Parse sample GET /api/savings-goals/one-off-bills reply
        val oneOffJson = """
            [
              {"id": "bill-1", "title": "Annual Property Tax", "amount": 1800, "date": "2027-03-15", "recurringGroupId": null},
              {"id": "bill-2", "title": "Flight Tickets", "amount": 950, "date": "2027-05-01", "recurringGroupId": "rg-flight"}
            ]
        """.trimIndent()
        val parsedOneOffDtos = wireJson.decodeFromString<List<OneOffBillDto>>(oneOffJson)

        // 3. Parse sample GET /api/credit-cards reply with fundBills + statement.scheduledPayment
        val cardsJson = """
            [
              {
                "id": "card-1",
                "name": "Visa Infinite",
                "currentBalance": 1200,
                "creditLimit": 5000,
                "fundBills": [
                  {
                    "billId": "b-card-1",
                    "title": "Insurance",
                    "date": "2026-12-10",
                    "amount": 300,
                    "recurringGroupId": "rg-ins",
                    "goalId": "goal-sf-1",
                    "goalName": "Car Insurance Fund",
                    "saved": 300,
                    "use": 300
                  }
                ],
                "statement": {
                  "statementBalance": 800,
                  "dueDate": "2026-12-21",
                  "scheduledPayment": {
                    "id": "tx-sched-1",
                    "amount": 1200,
                    "projectedBalance": 1450,
                    "date": "2026-12-21"
                  }
                }
              }
            ]
        """.trimIndent()
        val parsedCardDtos = wireJson.decodeFromString<List<CreditCardDto>>(cardsJson)

        // 4. Sample PUT /api/expenses/{id} reply with sinkingFund paidFromFund + rolledOver
        val markPaidReply = wireJson.parseToJsonElement(
            """
            {
              "sinkingFund": {
                "paidFromFund": {"goalId": "goal-sf-1", "goalName": "Car Insurance Fund", "amount": 500, "shortfall": 1000},
                "rolledOver": [{"goalId": "goal-sf-1", "dueDate": "2027-02-01", "targetAmount": 1500}]
              }
            }
            """.trimIndent()
        )

        // 5. Sample POST /api/credit-cards/{id}/pay reply with cardFunds
        val payCardReply = wireJson.parseToJsonElement(
            """
            {
              "cardFunds": [
                {"goalId": "goal-sf-1", "goalName": "Car Insurance Fund", "amount": 300},
                {"goalId": "goal-sf-2", "goalName": "Unused", "amount": 0}
              ]
            }
            """.trimIndent()
        )

        val api = object : StubApiService() {
            override suspend fun getSavingsGoals(): List<SavingsGoalDto> = parsedGoalDtos
            override suspend fun getOneOffBills(): List<OneOffBillDto> = parsedOneOffDtos
            override suspend fun getCreditCards(): List<CreditCardDto> = parsedCardDtos
            override suspend fun getSubscriptions(): JsonElement = wireJson.parseToJsonElement(
                """
                {
                  "subscriptions": [
                    {"id": "sub-1", "recurringGroupId": "rg-ins", "name": "Car Insurance", "cadence": "monthly", "latestAmount": 1500},
                    {"id": "sub-no-rg", "recurringGroupId": null, "name": "No Group", "cadence": "monthly", "latestAmount": 25}
                  ]
                }
                """.trimIndent()
            )
            override suspend fun updateExpense(
                id: String,
                request: UpdateExpenseRequest,
                dryRun: Int?
            ): JsonElement {
                updatedExpenses.add(id to request)
                return markPaidReply
            }
            override suspend fun payCreditCard(id: String, request: PayCreditCardRequest): JsonElement {
                payCardRequests.add(id to request)
                return payCardReply
            }
        }

        val sync = newSync(api)
        val snap = sync.fetchFullSnapshot(FinTrackSnapshot()).getOrThrow()

        // Verify Part 1: SavingsGoal + sinkingFund + effectiveTargetAmount fallback
        val goal = snap.savingsGoals.single()
        assertEquals("rg-ins", goal.linkedRecurringGroupId)
        assertEquals(0.0, goal.targetAmount, 0.001)
        assertEquals(1500.0, goal.effectiveTargetAmount, 0.001)
        val sf = goal.sinkingFund!!
        assertEquals("Car Insurance", sf.linkedBill?.title)
        assertEquals(1500.0, sf.targetAmount, 0.001)
        assertEquals(1000.0, sf.remaining, 0.001)
        assertEquals(1000.0, sf.monthly, 0.001)
        assertEquals(500.0, sf.saved, 0.001)
        assertFalse(sf.ready)
        assertFalse(sf.overdue)
        assertFalse(sf.done)
        assertEquals(400.0, sf.monthlyTransfer!!.amount, 0.001)
        assertEquals("2027-01-18", sf.monthlyTransfer!!.until)
        assertEquals(2, sf.monthlyTransfer!!.count)

        // Verify Part 2: monthly-transfer endpoint
        sync.setupGoalMonthlyTransfer("goal-sf-1").getOrThrow()
        assertEquals(listOf("goal-sf-1"), api.monthlyTransferGoalIds)

        // Verify Part 3: linkable bills (only subscriptions with recurringGroupId + one-off bills)
        val (repeating, oneOff) = sync.fetchLinkableBills().getOrThrow()
        assertEquals(1, repeating.size)
        assertEquals("rg-ins", repeating.first().recurringGroupId)
        assertTrue(repeating.first().displayLabel.contains("Car Insurance"))
        assertTrue(repeating.first().displayLabel.contains("monthly"))
        assertEquals(2, oneOff.size)
        assertEquals("bill-1", oneOff[0].oneOffBillId)
        assertNull(oneOff[0].recurringGroupId)
        assertEquals("rg-flight", oneOff[1].recurringGroupId)
        assertNull(oneOff[1].oneOffBillId)

        // Verify Part 3: explicit null on unlink and cleared target_amount on edit
        sync.upsertSavingsGoal(
            goal = goal,
            isNew = false,
            targetAmountOverride = null,
            linkedRecurringGroupId = null,
            linkedBillId = null,
            clearTargetAmount = true,
            clearLinkedRecurringGroupId = true
        ).getOrThrow()
        val editGoalJson = wireJson.parseToJsonElement(
            wireJson.encodeToString(api.updatedGoals.last().second)
        ).jsonObject
        assertEquals(JsonNull, editGoalJson["target_amount"])
        assertEquals(JsonNull, editGoalJson["linkedRecurringGroupId"])

        // Verify Part 4: markTransactionPaid with payFromGoalId + reply parsing
        val billTx = Transaction(
            id = "bill-tx-1",
            name = "Car Insurance",
            amount = 1500.0,
            type = TransactionType.EXPENSE,
            category = "Bills",
            date = "2027-01-01",
            isPaid = false,
            recurringGroupId = "rg-ins"
        )
        val paidRes = sync.markTransactionPaid(billTx, payFromGoalId = "goal-sf-1").getOrThrow()
        assertEquals("goal-sf-1", api.updatedExpenses.last().second.payFromGoalId)
        assertEquals(500.0, paidRes.paidFromFund!!.amount, 0.001)
        assertEquals(1000.0, paidRes.paidFromFund!!.shortfall, 0.001)
        assertEquals("2027-02-01", paidRes.rolledOver.first().dueDate)
        val msg = paidRes.formatSnackbarMessage()
        assertTrue(msg.contains("Paid $500.00 from Car Insurance Fund and $1,000.00 from Checking."))
        assertTrue(msg.contains("The fund now saves for"))

        // Verify zero-shortfall message format
        val fullFundMsg = MarkPaidSinkingFundResult(
            paidFromFund = PaidFromFundInfo("g1", "Insurance", 1500.0, 0.0)
        ).formatSnackbarMessage()
        assertEquals("Paid $1,500.00 from Insurance.", fullFundMsg)

        // Verify Part 5 & 6: CreditCard fundBills + statement + payCreditCard + scheduled payment
        val card = snap.creditCards.single()
        assertEquals(1, card.fundBills.size)
        assertEquals("b-card-1", card.fundBills.first().billId)
        assertEquals(300.0, card.fundBills.first().use, 0.001)
        assertEquals(800.0, card.statement!!.statementBalance, 0.001)
        assertEquals("tx-sched-1", card.statement!!.scheduledPayment!!.id)
        assertEquals(1200.0, card.statement!!.scheduledPayment!!.amount, 0.001)
        assertEquals(1450.0, card.statement!!.scheduledPayment!!.projectedBalance!!, 0.001)

        val payCardRes = sync.payCreditCard(
            cardId = "card-1",
            amount = 800.0,
            fundBills = listOf(PayCardFundBillSelection("b-card-1", useFund = true))
        ).getOrThrow()
        assertTrue(payCardRes.hasFundMoves)
        assertEquals(300.0, payCardRes.totalMoved, 0.001)
        assertEquals(1, api.payCardRequests.last().second.fundBills!!.size)

        // When fundBills is empty/null, omit fundBills from JSON
        sync.payCreditCard(cardId = "card-1", amount = 100.0, fundBills = emptyList()).getOrThrow()
        val payNoFundsJson = wireJson.parseToJsonElement(
            wireJson.encodeToString(api.payCardRequests.last().second)
        ).jsonObject
        assertFalse(payNoFundsJson.containsKey("fundBills"))

        // Verify Part 6: scheduled payment action payload
        sync.adjustScheduledCardPayment("card-1", "tx-sched-1", "statement").getOrThrow()
        assertEquals("tx-sched-1", api.scheduledCardPaymentRequests.last().second.transactionId)
        assertEquals("statement", api.scheduledCardPaymentRequests.last().second.pay)
    }

    @Test
    fun paySettings_decodesObjectIncomeNamesAndPreservesExpectedPay() {
        val wireJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }
        val rawReply = """
            {
              "paySeries": {"title": "paycheque", "label": "Paycheque", "cadence": "bi-weekly", "planningAmount": 2100},
              "payTitle": null,
              "incomeNames": [{"title": "paycheque", "label": "Paycheque", "count": 4, "lastDate": "2026-12-05", "cadence": "bi-weekly"}],
              "expectedPay": {"nextDate": "2026-12-24", "cadence": "bi-weekly", "amount": 2100},
              "expectedPayActive": false
            }
        """.trimIndent()

        val dto = wireJson.decodeFromString<PaySettingsDto>(rawReply)
        assertEquals(2100.0, dto.expectedPay!!.amount!!, 0.001)
        assertEquals("2026-12-24", dto.expectedPay.nextDate)
        assertEquals("bi-weekly", dto.expectedPay.cadence)

        val info = FinTrackParityParsers.extractPaySettingsInfo(dto)
        assertNull(info.payTitle)
        assertEquals(listOf("paycheque" to "Paycheque"), info.incomeNames)
    }

    @Test
    fun suggestRuleMatch_matchesWebsiteRulesExactly() {
        assertEquals("tim hortons", FinTrackParityParsers.suggestRuleMatch("TIM HORTONS #0001"))
        assertEquals("shell", FinTrackParityParsers.suggestRuleMatch("SHELL C12345"))
        assertEquals("amzn mktp", FinTrackParityParsers.suggestRuleMatch("AMZN MKTP CA*2X4"))
        assertEquals("pos purchase", FinTrackParityParsers.suggestRuleMatch("POS PURCHASE 1234"))
        assertEquals("tim's coffee", FinTrackParityParsers.suggestRuleMatch("TIM'S COFFEE"))
    }

    @Test
    fun formatError_prefersFirstDetailMessageOverGenericError() {
        val sync = newSync(StubApiService())

        fun httpErr(body: String): retrofit2.HttpException = retrofit2.HttpException(
            Response.error<JsonElement>(
                400,
                body.toResponseBody("application/json".toMediaType())
            )
        )

        val withDetailsObj = httpErr(
            """{"error":"Validation failed","details":[{"field":"amount","message":"Amount must be greater than 0"},{"field":"name","message":"Name required"}]}"""
        )
        assertEquals("Amount must be greater than 0", sync.formatError(withDetailsObj))

        val withEmptyDetails = httpErr(
            """{"error":"Validation failed","details":[]}"""
        )
        assertEquals("Validation failed", sync.formatError(withEmptyDetails))

        val withoutDetails = httpErr(
            """{"error":"Category is invalid"}"""
        )
        assertEquals("Category is invalid", sync.formatError(withoutDetails))
    }

    @Test
    fun subscriptions_yearlyWithNullNextDate_rollsForwardFromLastPaidAndSchedulesNewCharge() = runTest {
        val today = LocalDate.of(2026, 12, 18)
        val rawJson = Json.parseToJsonElement(
            """
            {
              "subscriptions": [
                {
                  "id": "rg-prime",
                  "recurringGroupId": "rg-prime",
                  "name": "Amazon Prime",
                  "category": "Subscription",
                  "cadence": "yearly",
                  "latestAmount": 99.0,
                  "nextDate": null,
                  "lastPaidDate": "2024-06-10",
                  "nextTransactionId": "tx-paid-2024",
                  "payingAccount": "Visa",
                  "isCreditCard": true,
                  "accountId": "card-visa"
                },
                {
                  "id": "rg-nodate",
                  "recurringGroupId": "rg-nodate",
                  "name": "Mystery Plan",
                  "category": "Subscription",
                  "cadence": "yearly",
                  "latestAmount": 50.0,
                  "nextDate": null,
                  "lastPaidDate": null,
                  "nextTransactionId": "tx-paid-unknown"
                }
              ]
            }
            """.trimIndent()
        )

        val subs = FinTrackParityParsers.parseServerSubscriptions(rawJson, today = today)
        assertEquals(2, subs.size)

        val prime = subs[0]
        assertEquals("rg-prime", prime.id)
        assertEquals("rg-prime", prime.recurringGroupId)
        assertFalse(prime.hasScheduledCharge)
        assertNull(prime.nextTransactionId)
        assertEquals("2024-06-10", prime.lastPaidDate)
        assertEquals("2027-06-10", prime.date)
        assertEquals("card-visa", prime.accountId)
        assertEquals(AccountType.CREDIT_CARD, prime.accountType)
        assertEquals(Recurrence.YEARLY, prime.recurrence)

        // Never falls back to today's date when both nextDate and lastPaidDate are null
        val noDate = subs[1]
        assertFalse(noDate.hasScheduledCharge)
        assertNull(noDate.nextTransactionId)
        assertEquals("", noDate.date)

        val paidLedgerTx = Transaction(
            id = "tx-paid-2024",
            name = "Amazon Prime",
            amount = 99.0,
            type = TransactionType.EXPENSE,
            category = "Subscription",
            date = "2024-06-10",
            accountId = "card-visa",
            accountName = "Visa",
            accountType = AccountType.CREDIT_CARD,
            isPaid = true,
            recurrence = Recurrence.YEARLY,
            recurringGroupId = "rg-prime"
        )

        assertNull(
            SubscriptionActionHelper.resolveMarkPaidTransactionId(
                subscription = prime,
                ledgerTransactions = listOf(paidLedgerTx),
                isServerSubscription = true
            )
        )

        val editPlan = SubscriptionActionHelper.resolveEditPlan(
            subscription = prime,
            ledgerTransactions = listOf(paidLedgerTx),
            isServerSubscription = true,
            today = today
        )
        assertTrue(editPlan is SubscriptionEditPlan.ScheduleNextCharge)
        val tpl = (editPlan as SubscriptionEditPlan.ScheduleNextCharge).template
        assertEquals("rg-prime", tpl.recurringGroupId)
        assertEquals("2027-06-10", tpl.date)
        assertEquals("card-visa", tpl.accountId)
        assertEquals(AccountType.CREDIT_CARD, tpl.accountType)
        assertEquals(Recurrence.YEARLY, tpl.recurrence)
        assertFalse(tpl.isPaid)

        // Saving creates a NEW unpaid expense with recurringGroupId, card, and recurrence
        val api = StubApiService()
        val sync = newSync(api)
        val newScheduledCharge = Transaction(
            id = "local-new-1",
            name = tpl.name,
            amount = tpl.amount,
            type = TransactionType.EXPENSE,
            category = tpl.category,
            date = tpl.date,
            accountId = tpl.accountId,
            accountName = tpl.accountName,
            accountType = tpl.accountType,
            isPaid = false,
            recurrence = tpl.recurrence,
            recurringGroupId = tpl.recurringGroupId,
            notes = tpl.notes,
            tags = tpl.tags
        )
        sync.upsertTransaction(newScheduledCharge, isNew = true).getOrThrow()

        assertEquals(1, api.createdExpenses.size)
        assertTrue(api.updatedExpenses.isEmpty())
        val created = api.createdExpenses.single()
        assertEquals("rg-prime", created.recurringGroupId)
        assertEquals("card-visa", created.creditCardId)
        assertEquals("yearly", created.recurrence)
        assertEquals("2027-06-10", created.dueDate)
        assertFalse(created.isPaid)

        // Stop Subscription still uses series id
        assertEquals("rg-prime", SubscriptionActionHelper.resolveSeriesCancelId(prime))
    }

    @Test
    fun subscriptions_monthlyWithNextDateSet_editsAndMarksPaidUsingNextTransactionIdPreservingFields() = runTest {
        val today = LocalDate.of(2026, 12, 18)
        val rawJson = Json.parseToJsonElement(
            """
            {
              "subscriptions": [
                {
                  "id": "rg-adobe",
                  "recurringGroupId": "rg-adobe",
                  "name": "Adobe CC",
                  "category": "Subscription",
                  "cadence": "monthly",
                  "latestAmount": 67.79,
                  "nextDate": "2027-01-15",
                  "lastPaidDate": "2026-12-15",
                  "nextTransactionId": "tx-next-42",
                  "payingAccount": "Amex Cobalt",
                  "isCreditCard": true,
                  "accountId": "card-amex"
                }
              ]
            }
            """.trimIndent()
        )

        val sub = FinTrackParityParsers.parseServerSubscriptions(rawJson, today = today).single()
        assertTrue(sub.hasScheduledCharge)
        assertEquals("tx-next-42", sub.nextTransactionId)
        assertEquals("2027-01-15", sub.date)
        assertEquals("2026-12-15", sub.lastPaidDate)
        assertEquals("rg-adobe", sub.recurringGroupId)

        val ledgerUpcomingTx = Transaction(
            id = "tx-next-42",
            name = "Adobe CC",
            amount = 67.79,
            type = TransactionType.EXPENSE,
            category = "Subscription",
            date = "2027-01-15",
            accountId = "card-amex",
            accountName = "Amex Cobalt",
            accountType = AccountType.CREDIT_CARD,
            isPaid = false,
            recurrence = Recurrence.MONTHLY,
            recurringGroupId = "rg-adobe",
            notes = "Work design suite",
            tags = listOf("work", "deductible"),
            isTaxExclusive = true,
            taxRate = 13.0,
            baseAmount = 59.99
        )

        assertEquals(
            "tx-next-42",
            SubscriptionActionHelper.resolveMarkPaidTransactionId(
                subscription = sub,
                ledgerTransactions = listOf(ledgerUpcomingTx),
                isServerSubscription = true
            )
        )

        val editPlan = SubscriptionActionHelper.resolveEditPlan(
            subscription = sub,
            ledgerTransactions = listOf(ledgerUpcomingTx),
            isServerSubscription = true,
            today = today
        )
        assertTrue(editPlan is SubscriptionEditPlan.EditScheduled)
        val target = (editPlan as SubscriptionEditPlan.EditScheduled).transaction
        assertEquals("tx-next-42", target.id)
        assertEquals("Work design suite", target.notes)
        assertEquals(listOf("work", "deductible"), target.tags)
        assertEquals("card-amex", target.accountId)
        assertEquals(AccountType.CREDIT_CARD, target.accountType)
        assertEquals(true, target.isTaxExclusive)
        assertEquals(13.0, target.taxRate!!, 0.001)
        assertEquals(59.99, target.baseAmount!!, 0.001)

        // Updating uses nextTransactionId (not series id) and keeps notes, tags, card, and tax
        val api = StubApiService()
        val sync = newSync(api)
        val edited = target.copy(date = "2027-01-20")
        sync.upsertTransaction(edited, isNew = false).getOrThrow()

        assertEquals(1, api.updatedExpenses.size)
        val (updatedId, req) = api.updatedExpenses.single()
        assertEquals("tx-next-42", updatedId)
        assertEquals("2027-01-20", req.dueDate)
        assertEquals("Work design suite", req.notes)
        assertEquals(listOf("work", "deductible"), req.tags)
        assertEquals("card-amex", req.creditCardId)
        assertEquals(true, req.isTaxExclusive)
        assertEquals(13.0, req.taxRate!!, 0.001)
        assertEquals(59.99, req.baseAmount!!, 0.001)
        assertEquals(59.99, req.amount!!, 0.001)

        // Stop Subscription still uses series id
        assertEquals("rg-adobe", SubscriptionActionHelper.resolveSeriesCancelId(sub))
    }

    @Test
    fun subscriptions_paidTransactionIsNeverUpdatedOrMarkedPaid() = runTest {
        val today = LocalDate.of(2026, 12, 18)
        val paidTx = Transaction(
            id = "tx-paid-99",
            name = "Domain Renewal",
            amount = 20.0,
            type = TransactionType.EXPENSE,
            category = "Subscription",
            date = "2026-12-01",
            accountId = "card-visa",
            accountName = "Visa",
            accountType = AccountType.CREDIT_CARD,
            isPaid = true,
            recurrence = Recurrence.YEARLY,
            recurringGroupId = "rg-domain"
        )

        // Case A: nextDate is null and server returns last paid tx id in nextTransactionId
        val nullNextDateJson = Json.parseToJsonElement(
            """
            {
              "subscriptions": [
                {
                  "id": "rg-domain",
                  "recurringGroupId": "rg-domain",
                  "name": "Domain Renewal",
                  "cadence": "yearly",
                  "latestAmount": 20.0,
                  "nextDate": null,
                  "lastPaidDate": "2026-12-01",
                  "nextTransactionId": "tx-paid-99"
                }
              ]
            }
            """.trimIndent()
        )
        val subNullNext = FinTrackParityParsers.parseServerSubscriptions(nullNextDateJson, today = today).single()
        assertNull(subNullNext.nextTransactionId)
        assertNull(
            SubscriptionActionHelper.resolveMarkPaidTransactionId(subNullNext, listOf(paidTx), isServerSubscription = true)
        )
        val planA = SubscriptionActionHelper.resolveEditPlan(subNullNext, listOf(paidTx), isServerSubscription = true, today = today)
        assertTrue(planA is SubscriptionEditPlan.ScheduleNextCharge)

        // Case B: even if nextDate were unexpectedly non-null while ledger shows nextTransactionId is already paid
        val staleNextDateSub = subNullNext.copy(
            date = "2027-12-01",
            hasScheduledCharge = true,
            nextTransactionId = "tx-paid-99"
        )
        assertNull(
            SubscriptionActionHelper.resolveMarkPaidTransactionId(staleNextDateSub, listOf(paidTx), isServerSubscription = true)
        )
        val planB = SubscriptionActionHelper.resolveEditPlan(staleNextDateSub, listOf(paidTx), isServerSubscription = true, today = today)
        assertTrue(planB is SubscriptionEditPlan.ScheduleNextCharge)
        assertFalse(planB is SubscriptionEditPlan.EditScheduled)
    }

    @Test
    fun subscriptions_editUnpaidTaxExclusive100To120At13Percent_savesBaseAmount120WithoutDividing() = runTest {
        val unpaidTaxExcl = Transaction(
            id = "tx-unpaid-tax-1",
            name = "Cloud Hosting",
            amount = 100.0,
            type = TransactionType.EXPENSE,
            category = "Subscription",
            date = "2027-01-15",
            accountId = "card-visa",
            accountName = "Visa",
            accountType = AccountType.CREDIT_CARD,
            isPaid = false,
            recurrence = Recurrence.MONTHLY,
            recurringGroupId = "rg-cloud",
            notes = "Prod servers",
            tags = listOf("infra"),
            isTaxExclusive = true,
            taxRate = 13.0,
            baseAmount = 100.0
        )

        val plan = SubscriptionEditPlan.EditScheduled(unpaidTaxExcl)
        assertEquals(100.0, SubscriptionActionHelper.editorInitialAmount(plan), 0.001)

        val edited = SubscriptionActionHelper.buildEditedTransaction(
            existing = unpaidTaxExcl,
            name = "Cloud Hosting",
            typedAmount = 120.0,
            category = "Subscription",
            date = "2027-01-15",
            accountId = "card-visa",
            accountName = "Visa",
            accountType = AccountType.CREDIT_CARD,
            isPaid = false,
            recurrence = Recurrence.MONTHLY,
            notes = "Prod servers"
        )

        assertEquals(true, edited.isTaxExclusive)
        assertEquals(13.0, edited.taxRate!!, 0.001)
        assertEquals(120.0, edited.baseAmount!!, 0.001)
        assertEquals(120.0, edited.amount, 0.001)

        val api = StubApiService()
        val sync = newSync(api)
        sync.upsertTransaction(edited, isNew = false).getOrThrow()

        assertEquals(1, api.updatedExpenses.size)
        val (updatedId, req) = api.updatedExpenses.single()
        assertEquals("tx-unpaid-tax-1", updatedId)
        assertEquals(true, req.isTaxExclusive)
        assertEquals(13.0, req.taxRate!!, 0.001)
        assertEquals(120.0, req.baseAmount!!, 0.001)
        assertEquals(120.0, req.amount!!, 0.001)
    }

    @Test
    fun subscriptions_scheduleNextFromPaid113TaxExclusiveBase100_createsBaseAmount100KeepingTaxSettings() = runTest {
        val today = LocalDate.of(2026, 12, 18)
        val rawJson = Json.parseToJsonElement(
            """
            {
              "subscriptions": [
                {
                  "id": "rg-hosting",
                  "recurringGroupId": "rg-hosting",
                  "name": "Annual Hosting",
                  "category": "Subscription",
                  "cadence": "yearly",
                  "latestAmount": 113.0,
                  "baseAmount": 100.0,
                  "isTaxExclusive": true,
                  "taxRate": 13.0,
                  "nextDate": null,
                  "lastPaidDate": "2026-01-10",
                  "nextTransactionId": "tx-paid-113",
                  "payingAccount": "Visa",
                  "isCreditCard": true,
                  "accountId": "card-visa"
                }
              ]
            }
            """.trimIndent()
        )

        val sub = FinTrackParityParsers.parseServerSubscriptions(rawJson, today = today).single()
        assertFalse(sub.hasScheduledCharge)
        assertNull(sub.nextTransactionId)
        assertEquals("2027-01-10", sub.date)
        assertEquals(113.0, sub.amount, 0.001)
        assertEquals(true, sub.isTaxExclusive)
        assertEquals(13.0, sub.taxRate!!, 0.001)
        assertEquals(100.0, sub.baseAmount!!, 0.001)

        val plan = SubscriptionActionHelper.resolveEditPlan(
            subscription = sub,
            ledgerTransactions = emptyList(),
            isServerSubscription = true,
            today = today
        )
        assertTrue(plan is SubscriptionEditPlan.ScheduleNextCharge)

        // Editor must show baseAmount (100.0), not the paid 113.0 total
        val shownAmount = SubscriptionActionHelper.editorInitialAmount(plan)
        assertEquals(100.0, shownAmount, 0.001)

        val tpl = (plan as SubscriptionEditPlan.ScheduleNextCharge).template
        val newCharge = SubscriptionActionHelper.buildScheduledChargeTransaction(
            template = tpl,
            name = tpl.name,
            typedAmount = shownAmount,
            category = tpl.category,
            date = tpl.date,
            accountId = tpl.accountId,
            accountName = tpl.accountName,
            accountType = tpl.accountType,
            recurrence = tpl.recurrence,
            notes = tpl.notes,
            newId = "local-new-tax"
        )

        val api = StubApiService()
        val sync = newSync(api)
        sync.upsertTransaction(newCharge, isNew = true).getOrThrow()

        assertEquals(1, api.createdExpenses.size)
        assertTrue(api.updatedExpenses.isEmpty())
        val created = api.createdExpenses.single()
        assertEquals("rg-hosting", created.recurringGroupId)
        assertEquals("card-visa", created.creditCardId)
        assertEquals("yearly", created.recurrence)
        assertEquals("2027-01-10", created.dueDate)
        assertFalse(created.isPaid)
        assertEquals(true, created.isTaxExclusive)
        assertEquals(13.0, created.taxRate!!, 0.001)
        assertEquals(100.0, created.baseAmount!!, 0.001)
        assertEquals(100.0, created.amount, 0.001)
    }

    @Test
    fun fetchFullSnapshot_populatesDashboardNetBalanceFromMonthlySummaryForCurrentMonth() = runTest {
        var requestedYear: Int? = null
        var requestedMonth: Int? = null
        val api = object : StubApiService() {
            override suspend fun getDashboard(year: Int?, month: Int?): DashboardResponseDto {
                requestedYear = year
                requestedMonth = month
                return DashboardResponseDto(
                    monthlySummary = MonthlySummaryDto(
                        previousMonthNetFlow = 520.00,
                        netFlow = -720.45
                    ),
                    checkingAccount = CheckingAccountDto(currentBalance = 4321.00),
                    balancesSummary = BalancesSummaryDto(checking = 4321.00, netWorth = 18500.00)
                )
            }
        }
        val sync = newSync(api)
        val expectedMonth = com.example.domain.FormatUtils.torontoYearMonth()

        val snapshot = sync.fetchFullSnapshot(FinTrackSnapshot()).getOrThrow()

        assertEquals(expectedMonth.year, requestedYear)
        assertEquals(expectedMonth.monthValue, requestedMonth)
        assertEquals(-200.45, snapshot.dashboardNetBalance!!, 0.0001)

        // When monthlySummary is missing, dashboardNetBalance must be null (never 0.0 or netWorth)
        val missingApi = object : StubApiService() {
            override suspend fun getDashboard(year: Int?, month: Int?): DashboardResponseDto =
                DashboardResponseDto(
                    monthlySummary = null,
                    checkingAccount = CheckingAccountDto(currentBalance = 4321.00),
                    balancesSummary = BalancesSummaryDto(checking = 4321.00, netWorth = 18500.00)
                )
        }
        val missingSnapshot = newSync(missingApi).fetchFullSnapshot(snapshot).getOrThrow()
        assertNull(missingSnapshot.dashboardNetBalance)
    }

    @Test
    fun fetchFullSnapshot_populatesAndPreservesServerMonthlyIncomeAndSpending() = runTest {
        val apiWithSummary = object : StubApiService() {
            override suspend fun getDashboard(year: Int?, month: Int?): DashboardResponseDto =
                DashboardResponseDto(
                    monthlySummary = MonthlySummaryDto(
                        totalIncome = 2100.00,
                        totalSpending = 1990.11,
                        previousMonthNetFlow = 300.00,
                        netFlow = 109.89
                    ),
                    checkingAccount = CheckingAccountDto(currentBalance = 2500.00)
                )

            override suspend fun getLedger(
                from: String?,
                to: String?,
                search: String?,
                needsReview: Boolean?
            ): LedgerResponseDto = LedgerResponseDto(
                rows = listOf(
                    LedgerRowDto(
                        id = "paid-exp",
                        name = "Rent & Food",
                        amount = 1990.11,
                        date = "2026-12-10",
                        type = "expense",
                        isPaid = true
                    ),
                    LedgerRowDto(
                        id = "future-bill",
                        name = "Gym",
                        amount = 204.64,
                        date = "2026-12-27",
                        type = "expense",
                        isPaid = false
                    ),
                    LedgerRowDto(
                        id = "paid-inc",
                        name = "Paycheque 1",
                        amount = 2100.00,
                        date = "2026-12-10",
                        type = "income",
                        isPaid = true
                    ),
                    LedgerRowDto(
                        id = "future-inc",
                        name = "Paycheque 2",
                        amount = 2100.00,
                        date = "2026-12-26",
                        type = "income",
                        isPaid = false
                    )
                )
            )
        }

        val dec2026 = java.time.YearMonth.of(2026, 12)
        val jan2027 = java.time.YearMonth.of(2027, 1)

        // 1) First sync in Dec 2026 with server summary -> takes exact server totals and records "2026-12"
        val firstSnapshot = newSync(apiWithSummary)
            .fetchFullSnapshot(FinTrackSnapshot(), currentMonth = dec2026)
            .getOrThrow()
        assertEquals(2100.00, firstSnapshot.dashboardMonthIncome!!, 0.0001)
        assertEquals(1990.11, firstSnapshot.dashboardMonthSpending!!, 0.0001)
        assertEquals("2026-12", firstSnapshot.dashboardMonthSummaryMonth)

        // 2) Subsequent sync in SAME month (Dec 2026) where monthlySummary is missing -> keeps saved Dec totals
        val apiMissingSummary = object : StubApiService() {
            override suspend fun getDashboard(year: Int?, month: Int?): DashboardResponseDto =
                DashboardResponseDto(
                    monthlySummary = null,
                    checkingAccount = CheckingAccountDto(currentBalance = 2500.00)
                )
        }
        val preservedSameMonth = newSync(apiMissingSummary)
            .fetchFullSnapshot(firstSnapshot, currentMonth = dec2026)
            .getOrThrow()
        assertEquals(2100.00, preservedSameMonth.dashboardMonthIncome!!, 0.0001)
        assertEquals(1990.11, preservedSameMonth.dashboardMonthSpending!!, 0.0001)
        assertEquals("2026-12", preservedSameMonth.dashboardMonthSummaryMonth)

        // 3) New month (Jan 2027) with missing summary -> clears Dec totals instead of reusing them
        val rolledOverMissing = newSync(apiMissingSummary)
            .fetchFullSnapshot(firstSnapshot, currentMonth = jan2027)
            .getOrThrow()
        assertNull(rolledOverMissing.dashboardMonthIncome)
        assertNull(rolledOverMissing.dashboardMonthSpending)
        assertNull(rolledOverMissing.dashboardMonthSummaryMonth)

        // 4) Old saved data without a month tag -> treated as not matching, does NOT carry over
        val legacyNoMonth = firstSnapshot.copy(dashboardMonthSummaryMonth = null)
        val legacyAfterMissing = newSync(apiMissingSummary)
            .fetchFullSnapshot(legacyNoMonth, currentMonth = dec2026)
            .getOrThrow()
        assertNull(legacyAfterMissing.dashboardMonthIncome)
        assertNull(legacyAfterMissing.dashboardMonthSpending)
        assertNull(legacyAfterMissing.dashboardMonthSummaryMonth)

        // 5) Successful refresh in Jan 2027 -> records "2027-01" and new Jan totals
        val apiJanSummary = object : StubApiService() {
            override suspend fun getDashboard(year: Int?, month: Int?): DashboardResponseDto =
                DashboardResponseDto(
                    monthlySummary = MonthlySummaryDto(
                        totalIncome = 1800.00,
                        totalSpending = 415.25,
                        previousMonthNetFlow = 109.89,
                        netFlow = 1384.75
                    ),
                    checkingAccount = CheckingAccountDto(currentBalance = 3900.00)
                )
        }
        val janSnapshot = newSync(apiJanSummary)
            .fetchFullSnapshot(firstSnapshot, currentMonth = jan2027)
            .getOrThrow()
        assertEquals(1800.00, janSnapshot.dashboardMonthIncome!!, 0.0001)
        assertEquals(415.25, janSnapshot.dashboardMonthSpending!!, 0.0001)
        assertEquals("2027-01", janSnapshot.dashboardMonthSummaryMonth)

        // 6) First-ever sync where monthlySummary is missing -> stays null, never sums ledger rows
        val neverLoadedSnapshot = newSync(apiMissingSummary)
            .fetchFullSnapshot(FinTrackSnapshot(), currentMonth = dec2026)
            .getOrThrow()
        assertNull(neverLoadedSnapshot.dashboardMonthIncome)
        assertNull(neverLoadedSnapshot.dashboardMonthSpending)
        assertNull(neverLoadedSnapshot.dashboardMonthSummaryMonth)
    }
}

