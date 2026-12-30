package com.example.domain

import com.example.data.model.CategoryBudget
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.round

enum class BudgetAlertSeverity {
    APPROACHING,
    EXCEEDED
}

data class BudgetAlert(
    val category: String,
    val spent: Double,
    val limit: Double,
    val percentUsed: Double,
    val remaining: Double,
    val severity: BudgetAlertSeverity,
    val yearMonth: YearMonth
) {
    /** Unique key per month, category, and severity tier for dismissal & notification deduplication. */
    val alertKey: String = "${yearMonth}_${category}_${severity.name}"

    val overAmount: Double = if (spent > limit) round((spent - limit) * 100.0) / 100.0 else 0.0
}

object BudgetAlertEngine {

    val SUPPORTED_THRESHOLDS = listOf(70, 80, 85, 90)

    fun evaluate(
        transactions: List<Transaction>,
        budgets: List<CategoryBudget>,
        yearMonth: YearMonth,
        warningThresholdPercent: Int = 80,
        today: LocalDate = FormatUtils.torontoToday()
    ): List<BudgetAlert> {
        if (budgets.isEmpty()) return emptyList()
        val threshold = warningThresholdPercent.coerceIn(50, 99).toDouble()

        val spendingByCategory = transactions
            .asSequence()
            .filter {
                it.type == TransactionType.EXPENSE &&
                    OverviewSummary.countsTowardMonthTotals(
                        tx = it,
                        month = yearMonth,
                        today = today
                    )
            }
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        return budgets
            .asSequence()
            .filter { it.monthlyLimit > 0.0 }
            .mapNotNull { budget ->
                val spent = spendingByCategory[budget.category] ?: 0.0
                if (spent <= 0.0) return@mapNotNull null
                val pct = (spent / budget.monthlyLimit) * 100.0
                val severity = when {
                    pct >= 100.0 -> BudgetAlertSeverity.EXCEEDED
                    pct >= threshold -> BudgetAlertSeverity.APPROACHING
                    else -> return@mapNotNull null
                }
                BudgetAlert(
                    category = budget.category,
                    spent = round(spent * 100.0) / 100.0,
                    limit = budget.monthlyLimit,
                    percentUsed = pct,
                    remaining = round((budget.monthlyLimit - spent) * 100.0) / 100.0,
                    severity = severity,
                    yearMonth = yearMonth
                )
            }
            .sortedWith(
                compareByDescending<BudgetAlert> { it.severity == BudgetAlertSeverity.EXCEEDED }
                    .thenByDescending { it.percentUsed }
            )
            .toList()
    }
}
