package com.example.data.remote

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Sequelize on PostgreSQL (Neon) serializes DECIMAL columns as JSON strings (e.g. "642.80"),
 * while SQLite serializes them as numbers (642.8). This serializer decodes both seamlessly.
 */
object FlexibleDoubleSerializer : KSerializer<Double> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FlexibleDouble", PrimitiveKind.DOUBLE)

    override fun serialize(encoder: Encoder, value: Double) {
        encoder.encodeDouble(value)
    }

    override fun deserialize(decoder: Decoder): Double {
        if (decoder is JsonDecoder) {
            val elem = decoder.decodeJsonElement()
            if (elem is JsonNull) return 0.0
            if (elem is JsonPrimitive) {
                return elem.doubleOrNull ?: elem.content.toDoubleOrNull() ?: 0.0
            }
            return 0.0
        }
        return decoder.decodeDouble()
    }
}

object NullableFlexibleDoubleSerializer : KSerializer<Double?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("NullableFlexibleDouble", PrimitiveKind.DOUBLE)

    override fun serialize(encoder: Encoder, value: Double?) {
        if (value == null) encoder.encodeDouble(0.0) else encoder.encodeDouble(value)
    }

    override fun deserialize(decoder: Decoder): Double? {
        if (decoder is JsonDecoder) {
            val elem = decoder.decodeJsonElement()
            if (elem is JsonNull) return null
            if (elem is JsonPrimitive) {
                val raw = elem.content.trim()
                if (raw.isEmpty() || raw.equals("null", ignoreCase = true)) return null
                return elem.doubleOrNull ?: raw.toDoubleOrNull()
            }
            return null
        }
        return runCatching { decoder.decodeDouble() }.getOrNull()
    }
}

/**
 * Decodes an optional identifier that may arrive as a JSON number (e.g. 42) or string ("42"),
 * returning null on missing, null, or non-primitive values without failing deserialization.
 */
object NullableFlexibleIdSerializer : KSerializer<String?> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("NullableFlexibleId", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: String?) {
        if (value == null) {
            if (encoder is JsonEncoder) encoder.encodeJsonElement(JsonNull) else encoder.encodeString("")
        } else {
            encoder.encodeString(value)
        }
    }

    override fun deserialize(decoder: Decoder): String? {
        if (decoder is JsonDecoder) {
            val elem = decoder.decodeJsonElement()
            if (elem is JsonNull) return null
            if (elem is JsonPrimitive) {
                val raw = elem.content.trim()
                if (raw.isEmpty() || raw.equals("null", ignoreCase = true)) return null
                return raw
            }
            return null
        }
        return runCatching { decoder.decodeString() }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    }
}

@Serializable
data class HealthResponse(
    val status: String = "ok",
    val ai: Boolean = false
)

@Serializable
data class LoginRequest(
    val password: String
)

@Serializable
data class LoginResponse(
    val token: String
)

@Serializable
data class SignOutAllResponse(
    val signedOut: Boolean = true,
    val tokenVersion: Int = 0
)

@Serializable
data class ApiErrorResponse(
    val error: String? = null,
    val message: String? = null,
    val details: List<JsonElement>? = null
) {
    fun firstDetailMessage(): String? {
        val first = details?.firstOrNull() ?: return null
        return when (first) {
            is JsonObject -> (first["message"] as? JsonPrimitive)
                ?.contentOrNull
                ?.takeIf { it.isNotBlank() }
            is JsonPrimitive -> first.contentOrNull?.takeIf { it.isNotBlank() }
            else -> null
        }
    }

    fun bestMessage(): String? =
        firstDetailMessage()
            ?: error?.takeIf { it.isNotBlank() }
            ?: message?.takeIf { it.isNotBlank() }
}

// --- Dashboard & Checking ---

@Serializable
data class DashboardResponseDto(
    val monthlySummary: MonthlySummaryDto? = null,
    val checkingAccount: CheckingAccountDto? = null,
    val balancesSummary: BalancesSummaryDto? = null
)

@Serializable
data class MonthlySummaryDto(
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val totalIncome: Double? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val totalSpending: Double? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val netFlow: Double? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val previousMonthNetFlow: Double? = null
)

@Serializable
data class CheckingAccountDto(
    val id: String = "checking",
    val name: String = "Primary Checking",
    @Serializable(with = FlexibleDoubleSerializer::class) val initialBalance: Double = 0.0,
    @Serializable(with = FlexibleDoubleSerializer::class) val currentBalance: Double = 0.0
)

