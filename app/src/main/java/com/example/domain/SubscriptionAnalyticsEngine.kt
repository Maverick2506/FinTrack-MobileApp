package com.example.domain

import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.isAdjustment
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.roundToLong

data class TrackedSubscription(
    val transaction: Transaction,
    val seriesKey: String,
    val monthlyEquivalent: Double,
    val annualEquivalent: Double,
    val nextRenewalDate: LocalDate?,
    val daysUntilRenewal: Int?,
    val cycleProgress: Float,
    val isWithinAlertWindow: Boolean,
    val isOverdue: Boolean,
    val shareOfMonthlyTotal: Float
)

data class SubscriptionCategoryCost(
    val category: String,
    val monthlyCost: Double,
    val count: Int,
    val share: Float
)

data class SubscriptionCycleCost(
    val recurrence: Recurrence,
    val monthlyCost: Double,
    val count: Int
)

data class SubscriptionSummary(
    val activeSubscriptions: List<TrackedSubscription>,
    val totalMonthlyCost: Double,
    val totalAnnualCost: Double,
    val dailyAverageCost: Double,
    val dueNext7DaysAmount: Double,
    val dueNext7DaysCount: Int,
    val dueNext30DaysAmount: Double,
    val dueNext30DaysCount: Int,
    val renewalAlerts: List<TrackedSubscription>,
    val upcoming30Days: List<TrackedSubscription>,
    val categoryBreakdown: List<SubscriptionCategoryCost>,
    val cycleBreakdown: List<SubscriptionCycleCost>
)

/**
 * Pure domain analytics engine for recurring subscriptions:
 * - Deduplicates recurring series so historical paid records never double-count monthly totals
 * - Normalizes weekly, bi-weekly, monthly, and yearly plans to exact monthly & annual costs
 * - Computes renewal countdowns, cycle completion progress, 7d/30d cashflow totals, and alert lists
 */
object SubscriptionAnalyticsEngine {

