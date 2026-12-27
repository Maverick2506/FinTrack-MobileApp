package com.example.data

import com.example.data.model.FinTrackSettings
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.remote.AdjustToZeroRequest
import com.example.data.remote.BudgetDto
import com.example.data.remote.BulkDeleteExpensesRequest
import com.example.data.remote.CategorizeExpenseRequest
import com.example.data.remote.CategorizeExpenseResponse
import com.example.data.remote.ChatAdvisorRequest
import com.example.data.remote.ChatAdvisorResponse
import com.example.data.remote.CheckingAccountDto
import com.example.data.remote.ConfirmReviewRequest
import com.example.data.remote.CreateCreditCardRequest
import com.example.data.remote.CreateDebtRequest
import com.example.data.remote.CreateExpenseRequest
import com.example.data.remote.CreatePaychequeRequest
import com.example.data.remote.CreateRuleRequest
import com.example.data.remote.CreateSavingsGoalRequest
import com.example.data.remote.CreditCardDto
import com.example.data.remote.DashboardResponseDto
import com.example.data.remote.DebtDto
import com.example.data.remote.DebtInterestSettingDto
import com.example.data.remote.FinTrackApiService
import com.example.data.remote.FinTrackBackendSync
import com.example.data.remote.FinancialAdviceRequest
import com.example.data.remote.ForecastBufferDto
import com.example.data.remote.ForecastEstimateIncomeDto
import com.example.data.remote.HealthResponse
import com.example.data.remote.LedgerResponseDto
import com.example.data.remote.LedgerRowDto
import com.example.data.remote.LoginRequest
import com.example.data.remote.LoginResponse
import com.example.data.remote.MorningSummaryDto
import com.example.data.remote.OneOffBillDto
import com.example.data.remote.PayCreditCardRequest
import com.example.data.remote.PaySettingsDto
import com.example.data.remote.PaymentAmountRequest
import com.example.data.remote.ReconcileAccountRequest
import com.example.data.remote.RestoreExpensesRequest
import com.example.data.remote.RuleDto
import com.example.data.remote.SavingsGoalDto
import com.example.data.remote.ScheduledCardPaymentRequest
import com.example.data.remote.ServerForecastResponseDto
import com.example.data.remote.SetAiDailyCapRequest
import com.example.data.remote.SetBudgetRequest
import com.example.data.remote.SetExpectedPayRequest
import com.example.data.remote.SetForecastBufferRequest
import com.example.data.remote.SignOutAllResponse
import com.example.data.remote.UpdateCheckingRequest
import com.example.data.remote.UpdateCreditCardRequest
import com.example.data.remote.UpdateDebtRequest
import com.example.data.remote.UpdateExpenseRequest
import com.example.data.remote.UpdateSavingsGoalRequest
import com.example.ui.viewmodel.FinTrackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.nio.file.Files

class PendingSyncQueueTest {