@Serializable
data class BalancesSummaryDto(
    @Serializable(with = FlexibleDoubleSerializer::class) val checking: Double = 0.0,
    @Serializable(with = FlexibleDoubleSerializer::class) val savings: Double = 0.0,
    @Serializable(with = FlexibleDoubleSerializer::class) val debt: Double = 0.0,
    @Serializable(with = FlexibleDoubleSerializer::class) val cards: Double = 0.0,
    @Serializable(with = FlexibleDoubleSerializer::class) val netWorth: Double = 0.0
)

@Serializable
data class UpdateCheckingRequest(
    val balance: Double
)

// --- Ledger & Transactions ---

@Serializable
data class LedgerResponseDto(
    val rows: List<LedgerRowDto> = emptyList(),
    val hasMore: Boolean = false,
    val from: String? = null,
    val to: String? = null,
    val reviewCount: Int = 0
)

@Serializable
data class LedgerRowDto(
    val id: String,
    val type: String = "expense",
    val name: String = "",
    @Serializable(with = FlexibleDoubleSerializer::class) val amount: Double = 0.0,
    val date: String = "",
    val category: String = "Other",
    @SerialName("is_paid") val isPaid: Boolean = true,
    val recurrence: String = "none",
    val recurringGroupId: String? = null,
    val notes: String? = null,
    val tags: List<String>? = null,
    val fromAccountId: String? = null,
    val creditCardId: String? = null,
    val targetAccountId: String? = null,
    val fromAccount: String? = null,
    val toAccount: String? = null,
    val fromAccountType: String? = null,
    val toAccountType: String? = null,
    val isTaxExclusive: Boolean? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val taxRate: Double? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val baseAmount: Double? = null,
    val needsReview: Boolean = false,
    val deletedAt: String? = null,
    val clientRef: String? = null,
    @SerialName("client_ref") val clientRefSnake: String? = null
)

@Serializable
data class CreateExpenseRequest(
    val name: String,
    val amount: Double,
    @SerialName("due_date") val dueDate: String,
    val category: String,
    @SerialName("is_paid") val isPaid: Boolean,
    val creditCardId: String? = null,
    val targetAccountId: String? = null,
    val applyToBalance: Boolean? = null,
    val isTaxExclusive: Boolean? = null,
    val taxRate: Double? = null,
    val baseAmount: Double? = null,
    val recurrence: String = "none",
    val recurringGroupId: String? = null,
    val notes: String? = null,
    val tags: List<String>? = null,
    val clientRef: String? = null
)

@Serializable(with = UpdateExpenseRequestSerializer::class)
data class UpdateExpenseRequest(
    val name: String? = null,
    val amount: Double? = null,
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("payment_date") val paymentDate: String? = null,
    val category: String? = null,
    @SerialName("is_paid") val isPaid: Boolean? = null,
    val creditCardId: String? = null,
    val targetAccountId: String? = null,
    val isTaxExclusive: Boolean? = null,
    val taxRate: Double? = null,
    val baseAmount: Double? = null,
    val recurrence: String? = null,
    val notes: String? = null,
    val tags: List<String>? = null,
    val payFromGoalId: String? = null,
    @Transient val clearTargetAccount: Boolean = false,
    @Transient val clearCreditCard: Boolean = false
)

object UpdateExpenseRequestSerializer : KSerializer<UpdateExpenseRequest> {
    override val descriptor: SerialDescriptor =
        buildClassSerialDescriptor("UpdateExpenseRequest")

