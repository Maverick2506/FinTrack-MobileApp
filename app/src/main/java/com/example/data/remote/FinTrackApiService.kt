package com.example.data.remote

import kotlinx.serialization.json.JsonElement
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit API contract matching https://github.com/Maverick2506/Fintrack-backend.
 * All paths are relative to `<host>/api/`.
 */
interface FinTrackApiService {

    // --- Health & Auth ---

    @GET("health")
    suspend fun getHealth(): HealthResponse

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @POST("auth/sign-out-all")
    suspend fun signOutAll(): SignOutAllResponse

    // --- Dashboard & Checking ---

    @GET("dashboard")
    suspend fun getDashboard(
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null
    ): DashboardResponseDto

    @PUT("checking")
    suspend fun updateChecking(@Body request: UpdateCheckingRequest): CheckingAccountDto

    // --- Transactions, Paycheques & Trash ---

    @GET("expenses/all")
    suspend fun getLedger(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null,
        @Query("search") search: String? = null
    ): LedgerResponseDto

    @GET("expenses/trash")
    suspend fun getTrash(): List<LedgerRowDto>

    @POST("expenses")
    suspend fun createExpense(@Body request: CreateExpenseRequest): JsonElement

    @PUT("expenses/{id}")
    suspend fun updateExpense(
        @Path("id") id: String,
        @Body request: UpdateExpenseRequest
    ): JsonElement

    @DELETE("expenses/{id}")
    suspend fun deleteExpense(@Path("id") id: String): Response<Unit>

    @POST("expenses/restore")
    suspend fun restoreExpenses(@Body request: RestoreExpensesRequest): JsonElement

    @POST("paycheques")
    suspend fun createPaycheque(@Body request: CreatePaychequeRequest): JsonElement

    // TODO(verify backend): Confirm PUT /api/paycheques/{id} route & response on backend
    @PUT("paycheques/{id}")
    suspend fun updatePaycheque(
        @Path("id") id: String,
        @Body request: UpdatePaychequeRequest
    ): JsonElement

    @DELETE("paycheques/{id}")
    suspend fun deletePaycheque(@Path("id") id: String): Response<Unit>

    // TODO(verify backend): Confirm POST /api/paycheques/restore route & payload on backend
    @POST("paycheques/restore")
    suspend fun restorePaycheques(@Body request: RestoreExpensesRequest): JsonElement

    // --- Credit Cards ---

    @GET("credit-cards")
    suspend fun getCreditCards(): List<CreditCardDto>

    @POST("credit-cards")
    suspend fun createCreditCard(@Body request: CreateCreditCardRequest): CreditCardDto

    @PUT("credit-cards/{id}")
    suspend fun updateCreditCard(
        @Path("id") id: String,
        @Body request: UpdateCreditCardRequest
    ): CreditCardDto

    @DELETE("credit-cards/{id}")
    suspend fun deleteCreditCard(@Path("id") id: String): Response<Unit>

    @POST("credit-cards/{id}/pay")
    suspend fun payCreditCard(
        @Path("id") id: String,
        @Body request: PaymentAmountRequest
    ): CreditCardDto

    // --- Debts ---

    @GET("debts")
    suspend fun getDebts(): List<DebtDto>

    @POST("debts")
    suspend fun createDebt(@Body request: CreateDebtRequest): DebtDto

    @PUT("debts/{id}")
    suspend fun updateDebt(
        @Path("id") id: String,
        @Body request: UpdateDebtRequest
    ): DebtDto

    @DELETE("debts/{id}")
    suspend fun deleteDebt(@Path("id") id: String): Response<Unit>

    @POST("debts/{id}/pay")
    suspend fun payDebt(
        @Path("id") id: String,
        @Body request: PaymentAmountRequest
    ): DebtDto

    // --- Savings Goals ---

    @GET("savings-goals")
    suspend fun getSavingsGoals(): List<SavingsGoalDto>

    @POST("savings-goals")
    suspend fun createSavingsGoal(@Body request: CreateSavingsGoalRequest): SavingsGoalDto

    @PUT("savings-goals/{id}")
    suspend fun updateSavingsGoal(
        @Path("id") id: String,
        @Body request: UpdateSavingsGoalRequest
    ): SavingsGoalDto

    @DELETE("savings-goals/{id}")
    suspend fun deleteSavingsGoal(@Path("id") id: String): Response<Unit>

    @POST("savings-goals/{id}/contribute")
    suspend fun contributeToSavingsGoal(
        @Path("id") id: String,
        @Body request: PaymentAmountRequest
    ): SavingsGoalDto

    // --- Account Reconcile ---

    @POST("accounts/{id}/reconcile")
    suspend fun reconcileAccount(
        @Path("id") id: String,
        @Body request: ReconcileAccountRequest
    ): JsonElement

    // --- Subscriptions ---

    @POST("subscriptions/{recurringGroupId}/cancel")
    suspend fun cancelSubscription(
        @Path("recurringGroupId") recurringGroupId: String
    ): JsonElement

    // --- Rules & Budgets ---

    @GET("rules")
    suspend fun getRules(): List<RuleDto>

    @POST("rules")
    suspend fun createRule(@Body request: CreateRuleRequest): RuleDto

    @PUT("rules/{id}")
    suspend fun updateRule(
        @Path("id") id: String,
        @Body request: CreateRuleRequest
    ): RuleDto

    @DELETE("rules/{id}")
    suspend fun deleteRule(@Path("id") id: String): Response<Unit>

    @GET("budgets")
    suspend fun getBudgets(@Query("month") month: String? = null): List<BudgetDto>

    @PUT("budgets/{category}")
    suspend fun setBudget(
        @Path("category") category: String,
        @Body request: SetBudgetRequest
    ): BudgetDto

    @DELETE("budgets/{category}")
    suspend fun deleteBudget(@Path("category") category: String): Response<Unit>

    // --- Settings ---

    @GET("settings/forecast-buffer")
    suspend fun getForecastBuffer(): ForecastBufferDto

    @PUT("settings/forecast-buffer")
    suspend fun setForecastBuffer(@Body request: SetForecastBufferRequest): ForecastBufferDto

    @GET("settings/pay")
    suspend fun getPaySettings(): PaySettingsDto

    @PUT("settings/expected-pay")
    suspend fun setExpectedPay(@Body request: SetExpectedPayRequest): JsonElement

    @DELETE("settings/expected-pay")
    suspend fun clearExpectedPay(): Response<Unit>

    @GET("settings/debt-interest")
    suspend fun getDebtInterest(): DebtInterestSettingDto

    @PUT("settings/debt-interest")
    suspend fun setDebtInterest(@Body request: DebtInterestSettingDto): DebtInterestSettingDto

    // --- Backend Gemini AI Endpoints ---

    @POST("categorize-expense")
    suspend fun categorizeExpense(@Body request: CategorizeExpenseRequest): CategorizeExpenseResponse

    @POST("chat-advisor")
    suspend fun chatAdvisor(@Body request: ChatAdvisorRequest): ChatAdvisorResponse

    @POST("financial-advice")
    suspend fun getFinancialAdvice(@Body request: FinancialAdviceRequest): JsonElement
}
