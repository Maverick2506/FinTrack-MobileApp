package com.example.domain

import com.example.data.model.CreditCard
import com.example.data.model.Debt
import com.example.data.model.Recurrence
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

enum class PayoffStrategy(
    val label: String,
    val shortName: String,
    val tagline: String
) {
    AVALANCHE(
        label = "Avalanche (Highest APR)",
        shortName = "Avalanche",
        tagline = "Highest APR first · Minimizes total interest"
    ),
    SNOWBALL(
        label = "Snowball (Lowest Balance)",
        shortName = "Snowball",
        tagline = "Smallest balance first · Fastest quick wins"
    )
}

data class DebtSimulationDetail(
    val id: String,
    val name: String,
    val originalBalance: Double,
    val apr: Double,
    val hasApr: Boolean,
    val minPayment: Double,
    val priorityRank: Int,
    val payoffMonth: Int?,
    val payoffDate: String?,
    val totalInterest: Double,
    val isSolvent: Boolean,
    val solvencyInterest: Double,
    val isCreditCard: Boolean = false
)

data class PayoffChartPoint(
    val month: Int,
    val date: String,
    val balance: Double
)

data class MonthlyPayoffStep(
    val month: Int,
    val date: String,
    val totalPayment: Double,
    val principalPaid: Double,
    val interestPaid: Double,
    val endingBalance: Double,
    val paidOffNames: List<String> = emptyList()
)

data class DebtSimulationResult(
    val debtFreeMonth: Int?,
    val debtFreeDate: String?,
    val firstPayoffMonth: Int?,
    val firstPayoffDate: String?,
    val firstPayoffName: String?,
    val totalInterest: Double,
    val totalPaid: Double,
    val perDebt: List<DebtSimulationDetail>,
    val chartSeries: List<PayoffChartPoint>,
    val schedule: List<MonthlyPayoffStep>,
    val hasInsolventDebt: Boolean
)

data class ComparisonChartPoint(
    val month: Int,
    val date: String,
    val baselineBalance: Double,
    val plannedBalance: Double
)

data class MultiStrategyChartPoint(
    val month: Int,
    val date: String,
    val baselineBalance: Double,
    val avalancheBalance: Double,
    val snowballBalance: Double
)

data class PayoffComparisonResult(
    val baseline: DebtSimulationResult,
    val planned: DebtSimulationResult,
    val interestSaved: Double,
    val monthsSaved: Int,
    val combinedSeries: List<ComparisonChartPoint>
)

data class HeadToHeadPayoffComparison(
    val baseline: DebtSimulationResult,
    val avalanche: DebtSimulationResult,
    val snowball: DebtSimulationResult,
    val selectedStrategy: PayoffStrategy,
    val selectedPlan: DebtSimulationResult,
    val interestSavedVsBaseline: Double,
    val monthsSavedVsBaseline: Int,
    val avalancheInterestAdvantage: Double,
    val snowballFirstWinMonthsEarlier: Int,
    val chartSeries: List<MultiStrategyChartPoint>
)

object DebtMath {

    private const val CARD_ID_PREFIX = "cc_plan_"

    private fun roundCents(v: Double): Double = round(v * 100.0) / 100.0

    fun normalizeMonthlyPayment(payment: Double, frequency: Recurrence): Double {
        return when (frequency) {
            Recurrence.WEEKLY -> (payment * 52.0) / 12.0
            Recurrence.BI_WEEKLY -> (payment * 26.0) / 12.0
            Recurrence.YEARLY -> payment / 12.0
            else -> payment
        }
    }

    fun getPeriodInterest(balance: Double, apr: Double): Double {
        if (balance <= 0.0 || apr <= 0.0) return 0.0
        return roundCents((balance * apr) / 100.0 / 12.0)
    }

    fun checkSolvency(balance: Double, monthlyPayment: Double, apr: Double): Pair<Boolean, Double> {
        if (balance <= 0.0) return true to 0.0
        val monthlyRate = apr / 100.0 / 12.0
        val monthlyInterest = balance * monthlyRate
        val solvent = !(monthlyRate > 0.0 && monthlyPayment <= monthlyInterest)
        return solvent to roundCents(monthlyInterest)
    }

    fun weightedAverageApr(debts: List<Debt>): Double {
        val active = debts.filter { it.isActive && it.totalRemaining > 0.0 }
        val totalBal = active.sumOf { it.totalRemaining }
        if (totalBal <= 0.0) return 0.0
        val weightedSum = active.sumOf { it.totalRemaining * (it.interestRate ?: 0.0) }
        return roundCents(weightedSum / totalBal)
    }