    override fun serialize(encoder: Encoder, value: UpdateExpenseRequest) {
        val jsonEncoder = encoder as? JsonEncoder
            ?: error("UpdateExpenseRequestSerializer only supports JSON")
        val map = LinkedHashMap<String, JsonElement>()
        value.name?.let { map["name"] = JsonPrimitive(it) }
        value.amount?.let { map["amount"] = JsonPrimitive(it) }
        value.dueDate?.let { map["due_date"] = JsonPrimitive(it) }
        value.paymentDate?.let { map["payment_date"] = JsonPrimitive(it) }
        value.category?.let { map["category"] = JsonPrimitive(it) }
        value.isPaid?.let { map["is_paid"] = JsonPrimitive(it) }
        if (value.creditCardId != null) {
            map["creditCardId"] = JsonPrimitive(value.creditCardId)
        } else if (value.clearCreditCard) {
            map["creditCardId"] = JsonNull
        }
        if (value.targetAccountId != null) {
            map["targetAccountId"] = JsonPrimitive(value.targetAccountId)
        } else if (value.clearTargetAccount) {
            map["targetAccountId"] = JsonNull
        }
        value.isTaxExclusive?.let {
            map["isTaxExclusive"] = JsonPrimitive(it)
            if (!it) {
                if (value.taxRate == null) map["taxRate"] = JsonNull
                if (value.baseAmount == null) map["baseAmount"] = JsonNull
            }
        }
        value.taxRate?.let { map["taxRate"] = JsonPrimitive(it) }
        value.baseAmount?.let { map["baseAmount"] = JsonPrimitive(it) }
        value.recurrence?.let { map["recurrence"] = JsonPrimitive(it) }
        value.notes?.let { map["notes"] = JsonPrimitive(it) }
        value.tags?.let { tags ->
            map["tags"] = JsonArray(tags.map { JsonPrimitive(it) })
        }
        value.payFromGoalId?.let { map["payFromGoalId"] = JsonPrimitive(it) }
        jsonEncoder.encodeJsonElement(JsonObject(map))
    }

