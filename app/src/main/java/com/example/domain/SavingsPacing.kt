package com.example.domain

import com.example.data.model.Recurrence
import com.example.data.model.SavingsGoal
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.round

enum class PacingStatus(val label: String) {
    REACHED("Reached"),
    NO_TARGET_DATE("No target date"),
    ON_TRACK("On track"),
    SLIGHTLY_BEHIND("Slightly behind"),
    BEHIND("Behind")
}

data class SavingsPacingResult(
    val status: PacingStatus,
    val requiredPerMonth: Double,
    val perPaycheque: Double,
    val monthsLeft: Int?
)

object SavingsPacing {

    private fun roundCents(v: Double): Double = round(v * 100.0) / 100.0

    fun calculate(
        goal: SavingsGoal,
        paychequeCadence: Recurrence = Recurrence.BI_WEEKLY,
        today: LocalDate = FormatUtils.torontoToday()
    ): SavingsPacingResult {
        val effectiveTarget = goal.effectiveTargetAmount
        if (effectiveTarget > 0.0 && goal.currentAmount >= effectiveTarget) {
            return SavingsPacingResult(
                status = PacingStatus.REACHED,
                requiredPerMonth = 0.0,
                perPaycheque = 0.0,
                monthsLeft = 0
            )
        }

        val targetDate = FormatUtils.parseDateOrNull(goal.targetDate ?: goal.sinkingFund?.dueDate)
            ?: return SavingsPacingResult(
                status = PacingStatus.NO_TARGET_DATE,
                requiredPerMonth = 0.0,
                perPaycheque = 0.0,
                monthsLeft = null
            )

        val diffMonths = (targetDate.year - today.year) * 12 + (targetDate.monthValue - today.monthValue)
        val monthsLeft = max(1, diffMonths)
        val remaining = max(0.0, effectiveTarget - goal.currentAmount)
        val requiredPerMonth = roundCents(remaining / monthsLeft)

        val cadenceMult = when (paychequeCadence) {
            Recurrence.WEEKLY -> 52.0 / 12.0
            Recurrence.BI_WEEKLY -> 26.0 / 12.0
            else -> 1.0
        }
        val perPaycheque = roundCents(requiredPerMonth / cadenceMult)
        val recentMonthlyAvg = goal.contributedLast90Days / 3.0

        val status = when {
            recentMonthlyAvg >= requiredPerMonth -> PacingStatus.ON_TRACK
            recentMonthlyAvg >= 0.75 * requiredPerMonth -> PacingStatus.SLIGHTLY_BEHIND
            else -> PacingStatus.BEHIND
        }

        return SavingsPacingResult(
            status = status,
            requiredPerMonth = requiredPerMonth,
            perPaycheque = perPaycheque,
            monthsLeft = monthsLeft
        )
    }
}
