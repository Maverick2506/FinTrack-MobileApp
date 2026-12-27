package com.example.data.remote

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap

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

    // --- Dashboard, Forecast & Checking ---

    @GET("dashboard")
    suspend fun getDashboard(
        @Query("year") year: Int? = null,
        @Query("month") month: Int? = null
    ): DashboardResponseDto

    @GET("forecast")
    suspend fun getForecast(
        @Query("days") days: Int = 60
    ): ServerForecastResponseDto

    @PUT("checking")
    suspend fun updateChecking(@Body request: UpdateCheckingRequest): CheckingAccountDto

    // --- Transactions, Paycheques & Trash ---

    @GET("expenses/all")
    suspend fun getLedger(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null,
        @Query("search") search: String? = null,
        @Query("needsReview") needsReview: Boolean? = null
    ): LedgerResponseDto

    @GET("expenses/trash")
    suspend fun getTrash(): List<LedgerRowDto>

    @GET("expenses/payees")
    suspend fun getPayees(): JsonElement

    @POST("expenses")
    suspend fun createExpense(@Body request: CreateExpenseRequest): JsonElement

    @PUT("expenses/{id}")
    suspend fun updateExpense(
        @Path("id") id: String,
        @Body request: UpdateExpenseRequest,
        @Query("dryRun") dryRun: Int? = null
    ): JsonElement

    @DELETE("expenses/{id}")
    suspend fun deleteExpense(@Path("id") id: String): Response<Unit>

    @POST("expenses/bulk-delete")
    suspend fun bulkDeleteExpenses(@Body request: BulkDeleteExpensesRequest): JsonElement

    @POST("expenses/restore")
    suspend fun restoreExpenses(@Body request: RestoreExpensesRequest): JsonElement

    @POST("recurring/{recurringGroupId}/end")
    suspend fun endRecurringSeries(
        @Path("recurringGroupId") recurringGroupId: String,
        @Body request: JsonObject = JsonObject(emptyMap())
    ): JsonElement

    @Headers("Accept: text/csv, */*")
    @GET("expenses/export.csv")
    suspend fun exportExpensesCsv(
        @QueryMap filters: Map<String, String> = emptyMap()
    ): Response<ResponseBody>

    @POST("paycheques")
    suspend fun createPaycheque(@Body request: CreatePaychequeRequest): JsonElement

    @POST("import/review/confirm")
    suspend fun confirmReviewRows(@Body request: ConfirmReviewRequest): JsonElement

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
        @Body request: PayCreditCardRequest
    ): JsonElement

    @POST("credit-cards/{id}/scheduled-payment")
    suspend fun adjustScheduledCardPayment(
        @Path("id") id: String,
        @Body request: ScheduledCardPaymentRequest
    ): JsonElement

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

    @GET("savings-goals/one-off-bills")
    suspend fun getOneOffBills(): List<OneOffBillDto>

    @POST("savings-goals/{id}/contribute")
    suspend fun contributeToSavingsGoal(
        @Path("id") id: String,
        @Body request: PaymentAmountRequest
    ): SavingsGoalDto

    @POST("savings-goals/{id}/monthly-transfer")
    suspend fun setupGoalMonthlyTransfer(
        @Path("id") id: String,
        @Body request: JsonObject = JsonObject(emptyMap())
    ): JsonElement

    // --- Account Reconcile & Close Flow ---

    @POST("accounts/{id}/reconcile")
    suspend fun reconcileAccount(
        @Path("id") id: String,
        @Body request: ReconcileAccountRequest
    ): JsonElement

    @GET("accounts/{id}/delete-impact")
    suspend fun getAccountDeleteImpact(@Path("id") id: String): JsonElement

    @POST("accounts/{id}/final-payment")
    suspend fun accountFinalPayment(
        @Path("id") id: String,
        @Body request: JsonObject = JsonObject(emptyMap())
    ): JsonElement

    @POST("accounts/{id}/adjust-to-zero")
    suspend fun accountAdjustToZero(
        @Path("id") id: String,
        @Body request: AdjustToZeroRequest
    ): JsonElement

    // --- Subscriptions & Alerts ---

    @GET("subscriptions")
    suspend fun getSubscriptions(): JsonElement

    @POST("subscriptions/{recurringGroupId}/cancel")
    suspend fun cancelSubscription(
        @Path("recurringGroupId") recurringGroupId: String
    ): JsonElement

    @GET("alerts/subscription-suggestions")
    suspend fun getSubscriptionSuggestions(): JsonElement

    @POST("alerts/subscription-suggestions/{id}/accept")
    suspend fun acceptSubscriptionSuggestion(
        @Path("id") id: String,
        @Body request: JsonObject = JsonObject(emptyMap())
    ): JsonElement

    @POST("alerts/subscription-suggestions/{id}/dismiss")
    suspend fun dismissSubscriptionSuggestion(
        @Path("id") id: String,
        @Body request: JsonObject = JsonObject(emptyMap())
    ): JsonElement

    @GET("alerts/morning")
    suspend fun getMorningSummary(): Response<MorningSummaryDto>

    // --- Net Worth History & Month-End Reports ---

    @GET("net-worth-history")
    suspend fun getNetWorthHistory(
        @Query("months") months: Int = 12
    ): JsonElement

    @GET("reports/month-close")
    suspend fun getMonthCloseReport(
        @Query("month") month: String
    ): JsonElement

    @GET("reports/month-close/commentary")
    suspend fun getMonthCloseCommentary(
        @Query("month") month: String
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

    @GET("settings/forecast-estimate-income")
    suspend fun getForecastEstimateIncome(): ForecastEstimateIncomeDto

    @PUT("settings/forecast-estimate-income")
    suspend fun setForecastEstimateIncome(@Body request: ForecastEstimateIncomeDto): ForecastEstimateIncomeDto

    @GET("settings/ai-usage")
    suspend fun getAiUsage(): JsonElement

    @PUT("settings/ai-daily-cap")
    suspend fun setAiDailyCap(@Body request: SetAiDailyCapRequest): JsonElement

    @GET("settings/pay")
    suspend fun getPaySettings(): PaySettingsDto

    @PUT("settings/pay-title")
    suspend fun setPayTitle(@Body request: JsonObject): JsonElement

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