    override fun deserialize(decoder: Decoder): UpdateExpenseRequest {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("UpdateExpenseRequestSerializer only supports JSON")
        val obj = jsonDecoder.decodeJsonElement().jsonObject
        return UpdateExpenseRequest(
            name = obj["name"]?.jsonPrimitive?.contentOrNull,
            amount = obj["amount"]?.jsonPrimitive?.doubleOrNull,
            dueDate = obj["due_date"]?.jsonPrimitive?.contentOrNull,
            paymentDate = obj["payment_date"]?.jsonPrimitive?.contentOrNull,
            category = obj["category"]?.jsonPrimitive?.contentOrNull,
            isPaid = obj["is_paid"]?.jsonPrimitive?.booleanOrNull,
            creditCardId = obj["creditCardId"]?.jsonPrimitive?.contentOrNull,
            targetAccountId = obj["targetAccountId"]?.jsonPrimitive?.contentOrNull,
            isTaxExclusive = obj["isTaxExclusive"]?.jsonPrimitive?.booleanOrNull,
            taxRate = obj["taxRate"]?.jsonPrimitive?.doubleOrNull,
            baseAmount = obj["baseAmount"]?.jsonPrimitive?.doubleOrNull,
            recurrence = obj["recurrence"]?.jsonPrimitive?.contentOrNull,
            notes = obj["notes"]?.jsonPrimitive?.contentOrNull,
            tags = (obj["tags"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull },
            payFromGoalId = obj["payFromGoalId"]?.jsonPrimitive?.contentOrNull
        )
    }
}

@Serializable
data class CreatePaychequeRequest(
    val name: String,
    val amount: Double,
    @SerialName("payment_date") val paymentDate: String,
    val recurrence: String = "none",
    val notes: String? = null,
    val tags: List<String>? = null,
    val clientRef: String? = null
)

@Serializable
data class RestoreExpensesRequest(
    val ids: List<String>
)

// --- Credit Cards ---

@Serializable
data class CreditCardFundBillDto(
    val billId: String? = null,
    val title: String? = null,
    val date: String? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val amount: Double? = null,
    val recurringGroupId: String? = null,
    val goalId: String? = null,
    val goalName: String? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val saved: Double? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val use: Double? = null
)

@Serializable
data class CardScheduledPaymentDto(
    val id: String? = null,
    val transactionId: String? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val amount: Double? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val projectedBalance: Double? = null,
    val date: String? = null,
    val dueDate: String? = null,
    @SerialName("due_date") val dueDateSnake: String? = null,
    val name: String? = null,
    val title: String? = null
)

@Serializable
data class CreditCardStatementDto(
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val statementBalance: Double? = null,
    val dueDate: String? = null,
    val scheduledPayment: CardScheduledPaymentDto? = null
)

@Serializable
data class CreditCardDto(
    val id: String,
    val name: String,
    @Serializable(with = FlexibleDoubleSerializer::class) val currentBalance: Double = 0.0,
    @Serializable(with = FlexibleDoubleSerializer::class) val initialBalance: Double = 0.0,
    @Serializable(with = FlexibleDoubleSerializer::class) val creditLimit: Double = 0.0,
    val dueDate: String? = null,
    val statementDay: Int? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val interestRate: Double? = null,
    val fundBills: List<CreditCardFundBillDto>? = null,
    val statement: CreditCardStatementDto? = null
)

@Serializable
data class CreateCreditCardRequest(
    val name: String,
    val creditLimit: Double,
    val currentBalance: Double,
    val dueDate: String? = null,
    val statementDay: Int? = null
)

@Serializable
data class UpdateCreditCardRequest(
    val name: String? = null,
    val creditLimit: Double? = null,
    val currentBalance: Double? = null,
    val dueDate: String? = null,
    val statementDay: Int? = null
)

@Serializable
data class PaymentAmountRequest(
    val amount: Double
)

@Serializable
data class PayCardFundBillSelection(
    val billId: String,
    val useFund: Boolean
)

@Serializable
data class PayCreditCardRequest(
    val amount: Double,
    val fundBills: List<PayCardFundBillSelection>? = null
)

@Serializable
data class ScheduledCardPaymentRequest(
    val transactionId: String,
    val pay: String
)

@Serializable
data class ReconcileAccountRequest(
    val actualBalance: Double,
    val reason: String = "adjustment"
)

// --- Debts ---

@Serializable
data class DebtDto(
    val id: String,
    val name: String,
    @SerialName("total_amount") @Serializable(with = FlexibleDoubleSerializer::class) val totalAmount: Double = 0.0,
    @SerialName("total_remaining") @Serializable(with = FlexibleDoubleSerializer::class) val totalRemaining: Double = 0.0,
    @SerialName("monthly_payment") @Serializable(with = NullableFlexibleDoubleSerializer::class) val monthlyPayment: Double? = null,
    @SerialName("auto_pay") val autoPay: Boolean = false,
    @SerialName("next_due_date") val nextDueDate: String? = null,
    @SerialName("payment_frequency") val paymentFrequency: String = "monthly",
    @SerialName("interest_rate") @Serializable(with = NullableFlexibleDoubleSerializer::class) val interestRate: Double? = null,
    @SerialName("is_paid_down") val isPaidDown: Boolean = false,
    @SerialName("is_archived") val isArchived: Boolean = false,
    val isActive: Boolean = true
)

@Serializable
data class CreateDebtRequest(
    val name: String,
    @SerialName("total_amount") val totalAmount: Double,
    @SerialName("monthly_payment") val monthlyPayment: Double? = null,
    @SerialName("auto_pay") val autoPay: Boolean = false,
    @SerialName("next_due_date") val nextDueDate: String? = null,
    @SerialName("payment_frequency") val paymentFrequency: String = "monthly",
    @SerialName("interest_rate") val interestRate: Double? = null
)

@Serializable(with = UpdateDebtRequestSerializer::class)
data class UpdateDebtRequest(
    val name: String? = null,
    @SerialName("total_amount") val totalAmount: Double? = null,
    @SerialName("total_remaining") val totalRemaining: Double? = null,
    @SerialName("monthly_payment") val monthlyPayment: Double? = null,
    @SerialName("auto_pay") val autoPay: Boolean? = null,
    @SerialName("next_due_date") val nextDueDate: String? = null,
    @SerialName("payment_frequency") val paymentFrequency: String? = null,
    @SerialName("interest_rate") val interestRate: Double? = null,
    @Transient val clearNextDueDate: Boolean = false
)

object UpdateDebtRequestSerializer : KSerializer<UpdateDebtRequest> {
    override val descriptor: SerialDescriptor =
        buildClassSerialDescriptor("UpdateDebtRequest")

    override fun serialize(encoder: Encoder, value: UpdateDebtRequest) {
        val jsonEncoder = encoder as? JsonEncoder
            ?: error("UpdateDebtRequestSerializer only supports JSON")
        val map = LinkedHashMap<String, JsonElement>()
        value.name?.let { map["name"] = JsonPrimitive(it) }
        value.totalAmount?.let { map["total_amount"] = JsonPrimitive(it) }
        value.totalRemaining?.let { map["total_remaining"] = JsonPrimitive(it) }
        value.monthlyPayment?.let { map["monthly_payment"] = JsonPrimitive(it) }
        value.autoPay?.let { map["auto_pay"] = JsonPrimitive(it) }
        if (value.nextDueDate != null) {
            map["next_due_date"] = JsonPrimitive(value.nextDueDate)
        } else if (value.clearNextDueDate) {
            map["next_due_date"] = JsonNull
        }
        value.paymentFrequency?.let { map["payment_frequency"] = JsonPrimitive(it) }
        value.interestRate?.let { map["interest_rate"] = JsonPrimitive(it) }
        jsonEncoder.encodeJsonElement(JsonObject(map))
    }

