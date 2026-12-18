package com.example.data.remote

import com.example.data.model.AccountType
import com.example.data.model.CategoryRule
import com.example.data.model.CreditCard
import com.example.data.model.Debt
import com.example.data.model.Recurrence
import com.example.data.model.SavingsGoal
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Drives every backend write through the real FinTrackBackendSync -> Retrofit -> OkHttp stack
 * against a local fake server (no real backend, no real data), checks the method and path of each
 * request, and writes the captured requests to build/api-contract/requests.json so they can be
 * validated against the backend's own request schemas.
 */
class ApiContractCaptureTest {

    private lateinit var server: MockWebServer
    private lateinit var sync: FinTrackBackendSync
    private val captured = mutableListOf<Pair<String, RecordedRequest>>()

    // Same settings as FinTrackRemoteClient.json: they control which fields are sent.
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.method == "DELETE") MockResponse().setResponseCode(204)
                else MockResponse().setResponseCode(200).setBody("{}")
        }
        server.start()
        val service = Retrofit.Builder()
            .baseUrl(server.url("/api/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(FinTrackApiService::class.java)
        sync = FinTrackBackendSync(
            authStoreOrNull = null,
            clientOrNull = null,
            apiProvider = { service },
            ioDispatcher = Dispatchers.Unconfined
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private suspend fun call(label: String, block: suspend () -> Unit): RecordedRequest {
        runCatching { block() }
        val req = requireNotNull(server.takeRequest(2, TimeUnit.SECONDS)) { "$label sent no request" }
        captured += label to req
        return req
    }

    private fun body(req: RecordedRequest): JsonObject =
        json.parseToJsonElement(req.body.clone().readUtf8()).jsonObject

    private val expense = Transaction(
        id = "11111111-1111-4111-8111-111111111111", name = "Groceries", amount = 45.5, type = TransactionType.EXPENSE,
        category = "Food & Drink", date = "2026-12-18", isPaid = true,
        notes = "weekly shop", tags = listOf("food")
    )
    private val cardExpense = expense.copy(
        id = "22222222-2222-4222-8222-222222222222", accountId = "44444444-4444-4444-8444-444444444444", accountName = "Visa", accountType = AccountType.CREDIT_CARD
    )
    private val income = Transaction(
        id = "33333333-3333-4333-8333-333333333333", name = "Paycheque", amount = 2100.0, type = TransactionType.INCOME,
        category = "Income", date = "2026-12-19", isPaid = false, recurrence = Recurrence.BI_WEEKLY
    )
    private val card = CreditCard(id = "44444444-4444-4444-8444-444444444444", name = "Visa", currentBalance = 300.0, creditLimit = 5000.0, dueDate = "2026-12-28", statementDay = 3)
    private val debt = Debt(id = "55555555-5555-4555-8555-555555555555", name = "Car loan", totalAmount = 12000.0, totalRemaining = 8000.0, monthlyPayment = 350.0, interestRate = 6.5)
    private val goal = SavingsGoal(id = "66666666-6666-4666-8666-666666666666", name = "Emergency", currentAmount = 1000.0, targetAmount = 5000.0, targetDate = "2027-06-30")

    @Test
    fun everyWrite_hitsAnExistingRoute_andIsCapturedForSchemaCheck() = runTest {
        // Transactions
        call("createExpense") { sync.upsertTransaction(expense, isNew = true) }
        call("createCardExpense") { sync.upsertTransaction(cardExpense, isNew = true) }
        call("createIncome") { sync.upsertTransaction(income, isNew = true) }.also {
            assertEquals("POST", it.method); assertEquals("/api/paycheques", it.path)
        }
        call("editExpense") { sync.upsertTransaction(expense, isNew = false) }.also {
            assertEquals("PUT", it.method); assertEquals("/api/expenses/11111111-1111-4111-8111-111111111111", it.path)
            val b = body(it)
            assertEquals("2026-12-18", b["due_date"]?.jsonPrimitive?.content)
            assertFalse("expense edit must not send payment_date", "payment_date" in b)
        }
        call("editIncome") { sync.upsertTransaction(income, isNew = false) }.also {
            assertEquals("PUT", it.method); assertEquals("/api/expenses/33333333-3333-4333-8333-333333333333", it.path)
            val b = body(it)
            assertEquals("2026-12-19", b["payment_date"]?.jsonPrimitive?.content)
            assertFalse("income edit must not send due_date", "due_date" in b)
        }
        call("markIncomePaid") { sync.markTransactionPaid(income) }.also {
            assertEquals("PUT", it.method); assertEquals("/api/expenses/33333333-3333-4333-8333-333333333333", it.path)
            assertEquals("true", body(it)["is_paid"]?.jsonPrimitive?.content)
        }
        call("deleteIncome") { sync.softDeleteTransaction(income) }.also {
            assertEquals("DELETE", it.method); assertEquals("/api/expenses/33333333-3333-4333-8333-333333333333", it.path)
        }
        call("restoreIncome") { sync.restoreTransaction(income) }.also {
            assertEquals("POST", it.method); assertEquals("/api/expenses/restore", it.path)
        }
        call("cancelSubscription") { sync.cancelSubscription(income.copy(recurringGroupId = "88888888-8888-4888-8888-888888888888")) }.also {
            assertEquals("/api/subscriptions/88888888-8888-4888-8888-888888888888/cancel", it.path)
        }
        call("syncChecking") { sync.syncCheckingBalance(1234.56) }

        // Credit cards
        call("createCard") { sync.upsertCreditCard(card, isNew = true) }
        call("updateCard") { sync.upsertCreditCard(card, isNew = false) }
        call("payCard") { sync.payCreditCard("44444444-4444-4444-8444-444444444444", 150.0) }
        call("reconcileCard") { sync.reconcileAccount("44444444-4444-4444-8444-444444444444", 275.0) }
        call("deleteCard") { sync.deleteCreditCard("44444444-4444-4444-8444-444444444444") }

        // Debts
        call("createDebt") { sync.upsertDebt(debt, isNew = true) }
        call("updateDebt") { sync.upsertDebt(debt, isNew = false) }
        call("payDebt") { sync.payDebt("55555555-5555-4555-8555-555555555555", 350.0) }
        call("deleteDebt") { sync.deleteDebt("55555555-5555-4555-8555-555555555555") }
        call("debtInterest") { sync.toggleDebtInterest(false) }

        // Savings goals
        call("createGoal") { sync.upsertSavingsGoal(goal, isNew = true) }
        call("updateGoal") { sync.upsertSavingsGoal(goal, isNew = false) }
        call("contributeGoal") { sync.contributeToGoal("66666666-6666-4666-8666-666666666666", 100.0) }
        call("deleteGoal") { sync.deleteSavingsGoal("66666666-6666-4666-8666-666666666666") }

        // Budgets, rules, settings
        call("saveBudget") { sync.saveBudget("Food & Drink", 600.0) }
        call("deleteBudget") { sync.deleteBudget("Food & Drink") }
        call("createRule") { sync.upsertRule(CategoryRule("77777777-7777-4777-8777-777777777777", "costco", "Food & Drink", "Visa"), listOf(card), isNew = true) }
        call("updateRule") { sync.upsertRule(CategoryRule("77777777-7777-4777-8777-777777777777", "costco", "Food & Drink"), listOf(card), isNew = false) }
        call("deleteRule") { sync.deleteRule("77777777-7777-4777-8777-777777777777") }
        call("forecastBuffer") { sync.updateForecastBuffer(250.0) }
        call("setExpectedPay") { sync.updateExpectedPay(2100.0, Recurrence.BI_WEEKLY, "2027-01-02") }
        call("clearExpectedPay") { sync.updateExpectedPay(null, Recurrence.BI_WEEKLY, null) }

        // Auth + AI
        call("login") { sync.login("hunter2") }
        call("signOutAll") { sync.signOutAllDevices() }
        call("categorize") { sync.categorizeExpense("Costco run") }
        call("chatAdvisor") { sync.askAdvisor("How am I doing?", listOf(AdvisorMessage("m1", true, "hi"), AdvisorMessage("m2", false, "hello"))) }
        call("financialAdvice") { sync.fetchFinancialAdvice(force = true) }

        writeCaptured()
        assertTrue(captured.size >= 35)
    }

    private fun writeCaptured() {
        val out = JsonArray(captured.map { (label, req) ->
            val raw = req.body.clone().readUtf8()
            JsonObject(
                mapOf(
                    "label" to JsonPrimitive(label),
                    "method" to JsonPrimitive(req.method),
                    "path" to JsonPrimitive(req.path?.substringBefore('?')),
                    "body" to (if (raw.isBlank()) JsonNull else json.parseToJsonElement(raw))
                )
            )
        })
        val file = File("build/api-contract/requests.json")
        file.parentFile?.mkdirs()
        file.writeText(json.encodeToString(JsonElement.serializer(), out))
    }
}
