package com.example.domain

import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.isAdjustment
import java.time.Duration
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round

enum class OverviewMonthRelation {
    PAST,
    CURRENT,
    FUTURE
}

data class OverviewMonthServerSummary(
    val month: YearMonth,
    val income: Double?,
    val expenses: Double?,
    val netFlow: Double?,
    val netBalance: Double?
)

data class OverviewMonthMetrics(
    val income: Double,
    val expenses: Double,
    val net: Double,
    val netBalance: Double,
    val isFromServer: Boolean
)

/**
 * Pure Kotlin rules for Overview month selection, labels, captions, fallback math,
 * stale-response gating, and Toronto midnight month rollover.
 */
object OverviewMonth {
    val TORONTO_ZONE: ZoneId = ZoneId.of("America/Toronto")

    fun relation(selectedMonth: YearMonth, currentMonth: YearMonth): OverviewMonthRelation = when {
        selectedMonth.isBefore(currentMonth) -> OverviewMonthRelation.PAST
        selectedMonth.isAfter(currentMonth) -> OverviewMonthRelation.FUTURE
        else -> OverviewMonthRelation.CURRENT
    }

    fun isCurrentMonth(selectedMonth: YearMonth, currentMonth: YearMonth): Boolean =
        selectedMonth == currentMonth

    fun monthDisplayName(month: YearMonth): String =
        month.month.getDisplayName(TextStyle.FULL, Locale.US)

    fun heroLabel(selectedMonth: YearMonth, currentMonth: YearMonth): String {
        val monthName = monthDisplayName(selectedMonth)
        return if (selectedMonth.year == currentMonth.year) {
            "Net in $monthName"
        } else {
            "Net in $monthName ${selectedMonth.year}"
        }
    }

    fun heroPill(selectedMonth: YearMonth, currentMonth: YearMonth): String? = when (
        relation(selectedMonth, currentMonth)
    ) {
        OverviewMonthRelation.PAST -> "Past month"
        OverviewMonthRelation.FUTURE -> "Planned"
        OverviewMonthRelation.CURRENT -> null
    }

    fun heroCaption(income: Double, expenses: Double): String {
        val formattedIn = FormatUtils.formatCurrency(abs(income), showCents = false)
        val formattedOut = FormatUtils.formatCurrency(abs(expenses), showCents = false)
        return "In $formattedIn · Out $formattedOut"
    }

    fun isNegativeAmount(amount: Double): Boolean = amount < -0.004

    fun netBalanceCaption(selectedMonth: YearMonth, currentMonth: YearMonth): String {
        if (selectedMonth == currentMonth) {
            return "Last month + this month"
        }
        val previousMonth = selectedMonth.minusMonths(1)
        val prevName = monthDisplayName(previousMonth)
        val selectedName = monthDisplayName(selectedMonth)
        return if (previousMonth.year == selectedMonth.year) {
            "$prevName + $selectedName"
        } else {
            "$prevName ${previousMonth.year} + $selectedName ${selectedMonth.year}"
        }
    }

    fun emptyUpcomingBillsMessage(selectedMonth: YearMonth, currentMonth: YearMonth): String {
        if (selectedMonth == currentMonth) {
            return "All bills for this month are paid."
        }
        return "No unpaid bills in ${monthDisplayName(selectedMonth)}."
    }

    fun computeLocalMonthTotals(
        transactions: List<Transaction>,
        month: YearMonth
    ): Pair<Double, Double> {
        val prefix = month.toString()
        var income = 0.0
        var expenses = 0.0
        for (tx in transactions) {
            if (tx.deletedAt != null || tx.isAdjustment()) continue
            if (!tx.date.startsWith(prefix)) continue
            when (tx.type) {
                TransactionType.INCOME -> income += tx.amount
                TransactionType.EXPENSE -> expenses += tx.amount
                TransactionType.TRANSFER -> Unit
            }
        }
        return roundCents(income) to roundCents(expenses)
    }

    fun computeLocalMetrics(
        transactions: List<Transaction>,
        selectedMonth: YearMonth
    ): OverviewMonthMetrics {
        val (income, expenses) = computeLocalMonthTotals(transactions, selectedMonth)
        val net = roundCents(income - expenses)
        val (prevIncome, prevExpenses) = computeLocalMonthTotals(
            transactions = transactions,
            month = selectedMonth.minusMonths(1)
        )
        val prevNet = roundCents(prevIncome - prevExpenses)
        val netBalance = roundCents(prevNet + net)
        return OverviewMonthMetrics(
            income = income,
            expenses = expenses,
            net = net,
            netBalance = netBalance,
            isFromServer = false
        )
    }

    fun shouldApplyServerResponse(
        requestedMonth: YearMonth,
        currentlySelectedMonth: YearMonth
    ): Boolean = requestedMonth == currentlySelectedMonth

    fun resolveOtherMonthMetrics(
        selectedMonth: YearMonth,
        cachedServerSummaries: Map<YearMonth, OverviewMonthServerSummary>,
        transactions: List<Transaction>
    ): OverviewMonthMetrics {
        val local = computeLocalMetrics(transactions, selectedMonth)
        val server = cachedServerSummaries[selectedMonth] ?: return local
        if (server.month != selectedMonth) return local

        val serverIncome = server.income?.takeIf { it.isFinite() }
        val serverExpenses = server.expenses?.takeIf { it.isFinite() }
        val serverNetFlow = server.netFlow?.takeIf { it.isFinite() }
        val serverNetBalance = server.netBalance?.takeIf { it.isFinite() }

        val hasServerMonthlyTotals = serverIncome != null && serverExpenses != null
        val income = if (hasServerMonthlyTotals) roundCents(serverIncome!!) else local.income
        val expenses = if (hasServerMonthlyTotals) roundCents(serverExpenses!!) else local.expenses
        val net = when {
            serverNetFlow != null -> roundCents(serverNetFlow)
            hasServerMonthlyTotals -> roundCents(income - expenses)
            else -> local.net
        }
        val netBalance = if (serverNetBalance != null) {
            roundCents(serverNetBalance)
        } else {
            local.netBalance
        }
        val usedServer = hasServerMonthlyTotals || serverNetFlow != null || serverNetBalance != null
        return OverviewMonthMetrics(
            income = income,
            expenses = expenses,
            net = net,
            netBalance = netBalance,
            isFromServer = usedServer
        )
    }

    fun resolveMonthRollover(
        selectedMonth: YearMonth,
        previousCurrentMonth: YearMonth,
        newCurrentMonth: YearMonth
    ): YearMonth {
        if (previousCurrentMonth == newCurrentMonth) return selectedMonth
        return if (selectedMonth == previousCurrentMonth) {
            newCurrentMonth
        } else {
            selectedMonth
        }
    }

    fun millisUntilNextTorontoMidnight(now: ZonedDateTime): Long {
        val torontoNow = now.withZoneSameInstant(TORONTO_ZONE)
        val nextMidnight = torontoNow.toLocalDate().plusDays(1).atStartOfDay(TORONTO_ZONE)
        return Duration.between(torontoNow, nextMidnight).toMillis().coerceAtLeast(1_000L)
    }

    private fun roundCents(value: Double): Double {
        val rounded = round(value * 100.0) / 100.0
        return if (rounded == 0.0) 0.0 else rounded
    }
}