    override fun deserialize(decoder: Decoder): UpdateDebtRequest {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("UpdateDebtRequestSerializer only supports JSON")
        val obj = jsonDecoder.decodeJsonElement().jsonObject
        return UpdateDebtRequest(
            name = obj["name"]?.jsonPrimitive?.contentOrNull,
            totalAmount = obj["total_amount"]?.jsonPrimitive?.doubleOrNull,
            totalRemaining = obj["total_remaining"]?.jsonPrimitive?.doubleOrNull,
            monthlyPayment = obj["monthly_payment"]?.jsonPrimitive?.doubleOrNull,
            autoPay = obj["auto_pay"]?.jsonPrimitive?.booleanOrNull,
            nextDueDate = obj["next_due_date"]?.jsonPrimitive?.contentOrNull,
            paymentFrequency = obj["payment_frequency"]?.jsonPrimitive?.contentOrNull,
            interestRate = obj["interest_rate"]?.jsonPrimitive?.doubleOrNull
        )
    }
}

// --- Savings Goals ---

@Serializable
data class SinkingFundLinkedBillDto(
    val recurringGroupId: String? = null,
    val title: String? = null,
    val ended: Boolean? = null,
    val oneOff: Boolean? = null,
    val recurrence: String? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val amount: Double? = null,
    val nextDate: String? = null,
    val fromChecking: Boolean? = null,
    val cardId: String? = null
)

@Serializable
data class SinkingFundMonthlyTransferDto(
    val recurringGroupId: String? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val amount: Double? = null,
    val dates: List<String>? = null,
    val until: String? = null,
    val count: Int? = null
)

@Serializable
data class SinkingFundDto(
    val linkedBill: SinkingFundLinkedBillDto? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val targetAmount: Double? = null,
    val dueDate: String? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val remaining: Double? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val monthly: Double? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val saved: Double? = null,
    val ready: Boolean? = null,
    val overdue: Boolean? = null,
    val done: Boolean? = null,
    val paidOn: String? = null,
    val billInForecast: Boolean? = null,
    val monthlyTransfer: SinkingFundMonthlyTransferDto? = null
)

@Serializable
data class OneOffBillDto(
    val id: String? = null,
    val title: String? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val amount: Double? = null,
    val date: String? = null,
    val recurringGroupId: String? = null
)

@Serializable
data class SavingsGoalDto(
    val id: String,
    val name: String,
    @SerialName("current_amount") @Serializable(with = FlexibleDoubleSerializer::class) val currentAmount: Double = 0.0,
    @SerialName("goal_amount") @Serializable(with = FlexibleDoubleSerializer::class) val goalAmount: Double = 0.0,
    @SerialName("target_amount") @Serializable(with = NullableFlexibleDoubleSerializer::class) val targetAmountSnake: Double? = null,
    @Serializable(with = FlexibleDoubleSerializer::class) val initialBalance: Double = 0.0,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val targetAmount: Double? = null,
    @SerialName("target_date") val targetDate: String? = null,
    val dueDate: String? = null,
    val registeredType: String? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val contributionRoom: Double? = null,
    val roomYear: Int? = null,
    @Serializable(with = FlexibleDoubleSerializer::class) val contributedLast90Days: Double = 0.0,
    val linkedRecurringGroupId: String? = null,
    val sinkingFund: SinkingFundDto? = null
)

@Serializable
data class CreateSavingsGoalRequest(
    val name: String,
    @SerialName("target_amount") val targetAmount: Double? = null,
    @SerialName("current_amount") val currentAmount: Double,
    @SerialName("target_date") val targetDate: String? = null,
    val registeredType: String? = null,
    val contributionRoom: Double? = null,
    val roomYear: Int? = null,
    val linkedRecurringGroupId: String? = null,
    val linkedBillId: String? = null
)

@Serializable(with = UpdateSavingsGoalRequestSerializer::class)
data class UpdateSavingsGoalRequest(
    val name: String? = null,
    @SerialName("target_amount") val targetAmount: Double? = null,
    @SerialName("current_amount") val currentAmount: Double? = null,
    @SerialName("target_date") val targetDate: String? = null,
    val registeredType: String? = null,
    val contributionRoom: Double? = null,
    val roomYear: Int? = null,
    val linkedRecurringGroupId: String? = null,
    val linkedBillId: String? = null,
    @Transient val clearTargetAmount: Boolean = false,
    @Transient val clearLinkedRecurringGroupId: Boolean = false
)

object UpdateSavingsGoalRequestSerializer : KSerializer<UpdateSavingsGoalRequest> {
    override val descriptor: SerialDescriptor =
        buildClassSerialDescriptor("UpdateSavingsGoalRequest")