    fun creditCardsAsDebts(cards: List<CreditCard>): List<Debt> {
        return cards.mapNotNull { card ->
            val bal = roundCents(card.currentBalance)
            if (bal <= 0.0) return@mapNotNull null
            val estMin = roundCents(max(25.0, bal * 0.03)).coerceAtMost(bal)
            Debt(
                id = "$CARD_ID_PREFIX${card.id}",
                name = "${card.name} (Card)",
                totalAmount = max(bal, card.creditLimit),
                totalRemaining = bal,
                monthlyPayment = estMin,
                paymentFrequency = Recurrence.MONTHLY,
                interestRate = card.apr,
                autoPay = false,
                isActive = true
            )
        }
    }

    private data class MutableDebt(
        val id: String,
        val name: String,
        var balance: Double,
        val originalBalance: Double,
        val minPayment: Double,
        val apr: Double,
        val hasApr: Boolean,
        val isSolvent: Boolean,
        val solvencyInterest: Double,
        val isCreditCard: Boolean,
        var priorityRank: Int = 0,
        var payoffMonth: Int? = null,
        var payoffDate: String? = null,
        var totalInterest: Double = 0.0
    )

    private fun strategyComparator(strategy: PayoffStrategy): Comparator<MutableDebt> {
        return Comparator { a, b ->
            when (strategy) {
                PayoffStrategy.SNOWBALL -> {
                    val cmp = a.balance.compareTo(b.balance)
                    if (cmp != 0) cmp else b.apr.compareTo(a.apr)
                }
                PayoffStrategy.AVALANCHE -> {
                    val cmp = b.apr.compareTo(a.apr)
                    if (cmp != 0) cmp else a.balance.compareTo(b.balance)
                }
            }
        }
    }

