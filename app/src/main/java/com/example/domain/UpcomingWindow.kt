package com.example.domain

import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.isAdjustment
import java.time.LocalDate
import java.time.YearMonth

/**
 * Exhaustive, mutually exclusive partition of already-filtered Ledger rows into:
 * - [upcomingRows]: unpaid rows with `today < date <= cutoffDate`, sorted soonest first
 * - [laterRows]: unpaid rows with `date > cutoffDate`, sorted soonest first
 * - [mainDayGroups]: all remaining rows (paid rows of any date + unpaid rows `<= today`),
 *   grouped by date descending
 */
data class LedgerPartition(
    val upcomingRows: List<Transaction>,
    val laterRows: List<Transaction>,
    val mainDayGroups: List<Pair<String, List<Transaction>>>,
    val cutoffDate: LocalDate
)

/**
 * Single shared rule for the "Upcoming" window used by both Ledger (UPCOMING vs LATER)
 * and Overview ("Upcoming bills" card).
 */
object UpcomingWindow {
    const val FALLBACK_DAYS = 14L

    /**
     * Returns the inclusive last date to show in "Upcoming", given Toronto [today] and
     * [nextPaydayIso] (from `uiState.forecast.nextPayday`).
     * - A bill due ON the payday is included (`<= endDate`).
     * - If [nextPaydayIso] is missing, unreadable, or not strictly after [today],
     *   falls back to `today + 14 days`.
     */
    fun endDate(
        today: LocalDate = FormatUtils.torontoToday(),
        nextPaydayIso: String?
    ): LocalDate {
        val parsed = FormatUtils.parseDateOrNull(nextPaydayIso)
        return if (parsed != null && parsed.isAfter(today)) {
            parsed
        } else {
            today.plusDays(FALLBACK_DAYS)
        }
    }

    /**
     * Formats the cutoff label for the Ledger UPCOMING header (e.g. "until Jan 7").
     */
    fun formatUntilLabel(cutoffDate: LocalDate): String =
        "until ${FormatUtils.formatShortDate(cutoffDate.toString())}"

    /**
     * Formats a row's due date when shown outside a day header:
     * e.g. "Jan 5" when in [today]'s year, or "Jan 5, 2027" when in a different year.
     */
    fun formatDueDate(
        dateIso: String,
        today: LocalDate = FormatUtils.torontoToday()
    ): String {
        val parsed = FormatUtils.parseDateOrNull(dateIso) ?: return dateIso
        return if (parsed.year == today.year) {
            FormatUtils.formatShortDate(dateIso)
        } else {
            FormatUtils.formatShortDateWithYear(dateIso)
        }
    }

    /**
     * Partitions already-filtered Ledger rows into UPCOMING, LATER, and day groups.
     * Every row in [filtered] appears in exactly one bucket — none lost, none duplicated.
     */
    fun partitionLedgerRows(
        filtered: List<Transaction>,
        today: LocalDate = FormatUtils.torontoToday(),
        nextPaydayIso: String?
    ): LedgerPartition {
        val todayStr = today.toString()
        val cutoff = endDate(today = today, nextPaydayIso = nextPaydayIso)
        val cutoffStr = cutoff.toString()

        val upcoming = mutableListOf<Transaction>()
        val later = mutableListOf<Transaction>()
        val main = mutableListOf<Transaction>()

        for (tx in filtered) {
            val parsedDate = FormatUtils.parseDateOrNull(tx.date)
            val isFuture = if (parsedDate != null) {
                parsedDate.isAfter(today)
            } else {
                tx.date > todayStr
            }

            if (!tx.isPaid && isFuture) {
                val isWithinWindow = if (parsedDate != null) {
                    !parsedDate.isAfter(cutoff)
                } else {
                    tx.date <= cutoffStr
                }
                if (isWithinWindow) {
                    upcoming.add(tx)
                } else {
                    later.add(tx)
                }
            } else {
                main.add(tx)
            }
        }

        val dayGroups = main
            .groupBy { it.date }
            .entries
            .sortedByDescending { it.key }
            .map { it.key to it.value }

        return LedgerPartition(
            upcomingRows = upcoming.sortedBy { it.date },
            laterRows = later.sortedBy { it.date },
            mainDayGroups = dayGroups,
            cutoffDate = cutoff
        )
    }

    /**
     * Selects the Overview "Upcoming bills" card rows:
     * - When [selectedMonth] is the current Toronto month (`YearMonth.from(today)`):
     *   unpaid non-adjustment expenses from [selectedMonth] that are overdue (`date < today`),
     *   plus unpaid non-adjustment expenses due from [today] through [endDate] inclusive
     *   (even when the payday is in the next month or next year).
     * - When another month is selected:
     *   preserves the existing calendar-month behaviour (all unpaid non-adjustment expenses
     *   dated in [selectedMonth]).
     */
    fun selectOverviewUpcomingBills(
        activeTransactions: List<Transaction>,
        selectedMonth: YearMonth,
        today: LocalDate = FormatUtils.torontoToday(),
        nextPaydayIso: String?
    ): List<Transaction> {
        val currentMonth = YearMonth.from(today)
        val ymPrefix = selectedMonth.toString()

        if (selectedMonth != currentMonth) {
            return activeTransactions
                .filter { tx ->
                    if (tx.isPaid || tx.type != TransactionType.EXPENSE || tx.isAdjustment()) {
                        false
                    } else {
                        val parsed = FormatUtils.parseDateOrNull(tx.date)
                        if (parsed != null) YearMonth.from(parsed) == selectedMonth
                        else tx.date.startsWith(ymPrefix)
                    }
                }
                .sortedBy { it.date }
        }

        val todayStr = today.toString()
        val cutoff = endDate(today = today, nextPaydayIso = nextPaydayIso)
        val cutoffStr = cutoff.toString()

        return activeTransactions
            .filter { tx ->
                if (tx.isPaid || tx.type != TransactionType.EXPENSE || tx.isAdjustment()) {
                    false
                } else {
                    val parsed = FormatUtils.parseDateOrNull(tx.date)
                    if (parsed != null) {
                        val isOverdueInCurrentMonth =
                            YearMonth.from(parsed) == selectedMonth && parsed.isBefore(today)
                        val isWithinUpcomingWindow =
                            !parsed.isBefore(today) && !parsed.isAfter(cutoff)
                        isOverdueInCurrentMonth || isWithinUpcomingWindow
                    } else {
                        val isOverdueInCurrentMonth =
                            tx.date.startsWith(ymPrefix) && tx.date < todayStr
                        val isWithinUpcomingWindow =
                            tx.date >= todayStr && tx.date <= cutoffStr
                        isOverdueInCurrentMonth || isWithinUpcomingWindow
                    }
                }
            }
            .sortedBy { it.date }
    }
}
