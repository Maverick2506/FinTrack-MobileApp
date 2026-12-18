package com.example.domain

import com.example.data.model.AccountType
import com.example.data.model.FinTrackSettings
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.round

data class ForecastDayPoint(
    val date: String,
    val balance: Double,
    val delta: Double
)

data class CashForecast(
    val safeToSpend: Double,
    val lowestBalance: Double,
    val lowestDate: String,
    val buffer: Double,
    val isLow: Boolean,
    val nextPayday: String?,
    val nextPayAmount: Double?,
    val days: List<ForecastDayPoint>
)

object ForecastEngine {

    private fun roundCents(v: Double): Double = round(v * 100.0) / 100.0

    fun compute(
        settings: FinTrackSettings,
        transactions: List<Transaction>,
        horizonDays: Int = 60,
        today: LocalDate = FormatUtils.torontoToday()
    ): CashForecast {
        val activeTx = transactions.filter { it.deletedAt == null }
        val endDate = today.plusDays(horizonDays.toLong())

        // Map day -> net cash delta affecting Checking
        val deltas = mutableMapOf<LocalDate, Double>()
        var nextPayday: LocalDate? = null
        var nextPayAmount: Double? = null

        // 1. Unpaid upcoming transactions affecting Checking
        for (tx in activeTx) {
            if (tx.isPaid) continue
            val d = FormatUtils.parseDateOrNull(tx.date) ?: continue
            if (d.isAfter(endDate)) continue
            val effectiveDate = if (d.isBefore(today)) today else d

            when (tx.type) {
                TransactionType.INCOME -> {
                    deltas[effectiveDate] = (deltas[effectiveDate] ?: 0.0) + tx.amount
                    if (nextPayday == null || effectiveDate.isBefore(nextPayday)) {
                        nextPayday = effectiveDate
                        nextPayAmount = tx.amount
                    }
                }
                TransactionType.EXPENSE -> {
                    if (tx.accountType == AccountType.CHECKING) {
                        deltas[effectiveDate] = (deltas[effectiveDate] ?: 0.0) - tx.amount
                    }
                }
                TransactionType.TRANSFER -> {
                    if (tx.accountType == AccountType.CHECKING) {
                        deltas[effectiveDate] = (deltas[effectiveDate] ?: 0.0) - tx.amount
                    }
                }
            }
        }

        // 2. Project configured Expected Pay across the 60-day horizon
        val payAmt = settings.expectedPayAmount
        val payStart = FormatUtils.parseDateOrNull(settings.expectedPayNextDate)
        if (payAmt != null && payAmt > 0.0 && payStart != null) {
            var cursor: LocalDate = payStart
            while (cursor.isBefore(today)) {
                cursor = advanceRecurrence(cursor, settings.expectedPayCadence)
            }
            if (nextPayday == null || cursor.isBefore(nextPayday)) {
                nextPayday = cursor
                nextPayAmount = payAmt
            }
            var guard = 0
            while (!cursor.isAfter(endDate) && guard < 20) {
                deltas[cursor] = (deltas[cursor] ?: 0.0) + payAmt
                cursor = advanceRecurrence(cursor, settings.expectedPayCadence)
                guard++
            }
        }

        // 3. Build daily curve
        var running = settings.checkingBalance
        var lowestBalance = running
        var lowestDate = today
        var lowestBeforePay = running
        val points = mutableListOf<ForecastDayPoint>()

        for (i in 0..horizonDays) {
            val d = today.plusDays(i.toLong())
            val delta = roundCents(deltas[d] ?: 0.0)
            running = roundCents(running + delta)
            points.add(ForecastDayPoint(date = d.toString(), balance = running, delta = delta))
            if (running < lowestBalance) {
                lowestBalance = running
                lowestDate = d
            }
            if (nextPayday == null || d.isBefore(nextPayday)) {
                if (running < lowestBeforePay) {
                    lowestBeforePay = running
                }
            }
        }

        val relevantFloor = if (nextPayday != null) lowestBeforePay else lowestBalance
        val safeToSpend = roundCents(max(0.0, relevantFloor - settings.forecastBuffer))
        val isLow = lowestBalance < settings.forecastBuffer

        return CashForecast(
            safeToSpend = safeToSpend,
            lowestBalance = lowestBalance,
            lowestDate = lowestDate.toString(),
            buffer = settings.forecastBuffer,
            isLow = isLow,
            nextPayday = nextPayday?.toString(),
            nextPayAmount = nextPayAmount,
            days = points
        )
    }

    private fun advanceRecurrence(date: LocalDate, recurrence: Recurrence): LocalDate {
        return when (recurrence) {
            Recurrence.WEEKLY -> date.plusWeeks(1)
            Recurrence.BI_WEEKLY -> date.plusWeeks(2)
            Recurrence.MONTHLY -> date.plusMonths(1)
            Recurrence.YEARLY -> date.plusYears(1)
            Recurrence.NONE -> date.plusDays(14)
        }
    }
}