    fun simulate(
        rawDebts: List<Debt>,
        extraPerMonth: Double = 0.0,
        strategy: PayoffStrategy = PayoffStrategy.AVALANCHE,
        baseDate: LocalDate = FormatUtils.torontoToday(),
        lumpSum: Double = 0.0
    ): DebtSimulationResult {
        val extra = max(0.0, extraPerMonth)
        val initialLumpSum = max(0.0, lumpSum)
        val tracked = rawDebts.mapNotNull { d ->
            val bal = roundCents(max(0.0, d.totalRemaining))
            if (bal <= 0.0 || !d.isActive) return@mapNotNull null
            val minPay = normalizeMonthlyPayment(d.monthlyPayment, d.paymentFrequency)
            val apr = d.interestRate ?: 0.0
            val (solvent, monthlyInt) = checkSolvency(bal, minPay, apr)
            MutableDebt(
                id = d.id,
                name = d.name,
                balance = bal,
                originalBalance = bal,
                minPayment = minPay,
                apr = apr,
                hasApr = d.interestRate != null,
                isSolvent = solvent,
                solvencyInterest = monthlyInt,
                isCreditCard = d.id.startsWith(CARD_ID_PREFIX)
            )
        }

        if (tracked.isEmpty()) {
            return DebtSimulationResult(
                debtFreeMonth = 0,
                debtFreeDate = baseDate.toString(),
                firstPayoffMonth = null,
                firstPayoffDate = null,
                firstPayoffName = null,
                totalInterest = 0.0,
                totalPaid = 0.0,
                perDebt = emptyList(),
                chartSeries = listOf(PayoffChartPoint(0, baseDate.toString(), 0.0)),
                schedule = emptyList(),
                hasInsolventDebt = false
            )
        }

        // Assign initial strategy priority rank (#1, #2, ...)
        val initialOrdered = tracked.sortedWith(strategyComparator(strategy))
        initialOrdered.forEachIndexed { idx, d -> d.priorityRank = idx + 1 }

        val hasInsolvent = tracked.any { !it.isSolvent }
        var totalInterest = 0.0
        var totalPaid = 0.0
        var pendingLumpSum = initialLumpSum

        val series = mutableListOf(
            PayoffChartPoint(
                month = 0,
                date = baseDate.toString(),
                balance = roundCents(tracked.sumOf { it.balance })
            )
        )
        val schedule = mutableListOf<MonthlyPayoffStep>()

        var currentMonth = 0
        val maxMonths = 360
        while (currentMonth < maxMonths) {
            val active = tracked.filter { it.balance > 0.0 }
            if (active.isEmpty()) break

            currentMonth++
            val monthDate = baseDate.plusMonths(currentMonth.toLong())
            var monthInterest = 0.0
            var monthPayment = 0.0

            // 1. Accrue monthly interest on active balances
            for (debt in active) {
                val interest = getPeriodInterest(debt.balance, debt.apr)
                debt.balance = roundCents(debt.balance + interest)
                debt.totalInterest = roundCents(debt.totalInterest + interest)
                monthInterest = roundCents(monthInterest + interest)
                totalInterest = roundCents(totalInterest + interest)
            }

            // 2. Pay required minimums on all active debts; any surplus rolls into the snowball/avalanche pool
            var rollover = extra + pendingLumpSum
            pendingLumpSum = 0.0

            for (debt in active) {
                val payment = min(debt.balance, debt.minPayment)
                debt.balance = roundCents(debt.balance - payment)
                monthPayment = roundCents(monthPayment + payment)
                val freed = debt.minPayment - payment
                if (freed > 0.0) rollover += freed
            }

            // 3. Rollover minimum payments from debts paid off in earlier months
            tracked.filter { it.payoffMonth != null && it.payoffMonth!! < currentMonth }
                .forEach { rollover += it.minPayment }

            // 4. Direct entire rollover pool to priority targets according to strategy
            val stillActive = tracked.filter { it.balance > 0.0 }.sortedWith(strategyComparator(strategy))
            for (target in stillActive) {
                if (rollover <= 0.0) break
                val pay = min(target.balance, rollover)
                target.balance = roundCents(target.balance - pay)
                monthPayment = roundCents(monthPayment + pay)
                rollover = roundCents(rollover - pay)
            }

            // 5. Record newly paid-off debts this month
            val newlyPaidOff = mutableListOf<String>()
            for (debt in active) {
                if (debt.balance <= 0.005 && debt.payoffMonth == null) {
                    debt.balance = 0.0
                    debt.payoffMonth = currentMonth
                    debt.payoffDate = monthDate.toString()
                    newlyPaidOff.add(debt.name)
                }
            }

            totalPaid = roundCents(totalPaid + monthPayment)
            val totalBal = roundCents(tracked.sumOf { max(0.0, it.balance) })
            val monthPrincipal = max(0.0, roundCents(monthPayment - monthInterest))

            series.add(PayoffChartPoint(currentMonth, monthDate.toString(), totalBal))
            schedule.add(
                MonthlyPayoffStep(
                    month = currentMonth,
                    date = monthDate.toString(),
                    totalPayment = monthPayment,
                    principalPaid = monthPrincipal,
                    interestPaid = monthInterest,
                    endingBalance = totalBal,
                    paidOffNames = newlyPaidOff
                )
            )
            if (totalBal <= 0.0) break
        }

        val allPaid = tracked.all { it.balance <= 0.005 }
        val debtFreeMonth = if (allPaid) currentMonth else null
        val debtFreeDate = debtFreeMonth?.let { baseDate.plusMonths(it.toLong()).toString() }

        val firstPaid = tracked
            .filter { it.payoffMonth != null }
            .minByOrNull { it.payoffMonth ?: Int.MAX_VALUE }

        val details = tracked
            .sortedBy { it.priorityRank }
            .map {
                DebtSimulationDetail(
                    id = it.id,
                    name = it.name,
                    originalBalance = it.originalBalance,
                    apr = it.apr,
                    hasApr = it.hasApr,
                    minPayment = it.minPayment,
                    priorityRank = it.priorityRank,
                    payoffMonth = it.payoffMonth,
                    payoffDate = it.payoffDate,
                    totalInterest = roundCents(it.totalInterest),
                    isSolvent = it.isSolvent,
                    solvencyInterest = it.solvencyInterest,
                    isCreditCard = it.isCreditCard
                )
            }

        return DebtSimulationResult(
            debtFreeMonth = debtFreeMonth,
            debtFreeDate = debtFreeDate,
            firstPayoffMonth = firstPaid?.payoffMonth,
            firstPayoffDate = firstPaid?.payoffDate,
            firstPayoffName = firstPaid?.name,
            totalInterest = roundCents(totalInterest),
            totalPaid = roundCents(totalPaid),
            perDebt = details,
            chartSeries = series,
            schedule = schedule,
            hasInsolventDebt = hasInsolvent
        )
    }

