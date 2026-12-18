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

class FinTrackBackendSyncTest {

    private open class StubApiService : FinTrackApiService {
        val createdExpenses = mutableListOf<CreateExpenseRequest>()
        val updatedExpenses = mutableListOf<Pair<String, UpdateExpenseRequest>>()
        val createdDebts = mutableListOf<CreateDebtRequest>()
        val updatedDebts = mutableListOf<Pair<String, UpdateDebtRequest>>()
        val createdGoals = mutableListOf<CreateSavingsGoalRequest>()
        val updatedGoals = mutableListOf<Pair<String, UpdateSavingsGoalRequest>>()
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
        override suspend fun getLedger(from: String?, to: String?, search: String?): LedgerResponseDto =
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
        override suspend fun createExpense(request: CreateExpenseRequest): JsonElement {
            createdExpenses.add(request)
            return JsonObject(emptyMap())
        }
        override suspend fun updateExpense(id: String, request: UpdateExpenseRequest): JsonElement {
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
        override suspend fun getCreditCards(): List<CreditCardDto> = emptyList()
        override suspend fun createCreditCard(request: CreateCreditCardRequest): CreditCardDto = error("unused")
        override suspend fun updateCreditCard(id: String, request: UpdateCreditCardRequest): CreditCardDto = error("unused")
        override suspend fun deleteCreditCard(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun payCreditCard(id: String, request: PaymentAmountRequest): CreditCardDto = error("unused")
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
        override suspend fun contributeToSavingsGoal(id: String, request: PaymentAmountRequest): SavingsGoalDto = error("unused")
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
        override suspend fun getPaySettings(): PaySettingsDto = PaySettingsDto()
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
            override suspend fun getLedger(from: String?, to: String?, search: String?): LedgerResponseDto =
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
}
