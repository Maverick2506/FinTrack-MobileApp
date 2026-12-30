package com.example.data.remote

import com.example.data.model.AccountType
import com.example.data.model.NetWorthSnapshotPoint
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.domain.CashForecast
import com.example.domain.ForecastDayItem
import com.example.domain.ForecastDayPoint
import com.example.domain.FormatUtils
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

// --- Domain models for website parity features ---

data class EndRecurringPreview(
    val recurringGroupId: String,
    val title: String,
    val affectedCount: Int?,
    val message: String,
    val details: List<String> = emptyList()
)

data class AccountDeleteImpact(
    val accountId: String,
    val accountName: String,
    val accountType: String?,
    val balance: Double?,
    val hasBalance: Boolean,
    val canRetire: Boolean? = null,
    val unpaidCount: Int = 0,
    val unpaidTotal: Double = 0.0,
    val unpaidTitles: List<String> = emptyList(),
    val linkedTransactionCount: Int?,
    val recurringCount: Int?,
    val message: String?,
    val warning: String?,
    val details: List<String> = emptyList()
)

data class SubscriptionSuggestion(
    val id: String,
    val name: String,
    val amount: Double,
    val category: String,
    val recurrence: Recurrence,
    val recurrenceLabel: String,
    val occurrences: Int?,
    val nextDate: String?,
    val reason: String?
)

data class MonthReportField(
    val label: String,
    val value: String,
    val isCurrency: Boolean = false,
    val numericValue: Double? = null
)

data class MonthReportSection(
    val title: String,
    val fields: List<MonthReportField> = emptyList(),
    val bullets: List<String> = emptyList()
)

data class MonthCloseReportData(
    val month: String,
    val headline: String? = null,
    val summaryFields: List<MonthReportField> = emptyList(),
    val sections: List<MonthReportSection> = emptyList(),
    val existingCommentary: String? = null
)

data class AiUsageStatus(
    val used: Int = 0,
    val limit: Int? = null,
    val remaining: Int? = null,
    val resetAt: String? = null,
    val label: String? = null
) {
    fun formattedShort(): String = when {
        limit != null && limit > 0 -> "$used / $limit today"
        remaining != null -> "$used used ($remaining left)"
        else -> "$used today"
    }
}

data class EditSeriesDryRunResult(
    val seriesEnded: Boolean = false,
    val removedUpcomingCount: Int = 0,
    val removedUpcomingTotal: Double = 0.0
)

data class PaySettingsInfo(
    val payTitle: String? = null,
    val incomeNames: List<Pair<String, String>> = emptyList()
)

data class LinkableBillOption(
    val key: String,
    val displayLabel: String,
    val title: String,
    val amount: Double,
    val recurringGroupId: String? = null,
    val oneOffBillId: String? = null,
    val isOneOff: Boolean = false
)

data class PaidFromFundInfo(
    val goalId: String = "",
    val goalName: String = "",
    val amount: Double = 0.0,
    val shortfall: Double = 0.0
)

data class RolledOverFundInfo(
    val goalId: String = "",
    val dueDate: String = "",
    val targetAmount: Double = 0.0
)

data class MarkPaidSinkingFundResult(
    val paidFromFund: PaidFromFundInfo? = null,
    val rolledOver: List<RolledOverFundInfo> = emptyList()
) {
    fun formatSnackbarMessage(defaultMessage: String = "Marked as paid"): String {
        val base = paidFromFund?.let { p ->
            val amt = FormatUtils.formatCurrency(p.amount)
            val name = p.goalName.ifBlank { "savings fund" }
            if (p.shortfall > 0.004) {
                "Paid $amt from $name and ${FormatUtils.formatCurrency(p.shortfall)} from Checking."
            } else {
                "Paid $amt from $name."
            }
        } ?: defaultMessage
        val nextDue = rolledOver.firstOrNull { it.dueDate.isNotBlank() }?.dueDate
        return if (nextDue != null) {
            "$base The fund now saves for ${FormatUtils.formatShortDateWithYear(nextDue)}."
        } else {
            base
        }
    }
}

data class CardFundMoveInfo(
    val goalId: String? = null,
    val goalName: String? = null,
    val amount: Double = 0.0
)

data class PayCardFundsResult(
    val moves: List<CardFundMoveInfo> = emptyList()
) {
    val totalMoved: Double
        get() = moves.filter { it.amount > 0.004 }.sumOf { it.amount }
    val hasFundMoves: Boolean
        get() = totalMoved > 0.004
}

object FinTrackParityParsers {

    private fun roundCents(v: Double): Double = round(v * 100.0) / 100.0

    // --- Part 1: Server Forecast ---