    private open class QueueStubApi : FinTrackApiService {
        override suspend fun getHealth(): HealthResponse = HealthResponse()
        override suspend fun login(request: LoginRequest): LoginResponse = LoginResponse("tok")
        override suspend fun signOutAll(): SignOutAllResponse = SignOutAllResponse()
        override suspend fun getDashboard(year: Int?, month: Int?): DashboardResponseDto = DashboardResponseDto()
        override suspend fun getForecast(days: Int): ServerForecastResponseDto = ServerForecastResponseDto()
        override suspend fun updateChecking(request: UpdateCheckingRequest): CheckingAccountDto = CheckingAccountDto()
        override suspend fun getLedger(
            from: String?,
            to: String?,
            search: String?,
            needsReview: Boolean?
        ): LedgerResponseDto = LedgerResponseDto()
        override suspend fun getTrash(): List<LedgerRowDto> = emptyList()
        override suspend fun getPayees(): JsonElement = JsonObject(emptyMap())
        override suspend fun createExpense(request: CreateExpenseRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun updateExpense(
            id: String,
            request: UpdateExpenseRequest,
            dryRun: Int?
        ): JsonElement = JsonObject(emptyMap())
        override suspend fun deleteExpense(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun bulkDeleteExpenses(request: BulkDeleteExpensesRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun restoreExpenses(request: RestoreExpensesRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun endRecurringSeries(recurringGroupId: String, request: JsonObject): JsonElement = JsonObject(emptyMap())
        override suspend fun exportExpensesCsv(filters: Map<String, String>): Response<ResponseBody> =
            Response.success("".toResponseBody("text/csv".toMediaType()))
        override suspend fun createPaycheque(request: CreatePaychequeRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun confirmReviewRows(request: ConfirmReviewRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun getCreditCards(): List<CreditCardDto> = emptyList()
        override suspend fun createCreditCard(request: CreateCreditCardRequest): CreditCardDto = error("unused")
        override suspend fun updateCreditCard(id: String, request: UpdateCreditCardRequest): CreditCardDto = error("unused")
        override suspend fun deleteCreditCard(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun payCreditCard(id: String, request: PayCreditCardRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun adjustScheduledCardPayment(
            id: String,
            request: ScheduledCardPaymentRequest
        ): JsonElement = JsonObject(emptyMap())
        override suspend fun getDebts(): List<DebtDto> = emptyList()
        override suspend fun createDebt(request: CreateDebtRequest): DebtDto = error("unused")
        override suspend fun updateDebt(id: String, request: UpdateDebtRequest): DebtDto = error("unused")
        override suspend fun deleteDebt(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun payDebt(id: String, request: PaymentAmountRequest): DebtDto = error("unused")
        override suspend fun getSavingsGoals(): List<SavingsGoalDto> = emptyList()
        override suspend fun createSavingsGoal(request: CreateSavingsGoalRequest): SavingsGoalDto = error("unused")
        override suspend fun updateSavingsGoal(id: String, request: UpdateSavingsGoalRequest): SavingsGoalDto = error("unused")
        override suspend fun deleteSavingsGoal(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun getOneOffBills(): List<OneOffBillDto> = emptyList()
        override suspend fun contributeToSavingsGoal(id: String, request: PaymentAmountRequest): SavingsGoalDto = error("unused")
        override suspend fun setupGoalMonthlyTransfer(id: String, request: JsonObject): JsonElement = JsonObject(emptyMap())
        override suspend fun reconcileAccount(id: String, request: ReconcileAccountRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun getAccountDeleteImpact(id: String): JsonElement = JsonObject(emptyMap())
        override suspend fun accountFinalPayment(id: String, request: JsonObject): JsonElement = JsonObject(emptyMap())
        override suspend fun accountAdjustToZero(id: String, request: AdjustToZeroRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun getSubscriptions(): JsonElement = JsonObject(emptyMap())
        override suspend fun cancelSubscription(recurringGroupId: String): JsonElement = JsonObject(emptyMap())
        override suspend fun getSubscriptionSuggestions(): JsonElement = JsonObject(emptyMap())
        override suspend fun acceptSubscriptionSuggestion(id: String, request: JsonObject): JsonElement = JsonObject(emptyMap())
        override suspend fun dismissSubscriptionSuggestion(id: String, request: JsonObject): JsonElement = JsonObject(emptyMap())
        override suspend fun getMorningSummary(): Response<MorningSummaryDto> = Response.success<MorningSummaryDto>(204, null)
        override suspend fun getNetWorthHistory(months: Int): JsonElement = JsonObject(emptyMap())
        override suspend fun getMonthCloseReport(month: String): JsonElement = JsonObject(emptyMap())
        override suspend fun getMonthCloseCommentary(month: String): JsonElement = JsonObject(emptyMap())
        override suspend fun getRules(): List<RuleDto> = emptyList()
        override suspend fun createRule(request: CreateRuleRequest): RuleDto = error("unused")
        override suspend fun updateRule(id: String, request: CreateRuleRequest): RuleDto = error("unused")
        override suspend fun deleteRule(id: String): Response<Unit> = Response.success(Unit)
        override suspend fun getBudgets(month: String?): List<BudgetDto> = emptyList()
        override suspend fun setBudget(category: String, request: SetBudgetRequest): BudgetDto = error("unused")
        override suspend fun deleteBudget(category: String): Response<Unit> = Response.success(Unit)
        override suspend fun getForecastBuffer(): ForecastBufferDto = ForecastBufferDto()
        override suspend fun setForecastBuffer(request: SetForecastBufferRequest): ForecastBufferDto = ForecastBufferDto()
        override suspend fun getForecastEstimateIncome(): ForecastEstimateIncomeDto = ForecastEstimateIncomeDto()
        override suspend fun setForecastEstimateIncome(request: ForecastEstimateIncomeDto): ForecastEstimateIncomeDto = request
        override suspend fun getAiUsage(): JsonElement = JsonObject(emptyMap())
        override suspend fun setAiDailyCap(request: SetAiDailyCapRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun getPaySettings(): PaySettingsDto = PaySettingsDto()
        override suspend fun setPayTitle(request: JsonObject): JsonElement = JsonObject(emptyMap())
        override suspend fun setExpectedPay(request: SetExpectedPayRequest): JsonElement = JsonObject(emptyMap())
        override suspend fun clearExpectedPay(): Response<Unit> = Response.success(Unit)
        override suspend fun getDebtInterest(): DebtInterestSettingDto = DebtInterestSettingDto()
        override suspend fun setDebtInterest(request: DebtInterestSettingDto): DebtInterestSettingDto = request
        override suspend fun categorizeExpense(request: CategorizeExpenseRequest): CategorizeExpenseResponse = CategorizeExpenseResponse()
        override suspend fun chatAdvisor(request: ChatAdvisorRequest): ChatAdvisorResponse = ChatAdvisorResponse()
        override suspend fun getFinancialAdvice(request: FinancialAdviceRequest): JsonElement = JsonObject(emptyMap())
    }

    private fun newSync(api: FinTrackApiService): FinTrackBackendSync = FinTrackBackendSync(
        authStoreOrNull = null,
        clientOrNull = null,
        apiProvider = { api },
        ioDispatcher = Dispatchers.Unconfined
    )

    private fun tempQueueFile(): File {
        val dir = Files.createTempDirectory("pending_sync_test").toFile()
        dir.deleteOnExit()
        return File(dir, "queue.json")
    }

    private fun sampleExpenseItem(ref: String, label: String, queuedAt: Long): PendingSyncItem =
        PendingSyncItem(
            clientRef = ref,
            kind = "expense",
            label = label,
            amount = 12.50,
            queuedAt = queuedAt,
            localTransactionId = "local-$ref",
            expenseRequest = CreateExpenseRequest(
                name = label,
                amount = 12.50,
                category = "Food & Drink",
                dueDate = "2026-12-18",
                isPaid = true,
                clientRef = ref
            )
        )

    private fun httpError(code: Int, body: String): HttpException =
        HttpException(
            Response.error<JsonElement>(
                code,
                body.toResponseBody("application/json".toMediaType())
            )
        )

    @Test
    fun enqueue_sameClientRefTwice_keepsOneAndPreservesFifoOrder() {
        val file = tempQueueFile()
        val queue = PendingSyncQueue(file)

        assertTrue(queue.enqueue(sampleExpenseItem("ref-2", "Second", 200L)))
        assertTrue(queue.enqueue(sampleExpenseItem("ref-1", "First", 100L)))
        assertFalse(queue.enqueue(sampleExpenseItem("ref-1", "Duplicate", 300L)))

        val reloaded = PendingSyncQueue(file)
        assertEquals(listOf("ref-1", "ref-2"), reloaded.snapshot().map { it.clientRef })
        assertEquals("First", reloaded.snapshot().first().label)
    }

    @Test
    fun drain_stopsOnIOException_andKeepsOrder() = runTest {
        val queue = PendingSyncQueue(tempQueueFile())
        queue.enqueue(sampleExpenseItem("ref-1", "First", 100L))
        queue.enqueue(sampleExpenseItem("ref-2", "Second", 200L))

        val attempted = mutableListOf<String>()
        val api = object : QueueStubApi() {
            override suspend fun createExpense(request: CreateExpenseRequest): JsonElement {
                attempted.add(request.clientRef.orEmpty())
                throw IOException("offline")
            }
        }

        val report = PendingSyncCoordinator.drain(queue, newSync(api))

        assertEquals(listOf("ref-1"), attempted)
        assertTrue(report.stoppedByTransientError)
        assertTrue(report.synced.isEmpty())
        assertTrue(report.permanentFailures.isEmpty())
        assertEquals(listOf("ref-1", "ref-2"), queue.snapshot().map { it.clientRef })
    }

    @Test
    fun drain_400RemovesItemAndReportsIt_and500KeepsItemAndStops() = runTest {
        val queue = PendingSyncQueue(tempQueueFile())
        queue.enqueue(sampleExpenseItem("ref-ok", "Coffee", 100L))
        queue.enqueue(sampleExpenseItem("ref-400", "Bad Item", 200L))
        queue.enqueue(sampleExpenseItem("ref-500", "Server Glitch", 300L))
        queue.enqueue(sampleExpenseItem("ref-after", "Waiting", 400L))

        val sentRefs = mutableListOf<String>()
        val api = object : QueueStubApi() {
            override suspend fun createExpense(request: CreateExpenseRequest): JsonElement {
                sentRefs.add(request.clientRef.orEmpty())
                return when (request.clientRef) {
                    "ref-ok" -> JsonObject(emptyMap())
                    "ref-400" -> throw httpError(400, """{"error":"Category is invalid"}""")
                    "ref-500" -> throw httpError(500, """{"error":"Internal error"}""")
                    else -> JsonObject(emptyMap())
                }
            }
        }

        val report = PendingSyncCoordinator.drain(queue, newSync(api))

        assertEquals(listOf("ref-ok", "ref-400", "ref-500"), sentRefs)
        assertEquals(listOf("ref-ok"), report.synced.map { it.clientRef })
        assertEquals(1, report.permanentFailures.size)
        assertEquals(
            "Couldn't save \"Bad Item\" from the queue: Category is invalid",
            report.permanentFailures.first().second
        )
        assertTrue(report.stoppedByTransientError)
        assertEquals(listOf("ref-500", "ref-after"), queue.snapshot().map { it.clientRef })
    }

    @Test
    fun mergeRemotePreservingPending_dropsMatchedClientRefAndRemovesFromQueueWithoutResending() = runTest {
        val dir = Files.createTempDirectory("merge_pending_test").toFile().apply { deleteOnExit() }
        val queue = PendingSyncQueue(File(dir, "queue.json"))
        val repo = FinTrackRepository(
            storeFile = File(dir, "store.json"),
            ioDispatcher = Dispatchers.Unconfined
        )
        repo.replaceSnapshot(FinTrackSnapshot(settings = FinTrackSettings(checkingBalance = 1000.0)))

        val itemSynced = sampleExpenseItem("ref-synced", "Coffee", 100L)
        val itemStillPending = sampleExpenseItem("ref-still", "Lunch", 200L)
        queue.enqueue(itemSynced)
        queue.enqueue(itemStillPending)

        repo.upsertTransaction(
            tx = Transaction(
                id = itemSynced.localTransactionId!!,
                name = "Coffee",
                amount = 12.50,
                type = TransactionType.EXPENSE,
                category = "Food & Drink",
                date = "2026-12-18",
                isPaid = true,
                clientRef = "ref-synced"
            ),
            isNew = true
        )
        repo.upsertTransaction(
            tx = Transaction(
                id = itemStillPending.localTransactionId!!,
                name = "Lunch",
                amount = 12.50,
                type = TransactionType.EXPENSE,
                category = "Food & Drink",
                date = "2026-12-18",
                isPaid = true,
                clientRef = "ref-still"
            ),
            isNew = true
        )

        val sentRefs = mutableListOf<String>()
        val api = object : QueueStubApi() {
            override suspend fun getDashboard(year: Int?, month: Int?): DashboardResponseDto =
                DashboardResponseDto(checkingAccount = CheckingAccountDto(currentBalance = 987.50))

            override suspend fun getLedger(
                from: String?,
                to: String?,
                search: String?,
                needsReview: Boolean?
            ): LedgerResponseDto = LedgerResponseDto(
                rows = listOf(
                    LedgerRowDto(
                        id = "srv-coffee-1",
                        name = "Coffee",
                        amount = 12.50,
                        date = "2026-12-18",
                        type = "expense",
                        category = "Food & Drink",
                        isPaid = true,
                        clientRef = "ref-synced"
                    )
                )
            )

            override suspend fun createExpense(request: CreateExpenseRequest): JsonElement {
                sentRefs.add(request.clientRef.orEmpty())
                return JsonObject(emptyMap())
            }
        }

        val sync = newSync(api)
        val remote = sync.fetchFullSnapshot(repo.snapshot.value).getOrThrow()
        assertEquals("ref-synced", remote.transactions.single().clientRef)

        val removedAny = FinTrackViewModel.mergeRemotePreservingPending(
            remote = remote,
            pendingSyncQueue = queue,
            repository = repo
        )

        assertTrue(removedAny)
        assertEquals(listOf("ref-still"), queue.snapshot().map { it.clientRef })
        assertTrue(sentRefs.isEmpty())

        val mergedIds = repo.snapshot.value.transactions.map { it.id }
        assertTrue("srv-coffee-1" in mergedIds)
        assertTrue(itemStillPending.localTransactionId in mergedIds)
        assertFalse(itemSynced.localTransactionId in mergedIds)
        // Server balance (987.50) minus only the still-pending Lunch (12.50) = 975.00
        assertEquals(975.00, repo.snapshot.value.settings.checkingBalance, 0.001)

        // Subsequent drain must only send the remaining pending item, never ref-synced
        val drainReport = PendingSyncCoordinator.drain(queue, sync)
        assertEquals(listOf("ref-still"), sentRefs)
        assertEquals(listOf("ref-still"), drainReport.synced.map { it.clientRef })
        assertTrue(queue.snapshot().isEmpty())
    }
}