    override fun serialize(encoder: Encoder, value: UpdateSavingsGoalRequest) {
        val jsonEncoder = encoder as? JsonEncoder
            ?: error("UpdateSavingsGoalRequestSerializer only supports JSON")
        val map = LinkedHashMap<String, JsonElement>()
        value.name?.let { map["name"] = JsonPrimitive(it) }
        if (value.targetAmount != null) {
            map["target_amount"] = JsonPrimitive(value.targetAmount)
        } else if (value.clearTargetAmount) {
            map["target_amount"] = JsonNull
        }
        value.currentAmount?.let { map["current_amount"] = JsonPrimitive(it) }
        value.targetDate?.let { map["target_date"] = JsonPrimitive(it) }
        value.registeredType?.let { map["registeredType"] = JsonPrimitive(it) }
        value.contributionRoom?.let { map["contributionRoom"] = JsonPrimitive(it) }
        value.roomYear?.let { map["roomYear"] = JsonPrimitive(it) }
        if (value.linkedRecurringGroupId != null) {
            map["linkedRecurringGroupId"] = JsonPrimitive(value.linkedRecurringGroupId)
        } else if (value.clearLinkedRecurringGroupId) {
            map["linkedRecurringGroupId"] = JsonNull
        }
        value.linkedBillId?.let { map["linkedBillId"] = JsonPrimitive(it) }
        jsonEncoder.encodeJsonElement(JsonObject(map))
    }