    fun parseServerForecast(
        dto: ServerForecastResponseDto,
        fallbackBuffer: Double,
        fallbackBalance: Double
    ): CashForecast {
        val today = dto.today?.takeIf { it.isNotBlank() } ?: FormatUtils.torontoToday().toString()
        val buffer = dto.buffer ?: fallbackBuffer
        val startBalance = dto.startBalance ?: fallbackBalance
        val rawDays = dto.days.orEmpty()

        var prevBalance = startBalance
        val days = rawDays.mapIndexed { idx, dayDto ->
            val dayDate = dayDto.date?.takeIf { it.isNotBlank() }
                ?: FormatUtils.parseDateOrNull(today)?.plusDays(idx.toLong())?.toString()
                ?: today
            val parsedItems = dayDto.items.orEmpty().map { itemDto ->
                ForecastDayItem(
                    title = itemDto.title?.takeIf { it.isNotBlank() }
                        ?: itemDto.name?.takeIf { it.isNotBlank() }
                        ?: itemDto.type?.replace('_', ' ')?.replaceFirstChar { it.uppercase() }
                        ?: "Item",
                    amount = roundCents(itemDto.amount),
                    type = itemDto.type,
                    estimated = itemDto.estimated == true,
                    statement = itemDto.statement == true,
                    debtId = itemDto.debtId?.trim()?.takeIf { it.isNotEmpty() },
                    planned = itemDto.planned == true
                )
            }
            val itemSum = roundCents(parsedItems.sumOf { it.amount })
            val delta = if (parsedItems.isNotEmpty()) {
                itemSum
            } else {
                roundCents(dayDto.balance - prevBalance)
            }
            prevBalance = dayDto.balance
            ForecastDayPoint(
                date = dayDate,
                balance = roundCents(dayDto.balance),
                delta = delta,
                items = parsedItems
            )
        }

        val lowestFromDays = days.minByOrNull { it.balance }
        val lowestBalance = dto.lowestPoint?.balance ?: lowestFromDays?.balance ?: startBalance
        val lowestDate = dto.lowestPoint?.date?.takeIf { it.isNotBlank() }
            ?: lowestFromDays?.date
            ?: today
        val safeToSpend = dto.safeToSpend ?: roundCents(max(0.0, lowestBalance - buffer))
        val nextPayday = dto.nextPayday?.takeIf { it.isNotBlank() }
        val resolvedPlanningAmount = dto.planningAmount ?: dto.paySeries?.planningAmount
        val paySeriesCadence = parsePaySeriesCadenceOrNull(dto.paySeries?.cadence)

        return CashForecast(
            safeToSpend = roundCents(safeToSpend),
            lowestBalance = roundCents(lowestBalance),
            lowestDate = lowestDate,
            buffer = roundCents(buffer),
            isLow = lowestBalance < buffer,
            nextPayday = nextPayday,
            nextPayAmount = resolvedPlanningAmount,
            days = days,
            incomeSource = dto.incomeSource?.takeIf { it.isNotBlank() },
            planningAmount = resolvedPlanningAmount,
            expectedPayActive = dto.expectedPayActive,
            isServerForecast = true,
            isLocalFallbackWhileSignedIn = false,
            startBalance = roundCents(startBalance),
            paySeriesCadence = paySeriesCadence,
            hasPaySeries = dto.paySeries != null
        )
    }

    private fun parsePaySeriesCadenceOrNull(raw: String?): com.example.data.model.Recurrence? {
        val norm = raw?.trim()?.lowercase()?.replace('_', '-') ?: return null
        return when (norm) {
            "weekly" -> com.example.data.model.Recurrence.WEEKLY
            "bi-weekly", "biweekly", "every 2 weeks", "fortnightly" -> com.example.data.model.Recurrence.BI_WEEKLY
            "monthly" -> com.example.data.model.Recurrence.MONTHLY
            "yearly", "annual", "annually" -> com.example.data.model.Recurrence.YEARLY
            else -> null
        }
    }

    // --- Part 2: End Recurring Series Dry-Run ---

    fun parseEndRecurringPreview(
        recurringGroupId: String,
        fallbackTitle: String,
        element: JsonElement
    ): EndRecurringPreview {
        val obj = element as? JsonObject
        if (obj == null) {
            return EndRecurringPreview(
                recurringGroupId = recurringGroupId,
                title = fallbackTitle,
                affectedCount = null,
                message = "Stop future occurrences of \"$fallbackTitle\"?"
            )
        }
        val title = obj.str("seriesName", "name", "title") ?: fallbackTitle
        val alreadyEnded = obj.boolVal("alreadyEnded", "already_ended") == true
        val count = obj.intVal(
            "removedUpcomingCount", "removed_upcoming_count",
            "affectedCount", "deletedCount", "futureCount", "removedCount",
            "wouldDelete", "wouldRemove", "count", "upcomingCount", "transactionsCount"
        )
        val removedTotal = obj.doubleVal("removedUpcomingTotal", "removed_upcoming_total", "totalAmount", "total")
        val details = mutableListOf<String>()
        val itemsArr = obj.array("affected", "transactions", "upcoming", "items", "dates")
        if (itemsArr != null) {
            itemsArr.take(6).forEach { el ->
                when (el) {
                    is JsonPrimitive -> el.contentOrNull?.takeIf { it.isNotBlank() }?.let { details.add(it) }
                    is JsonObject -> {
                        val dName = el.str("name", "title")
                        val dDate = el.str("date", "due_date", "dueDate", "payment_date")
                        val dAmt = el.doubleVal("amount")
                        val line = listOfNotNull(
                            dDate?.let { FormatUtils.formatShortDate(it) },
                            dName,
                            dAmt?.let { FormatUtils.formatCurrency(abs(it)) }
                        ).joinToString(" • ")
                        if (line.isNotBlank()) details.add(line)
                    }
                    else -> Unit
                }
            }
            if (itemsArr.size > 6) {
                details.add("+ ${itemsArr.size - 6} more scheduled occurrences")
            }
        }
        val effectiveCount = count ?: itemsArr?.size
        val customMessage = obj.str("message", "summary", "description")
        val keptCount = obj.intVal("keptCount", "paidCount", "preservedCount", "historicalCount")
        if (keptCount != null && keptCount > 0) {
            details.add("$keptCount past/paid occurrence${if (keptCount == 1) "" else "s"} will be kept.")
        }
        val message = when {
            alreadyEnded ->
                "\"$title\" has already ended."
            customMessage != null -> customMessage
            effectiveCount != null && effectiveCount > 0 -> {
                val itemWord = if (effectiveCount == 1) "upcoming item" else "upcoming items"
                val totalSuffix = if (removedTotal != null) {
                    " (${FormatUtils.formatCurrency(abs(removedTotal))})"
                } else ""
                "This will end \"$title\" and remove $effectiveCount $itemWord$totalSuffix."
            }
            effectiveCount == 0 ->
                "No future unpaid occurrences remain for \"$title\". Ending the series will stop future scheduling."
            else ->
                "Ending \"$title\" will stop future recurring occurrences while keeping past history."
        }
        return EndRecurringPreview(
            recurringGroupId = recurringGroupId,
            title = title,
            affectedCount = effectiveCount,
            message = message,
            details = details
        )
    }

    // --- Part 3: Account Delete Impact ---