    fun analyze(
        recurringExpenses: List<Transaction>,
        leadDays: Int = 3,
        today: LocalDate = FormatUtils.torontoToday()
    ): SubscriptionSummary {
        val activeOnly = recurringExpenses.filter {
            it.deletedAt == null &&
                it.type == TransactionType.EXPENSE &&
                !it.isAdjustment() &&
                it.recurrence != Recurrence.NONE
        }

        if (activeOnly.isEmpty()) {
            return SubscriptionSummary(
                activeSubscriptions = emptyList(),
                totalMonthlyCost = 0.0,
                totalAnnualCost = 0.0,
                dailyAverageCost = 0.0,
                dueNext7DaysAmount = 0.0,
                dueNext7DaysCount = 0,
                dueNext30DaysAmount = 0.0,
                dueNext30DaysCount = 0,
                renewalAlerts = emptyList(),
                upcoming30Days = emptyList(),
                categoryBreakdown = emptyList(),
                cycleBreakdown = emptyList()
            )
        }

        val window = leadDays.coerceIn(1, 30)

        // Deduplicate by recurring series: prefer unpaid upcoming item if present, otherwise latest occurrence
        val deduplicated = activeOnly
            .groupBy { seriesKeyOf(it) }
            .map { (key, rows) ->
                val representative = rows
                    .filter { !it.isPaid }
                    .minByOrNull { it.date }
                    ?: rows.maxByOrNull { it.date }
                    ?: rows.first()
                key to representative
            }

        val rawMonthlyTotal = deduplicated.sumOf { (_, tx) ->
            roundCents(tx.amount * tx.recurrence.monthlyMultiplier)
        }
        val totalMonthly = roundCents(rawMonthlyTotal)
        val totalAnnual = roundCents(totalMonthly * 12.0)
        val dailyAvg = roundCents(totalMonthly / 30.4375)

        val tracked = deduplicated.map { (key, tx) ->
            val monthlyEq = roundCents(tx.amount * tx.recurrence.monthlyMultiplier)
            val annualEq = roundCents(monthlyEq * 12.0)
            val nextDate = BillReminderEngine.nextDueDateForSubscription(tx, today)
            val daysUntil = nextDate?.let { ChronoUnit.DAYS.between(today, it).toInt() }
            val cycleDays = cycleLengthDays(tx.recurrence)
            val cycleProgress = when {
                daysUntil == null -> 0.5f
                daysUntil <= 0 -> 1f
                else -> (1f - (daysUntil.toFloat() / cycleDays.toFloat())).coerceIn(0.05f, 1f)
            }
            val isOverdue = daysUntil != null && daysUntil < 0
            val isWithinAlert = daysUntil != null && daysUntil <= window
            val share = if (totalMonthly > 0.0) (monthlyEq / totalMonthly).toFloat().coerceIn(0f, 1f) else 0f

            TrackedSubscription(
                transaction = tx,
                seriesKey = key,
                monthlyEquivalent = monthlyEq,
                annualEquivalent = annualEq,
                nextRenewalDate = nextDate,
                daysUntilRenewal = daysUntil,
                cycleProgress = cycleProgress,
                isWithinAlertWindow = isWithinAlert,
                isOverdue = isOverdue,
                shareOfMonthlyTotal = share
            )
        }.sortedWith(
            compareBy<TrackedSubscription> { it.daysUntilRenewal ?: Int.MAX_VALUE }
                .thenByDescending { it.monthlyEquivalent }
        )

        val dueNext7 = tracked.filter { (it.daysUntilRenewal ?: Int.MAX_VALUE) in -30..7 }
        val dueNext30 = tracked.filter { (it.daysUntilRenewal ?: Int.MAX_VALUE) in -30..30 }
        val alerts = tracked.filter { it.isWithinAlertWindow }

        val categoryBreakdown = tracked
            .groupBy { it.transaction.category }
            .map { (cat, items) ->
                val catMonthly = roundCents(items.sumOf { it.monthlyEquivalent })
                SubscriptionCategoryCost(
                    category = cat,
                    monthlyCost = catMonthly,
                    count = items.size,
                    share = if (totalMonthly > 0.0) (catMonthly / totalMonthly).toFloat().coerceIn(0f, 1f) else 0f
                )
            }
            .sortedByDescending { it.monthlyCost }

        val cycleBreakdown = tracked
            .groupBy { it.transaction.recurrence }
            .map { (rec, items) ->
                SubscriptionCycleCost(
                    recurrence = rec,
                    monthlyCost = roundCents(items.sumOf { it.monthlyEquivalent }),
                    count = items.size
                )
            }
            .sortedByDescending { it.monthlyCost }

        return SubscriptionSummary(
            activeSubscriptions = tracked,
            totalMonthlyCost = totalMonthly,
            totalAnnualCost = totalAnnual,
            dailyAverageCost = dailyAvg,
            dueNext7DaysAmount = roundCents(dueNext7.sumOf { it.transaction.amount }),
            dueNext7DaysCount = dueNext7.size,
            dueNext30DaysAmount = roundCents(dueNext30.sumOf { it.transaction.amount }),
            dueNext30DaysCount = dueNext30.size,
            renewalAlerts = alerts,
            upcoming30Days = dueNext30,
            categoryBreakdown = categoryBreakdown,
            cycleBreakdown = cycleBreakdown
        )
    }

    private fun seriesKeyOf(tx: Transaction): String {
        return tx.recurringGroupId ?: "${tx.name.trim().lowercase()}_${tx.recurrence.name}"
    }

    private fun cycleLengthDays(recurrence: Recurrence): Int = when (recurrence) {
        Recurrence.WEEKLY -> 7
        Recurrence.BI_WEEKLY -> 14
        Recurrence.MONTHLY -> 30
        Recurrence.YEARLY -> 365
        Recurrence.NONE -> 30
    }

    private fun roundCents(v: Double): Double = (max(0.0, v) * 100.0).roundToLong() / 100.0
}