    override fun deserialize(decoder: Decoder): UpdateSavingsGoalRequest {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("UpdateSavingsGoalRequestSerializer only supports JSON")
        val obj = jsonDecoder.decodeJsonElement().jsonObject
        return UpdateSavingsGoalRequest(
            name = obj["name"]?.jsonPrimitive?.contentOrNull,
            targetAmount = obj["target_amount"]?.jsonPrimitive?.doubleOrNull,
            currentAmount = obj["current_amount"]?.jsonPrimitive?.doubleOrNull,
            targetDate = obj["target_date"]?.jsonPrimitive?.contentOrNull,
            registeredType = obj["registeredType"]?.jsonPrimitive?.contentOrNull,
            contributionRoom = obj["contributionRoom"]?.jsonPrimitive?.doubleOrNull,
            roomYear = obj["roomYear"]?.jsonPrimitive?.contentOrNull?.toIntOrNull(),
            linkedRecurringGroupId = obj["linkedRecurringGroupId"]?.jsonPrimitive?.contentOrNull,
            linkedBillId = obj["linkedBillId"]?.jsonPrimitive?.contentOrNull
        )
    }
}

// --- Rules, Budgets, Settings ---

@Serializable
data class RuleDto(
    val id: String,
    val match: String,
    val category: String? = null,
    val accountId: String? = null,
    val accountName: String? = null,
    val priority: Int = 100
)

@Serializable
data class CreateRuleRequest(
    val match: String,
    val category: String? = null,
    val accountId: String? = null,
    val priority: Int = 100
)

@Serializable
data class BudgetDto(
    val id: String? = null,
    val category: String,
    @Serializable(with = FlexibleDoubleSerializer::class) val monthlyLimit: Double = 0.0,
    val rollover: Boolean = false
)

@Serializable
data class SetBudgetRequest(
    val monthlyLimit: Double,
    val rollover: Boolean = false
)

@Serializable
data class ForecastBufferDto(
    @Serializable(with = FlexibleDoubleSerializer::class) val buffer: Double = 200.0
)

@Serializable
data class SetForecastBufferRequest(
    val buffer: Double
)

@Serializable
data class PaySettingsDto(
    val expectedPay: ExpectedPayDto? = null,
    val payTitle: String? = null,
    val title: String? = null,
    val selectedTitle: String? = null,
    val incomeNames: List<JsonElement>? = null,
    val incomeTitles: List<JsonElement>? = null,
    val titles: List<JsonElement>? = null,
    val incomes: List<JsonElement>? = null,
    val candidates: List<JsonElement>? = null,
    val options: List<JsonElement>? = null
)

@Serializable
data class ExpectedPayDto(
    val nextDate: String? = null,
    val cadence: String = "bi-weekly",
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val amount: Double? = null
)

@Serializable
data class SetExpectedPayRequest(
    val nextDate: String,
    val cadence: String,
    val amount: Double
)

@Serializable
data class DebtInterestSettingDto(
    val enabled: Boolean = true
)

// --- AI Advisor & Categorization ---

@Serializable
data class CategorizeExpenseRequest(
    val name: String
)

@Serializable
data class CategorizeExpenseResponse(
    val category: String = "Other",
    val source: String = "default",
    val accountId: String? = null
)

@Serializable
data class ChatMessageDto(
    val role: String, // "user" or "model"
    val text: String
)

@Serializable
data class ChatAdvisorRequest(
    val message: String,
    val history: List<ChatMessageDto> = emptyList()
)

@Serializable
data class ChatAdvisorResponse(
    val reply: String = ""
)

@Serializable
data class FinancialAdviceRequest(
    val month: Int? = null,
    val year: Int? = null,
    val force: Boolean = false
)

@Serializable
data class FinancialAdviceTipDto(
    val title: String = "",
    val detail: String = "",
    val impact: String? = null
)

@Serializable
data class FinancialAdviceResponse(
    val summary: String = "",
    val headline: String? = null,
    val tips: List<FinancialAdviceTipDto> = emptyList(),
    val advice: String? = null,
    val cached: Boolean = false
)

// --- Part 1: Server Safe to Spend & Forecast ---

@Serializable
data class ServerForecastLowestPointDto(
    val date: String? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val balance: Double? = null
)

@Serializable
data class ServerForecastItemDto(
    val title: String? = null,
    val name: String? = null,
    @Serializable(with = FlexibleDoubleSerializer::class) val amount: Double = 0.0,
    val type: String? = null,
    val estimated: Boolean? = null,
    val statement: Boolean? = null,
    @Serializable(with = NullableFlexibleIdSerializer::class) val debtId: String? = null,
    val planned: Boolean? = null
)

@Serializable
data class ServerForecastPaySeriesDto(
    val title: String? = null,
    val label: String? = null,
    val cadence: String? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val planningAmount: Double? = null
)

@Serializable
data class ServerForecastDayDto(
    val date: String? = null,
    @Serializable(with = FlexibleDoubleSerializer::class) val balance: Double = 0.0,
    val items: List<ServerForecastItemDto>? = null
)

@Serializable
data class ServerForecastResponseDto(
    val today: String? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val startBalance: Double? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val buffer: Double? = null,
    val nextPayday: String? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val safeToSpend: Double? = null,
    val lowestPoint: ServerForecastLowestPointDto? = null,
    val days: List<ServerForecastDayDto>? = null,
    val incomeSource: String? = null,
    @Serializable(with = NullableFlexibleDoubleSerializer::class) val planningAmount: Double? = null,
    val expectedPayActive: Boolean? = null,
    val paySeries: ServerForecastPaySeriesDto? = null
)

// --- Part 2: End Recurring Series & Bulk Delete ---

@Serializable
data class BulkDeleteExpensesRequest(
    val ids: List<String>
)

// --- Part 3: Account Close Flow ---

@Serializable
data class AdjustToZeroRequest(
    val reason: String
)

// --- Part 7: Settings Parity ---

@Serializable
data class ForecastEstimateIncomeDto(
    val enabled: Boolean = true
)

@Serializable
data class SetAiDailyCapRequest(
    val cap: Int
)

@Serializable
data class ConfirmReviewRequest(
    val ids: List<String>
)

// --- Morning Summary Alerts ---

@Serializable
data class MorningSummaryDto(
    val date: String = "",
    val title: String = "",
    val message: String = "",
    val priority: String = "default"
)