    fun parseAccountDeleteImpact(
        accountId: String,
        fallbackName: String,
        fallbackBalance: Double?,
        element: JsonElement
    ): AccountDeleteImpact {
        val obj = element as? JsonObject
        if (obj == null) {
            val bal = fallbackBalance ?: 0.0
            return AccountDeleteImpact(
                accountId = accountId,
                accountName = fallbackName,
                accountType = null,
                balance = fallbackBalance,
                hasBalance = abs(bal) > 0.005,
                linkedTransactionCount = null,
                recurringCount = null,
                message = null,
                warning = null
            )
        }
        val nestedAccount = obj.obj("account")
        val name = obj.str("accountName", "name") ?: nestedAccount?.str("name") ?: fallbackName
        val type = obj.str("accountType", "type") ?: nestedAccount?.str("type")
        val balance = obj.doubleVal(
            "balance", "currentBalance", "current_balance", "remainingBalance",
            "totalRemaining", "total_remaining", "currentAmount", "current_amount"
        ) ?: nestedAccount?.doubleVal("balance", "currentBalance", "totalRemaining", "currentAmount")
            ?: fallbackBalance
        val hasBalance = obj.boolVal("hasBalance", "nonZeroBalance")
            ?: ((balance ?: 0.0).let { abs(it) > 0.005 })
        val canRetire = obj.boolVal("canRetire", "can_retire")
        val unpaidObj = obj.obj("unpaid")
        val unpaidCount = unpaidObj?.intVal("count") ?: 0
        val unpaidTotal = unpaidObj?.doubleVal("total") ?: 0.0
        val unpaidTitles = unpaidObj?.array("titles")
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .orEmpty()
        val txCount = obj.intVal(
            "transactionCount", "transactionsCount", "linkedTransactions",
            "linkedTransactionCount", "expenseCount", "historyCount"
        )
        val recurringCount = obj.intVal(
            "recurringCount", "activeRecurringCount", "subscriptionsCount", "scheduledCount"
        ) ?: obj.array("series")?.size?.takeIf { it > 0 }
        val message = obj.str("message", "summary", "description")
        val warning = obj.str("warning", "caution", "note")

        val details = mutableListOf<String>()
        if (txCount != null) {
            details.add("$txCount linked transaction${if (txCount == 1) "" else "s"} will remain in history")
        }
        if (recurringCount != null && recurringCount > 0) {
            details.add("$recurringCount recurring series affected")
        }
        obj.array("impacts", "warnings", "details", "notes")?.forEach { el ->
            (el as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { details.add(it) }
        }

        return AccountDeleteImpact(
            accountId = accountId,
            accountName = name,
            accountType = type,
            balance = balance,
            hasBalance = hasBalance,
            canRetire = canRetire,
            unpaidCount = unpaidCount,
            unpaidTotal = unpaidTotal,
            unpaidTitles = unpaidTitles,
            linkedTransactionCount = txCount,
            recurringCount = recurringCount,
            message = message,
            warning = warning,
            details = details.distinct()
        )
    }

    // --- Part 4.1: Server Subscriptions ---

    fun parseServerSubscriptions(
        element: JsonElement,
        today: LocalDate = FormatUtils.torontoToday()
    ): List<Transaction> {
        val arr: JsonArray = when (element) {
            is JsonArray -> element
            is JsonObject -> element.array("subscriptions", "items", "rows", "data") ?: return emptyList()
            else -> return emptyList()
        }
        return arr.mapIndexedNotNull { index, el ->
            val obj = el as? JsonObject ?: return@mapIndexedNotNull null
            val status = obj.str("status")?.lowercase()
            val activeFlag = obj.boolVal("active", "isActive", "is_active")
            if (status == "cancelled" || status == "canceled" || status == "inactive" || activeFlag == false) {
                return@mapIndexedNotNull null
            }
            val rawId = obj.str("id", "recurringGroupId", "recurring_group_id", "seriesId")
                ?: "server-sub-$index"
            val groupId = obj.str("recurringGroupId", "recurring_group_id") ?: rawId
            val name = obj.str("name", "title", "merchant", "description") ?: "Subscription"
            val amount = obj.doubleVal(
                "latestAmount", "baseAmount", "amount", "price", "cost", "averageAmount"
            ) ?: 0.0
            val category = obj.str("category") ?: "Subscriptions"
            val recRaw = obj.str("recurrence", "frequency", "cadence", "interval", "billingCycle") ?: "monthly"
            val recurrence = Recurrence.fromKey(recRaw).let {
                if (it == Recurrence.NONE) Recurrence.MONTHLY else it
            }
            val nextDateRaw = obj.str(
                "nextDate", "next_date", "nextDueDate", "next_due_date", "dueDate", "due_date"
            )?.take(10)
            val lastPaidDateRaw = obj.str(
                "lastPaidDate", "last_paid_date", "lastDate", "last_date"
            )?.take(10)
            val hasScheduledCharge = !nextDateRaw.isNullOrBlank()
            val safeNextTransactionId = if (hasScheduledCharge) {
                obj.str("nextTransactionId", "next_transaction_id")
            } else {
                null
            }
            val resolvedDate = if (hasScheduledCharge) {
                nextDateRaw!!
            } else {
                computeRolledForwardRenewalDate(
                    lastPaidDate = lastPaidDateRaw,
                    recurrence = recurrence,
                    today = today
                ).orEmpty()
            }
            val accountId = obj.str("accountId", "account_id", "creditCardId", "fromAccountId") ?: "checking"
            val accountName = obj.str("payingAccount", "accountName", "account_name", "account", "fromAccount")
                ?: "Primary Checking"
            val accountTypeStr = obj.str("accountType", "account_type", "fromAccountType")
            val isCreditCard = obj.boolVal("isCreditCard", "is_credit_card") == true
            val accountType = if (
                isCreditCard ||
                obj.str("creditCardId") != null ||
                accountTypeStr.equals("CREDIT_CARD", ignoreCase = true)
            ) {
                AccountType.CREDIT_CARD
            } else {
                AccountType.CHECKING
            }
            val notes = obj.str("notes") ?: ""
            val isTaxExclusive = obj.boolVal("isTaxExclusive", "is_tax_exclusive")
            val taxRate = obj.doubleVal("taxRate", "tax_rate")
            val baseAmount = obj.doubleVal("baseAmount", "base_amount")?.let { abs(roundCents(it)) }

            Transaction(
                id = rawId,
                name = name,
                amount = abs(roundCents(amount)),
                type = TransactionType.EXPENSE,
                category = category,
                date = resolvedDate,
                accountId = accountId,
                accountName = accountName,
                accountType = accountType,
                isPaid = false,
                recurrence = recurrence,
                recurringGroupId = groupId,
                notes = notes,
                isTaxExclusive = isTaxExclusive,
                taxRate = taxRate,
                baseAmount = baseAmount,
                nextTransactionId = safeNextTransactionId,
                lastPaidDate = lastPaidDateRaw,
                hasScheduledCharge = hasScheduledCharge
            )
        }
    }

    internal fun computeRolledForwardRenewalDate(
        lastPaidDate: String?,
        recurrence: Recurrence,
        today: LocalDate = FormatUtils.torontoToday()
    ): String? {
        val base = FormatUtils.parseDateOrNull(lastPaidDate) ?: return null
        var candidate = advanceByCadence(base, recurrence)
        var guard = 0
        while (candidate.isBefore(today) && guard < 500) {
            candidate = advanceByCadence(candidate, recurrence)
            guard++
        }
        return candidate.toString()
    }

    private fun advanceByCadence(date: LocalDate, recurrence: Recurrence): LocalDate = when (recurrence) {
        Recurrence.WEEKLY -> date.plusWeeks(1)
        Recurrence.BI_WEEKLY -> date.plusWeeks(2)
        Recurrence.MONTHLY -> date.plusMonths(1)
        Recurrence.YEARLY -> date.plusYears(1)
        Recurrence.NONE -> date.plusMonths(1)
    }

    // --- Part 4.2: Subscription Suggestions ---

    fun parseSubscriptionSuggestions(element: JsonElement): List<SubscriptionSuggestion> {
        val arr: JsonArray = when (element) {
            is JsonArray -> element
            is JsonObject -> element.array("suggestions", "alerts", "items", "data") ?: return emptyList()
            else -> return emptyList()
        }
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj.str("id", "suggestionId", "_id") ?: return@mapNotNull null
            val name = obj.str("name", "merchant", "title", "description") ?: "Recurring Charge"
            val amount = obj.doubleVal("amount", "averageAmount", "avgAmount", "estimatedAmount", "typicalAmount")
                ?: 0.0
            val category = obj.str("category") ?: "Subscriptions"
            val recRaw = obj.str("recurrence", "cadence", "frequency", "interval") ?: "monthly"
            val rec = Recurrence.fromKey(recRaw).let {
                if (it == Recurrence.NONE) Recurrence.MONTHLY else it
            }
            val occurrences = obj.intVal("occurrences", "count", "matchCount", "chargesCount")
            val nextDate = obj.str("nextDate", "next_date", "nextExpectedDate", "lastDate", "last_date")
            val reason = obj.str("reason", "message", "summary", "detail")
            SubscriptionSuggestion(
                id = id,
                name = name,
                amount = abs(roundCents(amount)),
                category = category,
                recurrence = rec,
                recurrenceLabel = rec.label,
                occurrences = occurrences,
                nextDate = nextDate?.take(10),
                reason = reason
            )
        }
    }

