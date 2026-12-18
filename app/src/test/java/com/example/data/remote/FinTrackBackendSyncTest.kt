package com.example.data.remote

import com.example.data.model.CategoryBudget
import com.example.data.model.CategoryRule
import com.example.data.model.FinTrackSettings
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class FinTrackBackendSyncTest {

    private open class StubApiService : FinTrackApiService {
        var updatedPaychequeIds = mutableListOf<String>()
        var updatedExpenseIds = mutableListOf<String>()
        var restoredPaychequeIds = mutableListOf<String>()
        var restoredExpenseIds = mutableListOf<String>()

        override suspend fun getHealth(): HealthResponse = HealthResponse()
        override suspend fun login(request: LoginRequest): LoginResponse = LoginResponse("tok")
        override suspend fun signOutAll(): SignOutAllResponse = SignOutAllResponse()
        override suspend fun getDashboard(year: Int?, month: Int?): DashboardResponseDto =
            DashboardResponseDto(checkingAccount = CheckingAccountDto(currentBalance = 1500.0))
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
        override suspend fun createExpense(request: CreateExpenseRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun updateExpense(id: String, request: UpdateExpenseRequest): JsonElement {
            updatedExpenseIds.add(id)
            return JsonObject(emptyMap())
        }
        override suspend fun deleteExpense(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun restoreExpenses(request: RestoreExpensesRequest): JsonElement {
            restoredExpenseIds.addAll(request.ids)
            return JsonObject(emptyMap())
        }
        override suspend fun createPaycheque(request: CreatePaychequeRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun updatePaycheque(id: String, request: UpdatePaychequeRequest): JsonElement {
            updatedPaychequeIds.add(id)
            return JsonObject(emptyMap())
        }
        override suspend fun deletePaycheque(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun restorePaycheques(request: RestoreExpensesRequest): JsonElement {
            restoredPaychequeIds.addAll(request.ids)
            return JsonObject(emptyMap())
        }
        override suspend fun getCreditCards(): List<CreditCardDto> = emptyList()
        override suspend fun createCreditCard(request: CreateCreditCardRequest): CreditCardDto = error("unused")
        override suspend fun updateCreditCard(id: String, request: UpdateCreditCardRequest): CreditCardDto = error("unused")
        override suspend fun deleteCreditCard(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun payCreditCard(id: String, request: PaymentAmountRequest): CreditCardDto = error("unused")
        override suspend fun getDebts(): List<DebtDto> = emptyList()
        override suspend fun createDebt(request: CreateDebtRequest): DebtDto = error("unused")
        override suspend fun updateDebt(id: String, request: UpdateDebtRequest): DebtDto = error("unused")
        override suspend fun deleteDebt(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun payDebt(id: String, request: PaymentAmountRequest): DebtDto = error("unused")
        override suspend fun getSavingsGoals(): List<SavingsGoalDto> = emptyList()
        override suspend fun createSavingsGoal(request: CreateSavingsGoalRequest): SavingsGoalDto = error("unused")
        override suspend fun updateSavingsGoal(id: String, request: UpdateSavingsGoalRequest): SavingsGoalDto = error("unused")
        override suspend fun deleteSavingsGoal(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun contributeToSavingsGoal(id: String, request: PaymentAmountRequest): SavingsGoalDto = error("unused")
        override suspend fun reconcileAccount(id: String, request: ReconcileAccountRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun getBudgets(month: String?): List<BudgetDto> = emptyList()
        override suspend fun setBudget(category: String, request: SetBudgetRequest): BudgetDto = error("unused")
        override suspend fun deleteBudget(category: String): Response<Unit> = Response.success(Unit)
        override suspend fun getRules(): List<RuleDto> = emptyList()
        override suspend fun createRule(request: CreateRuleRequest): RuleDto = error("unused")
        override suspend fun updateRule(id: String, request: CreateRuleRequest): RuleDto = error("unused")
        override suspend fun deleteRule(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun cancelSubscription(seriesKey: String): JsonElement = JsonObject(emptyMap())
        override suspend fun getForecastBuffer(): ForecastBufferDto = ForecastBufferDto(300.0)
        override suspend fun setForecastBuffer(request: SetForecastBufferRequest): ForecastBufferDto = ForecastBufferDto(request.buffer)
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
    fun incomeMutations_routeToPaychequesEndpoints_andExpensesRouteToExpensesEndpoints() = runTest {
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
            date = "2026-05-01"
        )

        sync.upsertTransaction(income, isNew = false)
        sync.markTransactionPaid(income)
        sync.restoreTransaction(income)

        sync.upsertTransaction(expense, isNew = false)
        sync.markTransactionPaid(expense)
        sync.restoreTransaction(expense)

        assertEquals(listOf("inc-1", "inc-1"), api.updatedPaychequeIds)
        assertEquals(listOf("inc-1"), api.restoredPaychequeIds)
        assertEquals(listOf("exp-1", "exp-1"), api.updatedExpenseIds)
        assertEquals(listOf("exp-1"), api.restoredExpenseIds)
    }
}