    fun comparePlans(
        debts: List<Debt>,
        extraPerMonth: Double,
        strategy: PayoffStrategy,
        lumpSum: Double = 0.0
    ): PayoffComparisonResult {
        val baseline = simulate(debts, 0.0, PayoffStrategy.AVALANCHE, lumpSum = 0.0)
        val planned = simulate(debts, extraPerMonth, strategy, lumpSum = lumpSum)
        val interestSaved = max(0.0, roundCents(baseline.totalInterest - planned.totalInterest))
        val monthsSaved = if (baseline.debtFreeMonth != null && planned.debtFreeMonth != null) {
            max(0, baseline.debtFreeMonth - planned.debtFreeMonth)
        } else 0

        val maxLen = max(baseline.chartSeries.size, planned.chartSeries.size)
        val combined = (0 until maxLen).map { i ->
            val basePt = baseline.chartSeries.getOrNull(i) ?: baseline.chartSeries.last()
            val planPt = planned.chartSeries.getOrNull(i) ?: planned.chartSeries.last()
            ComparisonChartPoint(
                month = i,
                date = planPt.date,
                baselineBalance = max(0.0, basePt.balance),
                plannedBalance = max(0.0, planPt.balance)
            )
        }

        return PayoffComparisonResult(
            baseline = baseline,
            planned = planned,
            interestSaved = interestSaved,
            monthsSaved = monthsSaved,
            combinedSeries = combined
        )
    }

    fun compareAllStrategies(
        debts: List<Debt>,
        extraPerMonth: Double,
        selectedStrategy: PayoffStrategy,
        lumpSum: Double = 0.0,
        baseDate: LocalDate = FormatUtils.torontoToday()
    ): HeadToHeadPayoffComparison {
        val baseline = simulate(debts, 0.0, PayoffStrategy.AVALANCHE, baseDate = baseDate, lumpSum = 0.0)
        val avalanche = simulate(debts, extraPerMonth, PayoffStrategy.AVALANCHE, baseDate = baseDate, lumpSum = lumpSum)
        val snowball = simulate(debts, extraPerMonth, PayoffStrategy.SNOWBALL, baseDate = baseDate, lumpSum = lumpSum)
        val selectedPlan = if (selectedStrategy == PayoffStrategy.AVALANCHE) avalanche else snowball

        val interestSavedVsBaseline = max(0.0, roundCents(baseline.totalInterest - selectedPlan.totalInterest))
        val monthsSavedVsBaseline = if (baseline.debtFreeMonth != null && selectedPlan.debtFreeMonth != null) {
            max(0, baseline.debtFreeMonth - selectedPlan.debtFreeMonth)
        } else 0

        val avalancheInterestAdvantage = max(0.0, roundCents(snowball.totalInterest - avalanche.totalInterest))
        val snowballFirstWinMonthsEarlier = if (
            avalanche.firstPayoffMonth != null && snowball.firstPayoffMonth != null
        ) {
            max(0, avalanche.firstPayoffMonth - snowball.firstPayoffMonth)
        } else 0

        val maxLen = max(
            baseline.chartSeries.size,
            max(avalanche.chartSeries.size, snowball.chartSeries.size)
        )
        val series = (0 until maxLen).map { i ->
            val basePt = baseline.chartSeries.getOrNull(i) ?: baseline.chartSeries.last()
            val avPt = avalanche.chartSeries.getOrNull(i) ?: avalanche.chartSeries.last()
            val snPt = snowball.chartSeries.getOrNull(i) ?: snowball.chartSeries.last()
            val date = basePt.date
            MultiStrategyChartPoint(
                month = i,
                date = date,
                baselineBalance = max(0.0, basePt.balance),
                avalancheBalance = max(0.0, avPt.balance),
                snowballBalance = max(0.0, snPt.balance)
            )
        }

        return HeadToHeadPayoffComparison(
            baseline = baseline,
            avalanche = avalanche,
            snowball = snowball,
            selectedStrategy = selectedStrategy,
            selectedPlan = selectedPlan,
            interestSavedVsBaseline = interestSavedVsBaseline,
            monthsSavedVsBaseline = monthsSavedVsBaseline,
            avalancheInterestAdvantage = avalancheInterestAdvantage,
            snowballFirstWinMonthsEarlier = snowballFirstWinMonthsEarlier,
            chartSeries = series
        )
    }
}