    // --- Part 5: Server Net Worth History ---

    fun parseServerNetWorthHistory(element: JsonElement): List<NetWorthSnapshotPoint> {
        val arr: JsonArray = when (element) {
            is JsonArray -> element
            is JsonObject -> element.array("snapshots", "history", "points", "months", "series", "data") ?: return emptyList()
            else -> return emptyList()
        }
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val rawDate = obj.str("date", "month", "period", "asOf", "timestamp") ?: return@mapNotNull null
            val normalizedDate = normalizeHistoryDate(rawDate)
            val checking = obj.doubleVal("checking", "checkingBalance") ?: 0.0
            val savings = obj.doubleVal("savings", "savingsBalance") ?: 0.0
            val investments = obj.doubleVal("investments", "investmentsValue", "investmentBalance") ?: 0.0
            val cards = obj.doubleVal("cards", "creditCards", "cardBalances") ?: 0.0
            val debts = obj.doubleVal("debts", "debt", "debtBalance") ?: 0.0

            val totalAssets = obj.doubleVal("totalAssets", "assets")
                ?: roundCents(max(0.0, checking) + max(0.0, savings) + max(0.0, investments))
            val totalLiabilities = obj.doubleVal("totalLiabilities", "liabilities")
                ?: roundCents(abs(cards) + abs(debts) + max(0.0, -checking))
            val netWorth = obj.doubleVal("netWorth", "net_worth", "value")
                ?: roundCents(totalAssets - totalLiabilities)
            val cashAndSavings = obj.doubleVal("cashAndSavings")
                ?: roundCents(max(0.0, checking) + max(0.0, savings))

            NetWorthSnapshotPoint(
                date = normalizedDate,
                netWorth = roundCents(netWorth),
                totalAssets = roundCents(totalAssets),
                totalLiabilities = roundCents(totalLiabilities),
                investmentsValue = roundCents(investments),
                cashAndSavings = roundCents(cashAndSavings)
            )
        }.sortedBy { it.date }
    }

    private fun normalizeHistoryDate(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.length >= 10 && trimmed[4] == '-' && trimmed[7] == '-' -> trimmed.take(10)
            trimmed.length == 7 && trimmed[4] == '-' -> "$trimmed-01"
            else -> trimmed
        }
    }

    // --- Part 6: Month-End Report & Commentary ---

    fun parseMonthCloseReport(month: String, element: JsonElement): MonthCloseReportData {
        val obj = element as? JsonObject
            ?: return MonthCloseReportData(
                month = month,
                headline = (element as? JsonPrimitive)?.contentOrNull
            )

        val summaryObj = obj.obj("summary", "totals", "overview", "cashflow", "cashFlow") ?: obj
        val summaryFields = mutableListOf<MonthReportField>()

        fun addMoney(label: String, vararg keys: String) {
            val v = summaryObj.doubleVal(*keys) ?: obj.doubleVal(*keys) ?: return
            summaryFields.add(
                MonthReportField(
                    label = label,
                    value = FormatUtils.formatCurrency(v),
                    isCurrency = true,
                    numericValue = v
                )
            )
        }

        addMoney("Income", "totalIncome", "income", "incomeTotal")
        addMoney("Expenses", "totalExpenses", "totalSpending", "expenses", "spending")
        addMoney("Net Cash Flow", "netFlow", "netCashFlow", "net", "netSavings")
        addMoney("Ending Checking", "endingChecking", "checkingBalance", "checking")
        addMoney("Total Savings", "totalSavings", "savings", "savingsBalance")
        addMoney("Total Debt", "totalDebt", "debt", "liabilities")
        addMoney("Net Worth", "netWorth", "endingNetWorth")
        addMoney("Net Worth Change", "netWorthChange", "netWorthDelta")

        val savingsRate = summaryObj.doubleVal("savingsRate", "savingsRatePercent")
            ?: obj.doubleVal("savingsRate", "savingsRatePercent")
        if (savingsRate != null) {
            val pct = if (abs(savingsRate) <= 1.0 && savingsRate != 0.0) savingsRate * 100.0 else savingsRate
            summaryFields.add(
                MonthReportField(
                    label = "Savings Rate",
                    value = String.format(Locale.US, "%.1f%%", pct)
                )
            )
        }
        val txCount = summaryObj.intVal("transactionCount", "transactionsCount", "count")
            ?: obj.intVal("transactionCount", "transactionsCount")
        if (txCount != null) {
            summaryFields.add(MonthReportField(label = "Transactions", value = txCount.toString()))
        }

        val sections = mutableListOf<MonthReportSection>()
        val handledKeys = setOf(
            "month", "period", "headline", "title", "commentary", "aiCommentary",
            "totalIncome", "income", "incomeTotal", "totalExpenses", "totalSpending", "expenses", "spending",
            "netFlow", "netCashFlow", "net", "netSavings", "endingChecking", "checkingBalance", "checking",
            "totalSavings", "savings", "savingsBalance", "totalDebt", "debt", "liabilities",
            "netWorth", "endingNetWorth", "netWorthChange", "netWorthDelta",
            "savingsRate", "savingsRatePercent", "transactionCount", "transactionsCount", "count",
            "summary", "totals", "overview", "cashflow", "cashFlow"
        )

        // Category breakdown (array or map)
        parseCategorySection(obj["categories"] ?: obj["categoryBreakdown"] ?: obj["byCategory"] ?: obj["spendingByCategory"])
            ?.let { sections.add(it) }

        // Top expenses / largest transactions
        parseNamedListSection(
            title = "Largest Expenses",
            element = obj["topExpenses"] ?: obj["largestExpenses"] ?: obj["biggestExpenses"]
        )?.let { sections.add(it) }

        // Accounts / balances
        parseNamedListSection(
            title = "Accounts & Balances",
            element = obj["accounts"] ?: obj["balances"] ?: obj["accountBalances"]
        )?.let { sections.add(it) }

        // Budgets
        parseNamedListSection(
            title = "Budget Performance",
            element = obj["budgets"] ?: obj["budgetSummary"] ?: obj["budgetPerformance"]
        )?.let { sections.add(it) }

        // Goals / Debts progress
        parseNamedListSection(
            title = "Savings Goals",
            element = obj["savingsGoals"] ?: obj["goals"]
        )?.let { sections.add(it) }
        parseNamedListSection(
            title = "Debt Progress",
            element = obj["debts"] ?: obj["debtProgress"]
        )?.let { sections.add(it) }

        // Highlights / insights / notes
        val bulletKeys = listOf("highlights", "insights", "notes", "warnings", "flags", "achievements")
        bulletKeys.forEach { key ->
            val arr = obj.array(key) ?: return@forEach
            val lines = arr.mapNotNull { formatJsonItemCompact(it) }
            if (lines.isNotEmpty()) {
                sections.add(MonthReportSection(title = prettifyKey(key), bullets = lines))
            }
        }

        // Catch-all for any extra top-level sections we didn't explicitly map
        val alreadyRendered = handledKeys + setOf(
            "categories", "categoryBreakdown", "byCategory", "spendingByCategory",
            "topExpenses", "largestExpenses", "biggestExpenses",
            "accounts", "balances", "accountBalances",
            "budgets", "budgetSummary", "budgetPerformance",
            "savingsGoals", "goals", "debts", "debtProgress"
        ) + bulletKeys

        val extraFields = mutableListOf<MonthReportField>()
        obj.forEach { (key, value) ->
            if (key in alreadyRendered || value is JsonNull) return@forEach
            when (value) {
                is JsonPrimitive -> {
                    val formatted = formatPrimitiveForKey(key, value)
                    if (formatted != null) {
                        extraFields.add(MonthReportField(label = prettifyKey(key), value = formatted))
                    }
                }
                is JsonObject -> {
                    val subFields = value.entries.mapNotNull { (k, v) ->
                        val p = v as? JsonPrimitive ?: return@mapNotNull null
                        val formatted = formatPrimitiveForKey(k, p) ?: return@mapNotNull null
                        MonthReportField(label = prettifyKey(k), value = formatted)
                    }
                    if (subFields.isNotEmpty()) {
                        sections.add(MonthReportSection(title = prettifyKey(key), fields = subFields))
                    }
                }
                is JsonArray -> {
                    val lines = value.mapNotNull { formatJsonItemCompact(it) }
                    if (lines.isNotEmpty()) {
                        sections.add(MonthReportSection(title = prettifyKey(key), bullets = lines.take(15)))
                    }
                }
            }
        }
        if (extraFields.isNotEmpty()) {
            sections.add(MonthReportSection(title = "Additional Details", fields = extraFields))
        }

        return MonthCloseReportData(
            month = obj.str("month", "period") ?: month,
            headline = obj.str("headline", "title", "status"),
            summaryFields = summaryFields,
            sections = sections,
            existingCommentary = obj.str("commentary", "aiCommentary")
        )
    }

    fun parseMonthCloseCommentary(element: JsonElement): String {
        return when (element) {
            is JsonPrimitive -> element.contentOrNull.orEmpty()
            is JsonObject -> {
                val direct = element.str(
                    "commentary", "text", "summary", "reply", "analysis",
                    "narrative", "advice", "message", "content"
                )
                if (!direct.isNullOrBlank()) {
                    val bullets = element.array("highlights", "bullets", "tips", "recommendations")
                        ?.mapNotNull { formatJsonItemCompact(it) }
                        .orEmpty()
                    if (bullets.isNotEmpty()) {
                        direct + "\n\n" + bullets.joinToString("\n") { "• $it" }
                    } else {
                        direct
                    }
                } else {
                    element.entries.mapNotNull { (k, v) ->
                        when (v) {
                            is JsonPrimitive -> v.contentOrNull?.takeIf { it.isNotBlank() }?.let { "${prettifyKey(k)}: $it" }
                            is JsonArray -> v.mapNotNull { formatJsonItemCompact(it) }
                                .takeIf { it.isNotEmpty() }
                                ?.joinToString("\n") { "• $it" }
                                ?.let { "${prettifyKey(k)}:\n$it" }
                            else -> null
                        }
                    }.joinToString("\n\n").ifBlank { "No commentary returned for this month." }
                }
            }
            is JsonArray -> element.mapNotNull { formatJsonItemCompact(it) }.joinToString("\n")
        }.ifBlank { "No commentary returned for this month." }
    }

    // --- Part 7: AI Usage Today ---

    fun parseAiUsage(element: JsonElement): AiUsageStatus {
        val obj = element as? JsonObject ?: return AiUsageStatus()
        val used = obj.intVal("calls", "used", "usedToday", "count", "requestsToday", "callsToday", "dailyUsed") ?: 0
        val limit = obj.intVal("cap", "limit", "dailyLimit", "max", "maxPerDay", "quota")
        val remaining = obj.intVal("remaining", "left", "remainingToday")
            ?: limit?.let { max(0, it - used) }
        val resetAt = obj.str("resetAt", "resetsAt", "resetTime", "nextReset")
        val label = obj.str("label", "message", "status")
        return AiUsageStatus(
            used = used,
            limit = limit,
            remaining = remaining,
            resetAt = resetAt,
            label = label
        )
    }

    // --- Part 2 (Edit Series Dry-Run) ---

    fun parseEditSeriesDryRun(element: JsonElement): EditSeriesDryRunResult {
        val obj = element as? JsonObject ?: return EditSeriesDryRunResult()
        val seriesEnded = obj.boolVal("seriesEnded", "series_ended") == true
        val removedCount = obj.intVal(
            "removedUpcomingCount",
            "removed_upcoming_count",
            "affectedCount",
            "removedCount"
        ) ?: 0
        val removedTotal = obj.doubleVal(
            "removedUpcomingTotal",
            "removed_upcoming_total",
            "totalAmount",
            "total"
        ) ?: 0.0
        return EditSeriesDryRunResult(
            seriesEnded = seriesEnded,
            removedUpcomingCount = max(0, removedCount),
            removedUpcomingTotal = roundCents(abs(removedTotal))
        )
    }

    // --- Part 4 (Pay Title Settings) ---

    fun extractPaySettingsInfo(dto: PaySettingsDto): PaySettingsInfo {
        val selected = listOf(dto.payTitle, dto.selectedTitle, dto.title)
            .firstOrNull { !it.isNullOrBlank() }
            ?.trim()
        val options = LinkedHashMap<String, Pair<String, String>>()
        listOfNotNull(
            dto.incomeNames,
            dto.incomeTitles,
            dto.titles,
            dto.incomes,
            dto.candidates,
            dto.options
        ).forEach { list ->
            list.forEach { el ->
                when (el) {
                    is JsonPrimitive -> {
                        val s = el.contentOrNull?.trim()
                            ?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
                        if (s != null) {
                            options.putIfAbsent(s.lowercase(Locale.ROOT), s to s)
                        }
                    }
                    is JsonObject -> {
                        val value = el.str("title", "name", "incomeName", "label")
                        if (value != null) {
                            val label = el.str("label") ?: value
                            options.putIfAbsent(value.lowercase(Locale.ROOT), value to label)
                        }
                    }
                    else -> Unit
                }
            }
        }
        return PaySettingsInfo(
            payTitle = selected,
            incomeNames = options.values.toList()
        )
    }

    // --- Part 5 (Payee Title Suggestions) ---

    fun parsePayees(element: JsonElement): List<String> {
        val arr: JsonArray = when (element) {
            is JsonArray -> element
            is JsonObject -> element.array("payees", "titles", "names", "items", "rows", "data") ?: return emptyList()
            else -> return emptyList()
        }
        val result = LinkedHashSet<String>()
        arr.forEach { el ->
            when (el) {
                is JsonPrimitive -> el.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let(result::add)
                is JsonObject -> el.str("name", "title", "payee", "merchant", "label")?.let(result::add)
                else -> Unit
            }
        }
        return result.toList()
    }

    // --- Part 6 (Review Queue Suggested Rule Match) ---

    private val RULE_MATCH_STOP_WORDS = setOf(
        "pos", "purchase", "payment", "debit", "credit", "interac",
        "visa", "mc", "the", "inc", "ltd", "com", "www", "ca"
    )
    private val RULE_MATCH_WORD_REGEX = Regex("^[a-z][a-z'&.-]*$")

    fun suggestRuleMatch(title: String): String {
        val lowered = title.lowercase(Locale.ROOT)
        val tokens = lowered
            .replace('*', ' ')
            .replace('#', ' ')
            .split(Regex("\\s+"))
            .map { token -> token.trim { ch -> ch !in 'a'..'z' && ch !in '0'..'9' } }
            .filter { it.isNotEmpty() }

        val kept = tokens.filter { word ->
            word.length >= 3 && RULE_MATCH_WORD_REGEX.matches(word)
        }
        val filtered = kept.filterNot { it in RULE_MATCH_STOP_WORDS }
        return when {
            filtered.isNotEmpty() -> filtered.take(2).joinToString(" ")
            kept.isNotEmpty() -> kept.take(2).joinToString(" ")
            else -> lowered.trim().take(40)
        }
    }

    // --- Sinking Fund & Card Fund Parsers ---

    fun parseLinkableSubscriptions(element: JsonElement): List<LinkableBillOption> {
        val arr: JsonArray = when (element) {
            is JsonArray -> element
            is JsonObject -> element.array("subscriptions", "items", "rows", "data") ?: return emptyList()
            else -> return emptyList()
        }
        val seen = HashSet<String>()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val status = obj.str("status")?.lowercase()
            val activeFlag = obj.boolVal("active", "isActive", "is_active")
            if (status == "cancelled" || status == "canceled" || status == "inactive" || activeFlag == false) {
                return@mapNotNull null
            }
            val groupId = obj.str("recurringGroupId", "recurring_group_id") ?: return@mapNotNull null
            if (!seen.add(groupId)) return@mapNotNull null
            val name = obj.str("name", "title", "merchant", "description") ?: "Bill"
            val amount = abs(obj.doubleVal("latestAmount", "baseAmount", "amount", "monthlyCost") ?: 0.0)
            val cadence = obj.str("cadence", "recurrence", "frequency") ?: "monthly"
            val label = "$name · ${FormatUtils.formatCurrency(amount)} $cadence"
            LinkableBillOption(
                key = "rg:$groupId",
                displayLabel = label,
                title = name,
                amount = amount,
                recurringGroupId = groupId,
                oneOffBillId = null,
                isOneOff = false
            )
        }
    }

    fun parseOneOffBills(bills: List<OneOffBillDto>): List<LinkableBillOption> {
        return bills.mapNotNull { dto ->
            val billId = dto.id?.takeIf { it.isNotBlank() }
            val groupId = dto.recurringGroupId?.takeIf { it.isNotBlank() }
            if (billId == null && groupId == null) return@mapNotNull null
            val title = dto.title?.takeIf { it.isNotBlank() } ?: "Bill"
            val amount = abs(dto.amount ?: 0.0)
            val dateText = dto.date?.takeIf { it.isNotBlank() }?.let { FormatUtils.formatShortDateWithYear(it) }
            val label = if (dateText != null) {
                "$title · ${FormatUtils.formatCurrency(amount)} on $dateText"
            } else {
                "$title · ${FormatUtils.formatCurrency(amount)}"
            }
            LinkableBillOption(
                key = groupId?.let { "rg:$it" } ?: "bill:$billId",
                displayLabel = label,
                title = title,
                amount = amount,
                recurringGroupId = groupId,
                oneOffBillId = if (groupId == null) billId else null,
                isOneOff = true
            )
        }
    }

    fun parseMarkPaidSinkingFund(element: JsonElement): MarkPaidSinkingFundResult {
        val root = element as? JsonObject ?: return MarkPaidSinkingFundResult()
        val sf = root.obj("sinkingFund", "sinking_fund") ?: return MarkPaidSinkingFundResult()
        val paidObj = sf.obj("paidFromFund", "paid_from_fund")
        val paid = paidObj?.let { o ->
            val amt = o.doubleVal("amount") ?: 0.0
            if (amt > 0.004) {
                PaidFromFundInfo(
                    goalId = o.str("goalId", "goal_id").orEmpty(),
                    goalName = o.str("goalName", "goal_name", "name").orEmpty(),
                    amount = roundCents(amt),
                    shortfall = roundCents(max(0.0, o.doubleVal("shortfall") ?: 0.0))
                )
            } else null
        }
        val rolled = sf.array("rolledOver", "rolled_over").orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val due = o.str("dueDate", "due_date") ?: return@mapNotNull null
            RolledOverFundInfo(
                goalId = o.str("goalId", "goal_id").orEmpty(),
                dueDate = due,
                targetAmount = roundCents(o.doubleVal("targetAmount", "target_amount") ?: 0.0)
            )
        }
        return MarkPaidSinkingFundResult(paidFromFund = paid, rolledOver = rolled)
    }

    fun parsePayCardFunds(element: JsonElement): PayCardFundsResult {
        val root = element as? JsonObject ?: return PayCardFundsResult()
        val arr = root.array("cardFunds", "card_funds") ?: return PayCardFundsResult()
        val moves = arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val amt = o.doubleVal("amount", "moved", "used") ?: 0.0
            CardFundMoveInfo(
                goalId = o.str("goalId", "goal_id"),
                goalName = o.str("goalName", "goal_name", "name"),
                amount = roundCents(amt)
            )
        }
        return PayCardFundsResult(moves = moves)
    }

    // --- Lenient JSON Helpers ---

    private fun parseCategorySection(element: JsonElement?): MonthReportSection? {
        if (element == null || element is JsonNull) return null
        val fields = mutableListOf<MonthReportField>()
        when (element) {
            is JsonArray -> {
                element.forEach { el ->
                    val o = el as? JsonObject ?: return@forEach
                    val name = o.str("category", "name", "label") ?: return@forEach
                    val amt = o.doubleVal("amount", "total", "spent", "value")
                    val budget = o.doubleVal("budget", "limit", "monthlyLimit")
                    val text = when {
                        amt != null && budget != null && budget > 0.0 ->
                            "${FormatUtils.formatCurrency(amt)} / ${FormatUtils.formatCurrency(budget)}"
                        amt != null -> FormatUtils.formatCurrency(amt)
                        else -> o.str("value") ?: ""
                    }
                    if (text.isNotBlank()) {
                        fields.add(MonthReportField(label = name, value = text, isCurrency = true, numericValue = amt))
                    }
                }
            }
            is JsonObject -> {
                element.forEach { (k, v) ->
                    val num = (v as? JsonPrimitive)?.let { it.doubleOrNull ?: it.content.toDoubleOrNull() }
                    if (num != null) {
                        fields.add(
                            MonthReportField(
                                label = k,
                                value = FormatUtils.formatCurrency(num),
                                isCurrency = true,
                                numericValue = num
                            )
                        )
                    }
                }
            }
            else -> Unit
        }
        return fields.takeIf { it.isNotEmpty() }?.let {
            MonthReportSection(title = "Spending by Category", fields = it)
        }
    }

    private fun parseNamedListSection(title: String, element: JsonElement?): MonthReportSection? {
        if (element == null || element is JsonNull) return null
        val fields = mutableListOf<MonthReportField>()
        val bullets = mutableListOf<String>()
        when (element) {
            is JsonArray -> {
                element.take(15).forEach { el ->
                    when (el) {
                        is JsonObject -> {
                            val label = el.str("name", "title", "category", "accountName", "label")
                            val amt = el.doubleVal(
                                "amount", "balance", "currentBalance", "spent", "total",
                                "totalRemaining", "currentAmount", "value", "change"
                            )
                            val limit = el.doubleVal("limit", "monthlyLimit", "budget", "targetAmount")
                            val date = el.str("date", "due_date", "dueDate")
                            if (label != null && amt != null) {
                                val right = buildString {
                                    append(FormatUtils.formatCurrency(amt))
                                    if (limit != null && limit > 0.0) {
                                        append(" / ")
                                        append(FormatUtils.formatCurrency(limit))
                                    }
                                    if (!date.isNullOrBlank()) {
                                        append(" (")
                                        append(FormatUtils.formatShortDate(date.take(10)))
                                        append(")")
                                    }
                                }
                                fields.add(MonthReportField(label = label, value = right, isCurrency = true, numericValue = amt))
                            } else {
                                formatJsonItemCompact(el)?.let { bullets.add(it) }
                            }
                        }
                        else -> formatJsonItemCompact(el)?.let { bullets.add(it) }
                    }
                }
            }
            is JsonObject -> {
                element.forEach { (k, v) ->
                    val prim = v as? JsonPrimitive ?: return@forEach
                    val formatted = formatPrimitiveForKey(k, prim) ?: return@forEach
                    fields.add(MonthReportField(label = prettifyKey(k), value = formatted))
                }
            }
            else -> Unit
        }
        return if (fields.isNotEmpty() || bullets.isNotEmpty()) {
            MonthReportSection(title = title, fields = fields, bullets = bullets)
        } else null
    }

    private fun formatJsonItemCompact(el: JsonElement): String? = when (el) {
        is JsonNull -> null
        is JsonPrimitive -> el.contentOrNull?.takeIf { it.isNotBlank() }
        is JsonObject -> {
            val title = el.str("title", "name", "category", "label")
            val detail = el.str("detail", "description", "message", "text")
            val amount = el.doubleVal("amount", "total", "balance", "value")
            listOfNotNull(
                title,
                amount?.let { FormatUtils.formatCurrency(it) },
                detail
            ).filter { it.isNotBlank() }.joinToString(" — ").ifBlank { null }
        }
        is JsonArray -> el.mapNotNull { formatJsonItemCompact(it) }.joinToString(", ").ifBlank { null }
    }

    private fun formatPrimitiveForKey(key: String, p: JsonPrimitive): String? {
        val raw = p.contentOrNull?.trim() ?: return null
        if (raw.isEmpty() || raw.equals("null", ignoreCase = true)) return null
        val lower = key.lowercase()
        val num = p.doubleOrNull ?: raw.toDoubleOrNull()
        if (num != null) {
            return when {
                lower.contains("percent") || lower.contains("rate") ->
                    String.format(Locale.US, "%.1f%%", num)
                lower.contains("count") || lower.contains("days") || lower.contains("number") ->
                    num.toInt().toString()
                lower.contains("amount") || lower.contains("total") || lower.contains("balance") ||
                    lower.contains("income") || lower.contains("spend") || lower.contains("expense") ||
                    lower.contains("net") || lower.contains("debt") || lower.contains("saving") ||
                    lower.contains("cash") || lower.contains("delta") || lower.contains("change") ->
                    FormatUtils.formatCurrency(num)
                else -> raw
            }
        }
        return when (p.booleanOrNull) {
            true -> "Yes"
            false -> "No"
            null -> raw
        }
    }

    private fun prettifyKey(key: String): String {
        val spaced = key
            .replace('_', ' ')
            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .trim()
        return spaced.split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part ->
                part.replaceFirstChar { it.uppercase() }
            }
    }

    fun computeDashboardNetBalance(summary: MonthlySummaryDto?): Double? {
        val previous = summary?.previousMonthNetFlow ?: return null
        val current = summary.netFlow ?: return null
        if (!previous.isFinite() || !current.isFinite()) return null
        val rounded = round((previous + current) * 100.0) / 100.0
        return if (rounded == 0.0) 0.0 else rounded
    }

    fun parseDashboardMonthIncome(summary: MonthlySummaryDto?): Double? {
        val value = summary?.totalIncome ?: return null
        if (!value.isFinite()) return null
        val rounded = round(value * 100.0) / 100.0
        return if (rounded == 0.0) 0.0 else rounded
    }

    fun parseDashboardMonthSpending(summary: MonthlySummaryDto?): Double? {
        val value = summary?.totalSpending ?: return null
        if (!value.isFinite()) return null
        val rounded = round(value * 100.0) / 100.0
        return if (rounded == 0.0) 0.0 else rounded
    }

    private fun JsonObject.str(vararg keys: String): String? {
        for (k in keys) {
            val v = (this[k] as? JsonPrimitive)?.contentOrNull?.trim()
            if (!v.isNullOrEmpty() && !v.equals("null", ignoreCase = true)) return v
        }
        return null
    }

    private fun JsonObject.doubleVal(vararg keys: String): Double? {
        for (k in keys) {
            val prim = this[k] as? JsonPrimitive ?: continue
            val d = prim.doubleOrNull ?: prim.contentOrNull?.trim()?.toDoubleOrNull()
            if (d != null) return d
        }
        return null
    }

    private fun JsonObject.intVal(vararg keys: String): Int? {
        for (k in keys) {
            val prim = this[k] as? JsonPrimitive ?: continue
            val i = prim.intOrNull ?: prim.doubleOrNull?.toInt() ?: prim.contentOrNull?.trim()?.toIntOrNull()
            if (i != null) return i
        }
        return null
    }

    private fun JsonObject.boolVal(vararg keys: String): Boolean? {
        for (k in keys) {
            val prim = this[k] as? JsonPrimitive ?: continue
            val b = prim.booleanOrNull
            if (b != null) return b
        }
        return null
    }

    private fun JsonObject.array(vararg keys: String): JsonArray? {
        for (k in keys) {
            val a = this[k] as? JsonArray
            if (a != null) return a
        }
        return null
    }

    private fun JsonObject.obj(vararg keys: String): JsonObject? {
        for (k in keys) {
            val o = this[k] as? JsonObject
            if (o != null) return o
        }
        return null
    }
}
