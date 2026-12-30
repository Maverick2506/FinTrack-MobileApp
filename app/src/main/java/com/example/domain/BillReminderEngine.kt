package com.example.domain

import com.example.data.model.CreditCard
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.isAdjustment
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class ReminderKind(val label: String) {
    BILL("Bill"),
    SUBSCRIPTION("Subscription"),
    CREDIT_CARD("Card Due")
}

enum class ReminderUrgency {
    OVERDUE,
    DUE_TODAY,
    UPCOMING
}

data class PaymentReminder(
    val id: String,
    val transactionId: String? = null,
    val title: String,
    val amount: Double,
    val dueDate: String, // YYYY-MM-DD
    val daysUntilDue: Int,
    val kind: ReminderKind,
    val urgency: ReminderUrgency,
    val accountName: String,
    val category: String,
    val recurrence: Recurrence = Recurrence.NONE
) {
    /** Unique key per item, due date, and urgency tier for dismissal & notification deduplication. */
    val reminderKey: String = "${id}_${dueDate}_${urgency.name}"

    fun countdownLabel(): String = when {
        daysUntilDue < 0 -> "OVERDUE ${-daysUntilDue}d"
        daysUntilDue == 0 -> "DUE TODAY"
        daysUntilDue == 1 -> "TOMORROW"
        else -> "IN ${daysUntilDue}d"
    }
}

object BillReminderEngine {

    val SUPPORTED_LEAD_DAYS = listOf(1, 3, 5, 7)

    /**
     * Counts only repeating bills (recurrence != Recurrence.NONE) due within the reminder window,
     * excluding one-time bills and credit card due reminders.
     */
    fun repeatingBillsDueCount(reminders: List<PaymentReminder>): Int =
        reminders.count { it.recurrence != Recurrence.NONE }

    /**
     * Computes the next occurrence date on or after [today] for a recurring transaction
     * (or returns its own date if unpaid).
     */
    fun nextDueDateForSubscription(tx: Transaction, today: LocalDate = FormatUtils.torontoToday()): LocalDate? {
        val base = FormatUtils.parseDateOrNull(tx.date) ?: return null
        if (!tx.isPaid) return base
        if (tx.recurrence == Recurrence.NONE) return base

        var next = advanceByRecurrence(base, tx.recurrence)
        var guard = 0
        while (next.isBefore(today) && guard < 120) {
            next = advanceByRecurrence(next, tx.recurrence)
            guard++
        }
        return next
    }

    fun evaluate(
        transactions: List<Transaction>,
        creditCards: List<CreditCard>,
        leadDays: Int = 3,
        today: LocalDate = FormatUtils.torontoToday()
    ): List<PaymentReminder> {
        val windowDays = leadDays.coerceIn(1, 30)
        val activeTx = transactions.filter { it.deletedAt == null && it.type == TransactionType.EXPENSE && !it.isAdjustment() }
        val reminders = mutableListOf<PaymentReminder>()
        val coveredSeriesKeys = mutableSetOf<String>()

        // 1. Unpaid bills & upcoming scheduled expenses (overdue up to 30 days back, or within leadDays ahead)
        activeTx
            .filter { !it.isPaid }
            .forEach { tx ->
                val due = FormatUtils.parseDateOrNull(tx.date) ?: return@forEach
                val days = ChronoUnit.DAYS.between(today, due).toInt()
                if (days in -30..windowDays) {
                    val isSub = tx.recurrence != Recurrence.NONE
                    if (isSub) {
                        coveredSeriesKeys.add(seriesKeyOf(tx))
                    }
                    reminders.add(
                        PaymentReminder(
                            id = "tx_${tx.id}",
                            transactionId = tx.id,
                            title = tx.name,
                            amount = tx.amount,
                            dueDate = tx.date,
                            daysUntilDue = days,
                            kind = if (isSub) ReminderKind.SUBSCRIPTION else ReminderKind.BILL,
                            urgency = urgencyFor(days),
                            accountName = tx.accountName,
                            category = tx.category,
                            recurrence = tx.recurrence
                        )
                    )
                }
            }

        // 2. Recurring subscriptions whose latest recorded occurrence is already paid:
        //    project their next renewal date so users get reminded ahead of renewal.
        activeTx
            .filter { it.recurrence != Recurrence.NONE }
            .groupBy { seriesKeyOf(it) }
            .forEach { (seriesKey, rows) ->
                if (seriesKey in coveredSeriesKeys) return@forEach
                val latest = rows.maxByOrNull { it.date } ?: return@forEach
                val nextDate = nextDueDateForSubscription(latest, today) ?: return@forEach
                val days = ChronoUnit.DAYS.between(today, nextDate).toInt()
                if (days in 0..windowDays) {
                    reminders.add(
                        PaymentReminder(
                            id = "sub_$seriesKey",
                            transactionId = if (!latest.isPaid) latest.id else null,
                            title = latest.name,
                            amount = latest.amount,
                            dueDate = nextDate.toString(),
                            daysUntilDue = days,
                            kind = ReminderKind.SUBSCRIPTION,
                            urgency = urgencyFor(days),
                            accountName = latest.accountName,
                            category = latest.category,
                            recurrence = latest.recurrence
                        )
                    )
                }
            }

        // 3. Credit card statement due dates with an active balance
        creditCards
            .filter { it.currentBalance > 0.0 && !it.dueDate.isNullOrBlank() }
            .forEach { card ->
                val due = FormatUtils.parseDateOrNull(card.dueDate) ?: return@forEach
                val days = ChronoUnit.DAYS.between(today, due).toInt()
                if (days in -14..windowDays) {
                    reminders.add(
                        PaymentReminder(
                            id = "card_${card.id}",
                            transactionId = null,
                            title = "${card.name} Payment",
                            amount = card.currentBalance,
                            dueDate = card.dueDate!!,
                            daysUntilDue = days,
                            kind = ReminderKind.CREDIT_CARD,
                            urgency = urgencyFor(days),
                            accountName = card.name,
                            category = "Credit Card"
                        )
                    )
                }
            }

        return reminders.sortedWith(
            compareBy<PaymentReminder> { it.urgency.ordinal }
                .thenBy { it.daysUntilDue }
                .thenByDescending { it.amount }
        )
    }

    private fun seriesKeyOf(tx: Transaction): String {
        return tx.recurringGroupId ?: "${tx.name.trim().lowercase()}_${tx.recurrence.name}"
    }

    private fun urgencyFor(daysUntilDue: Int): ReminderUrgency = when {
        daysUntilDue < 0 -> ReminderUrgency.OVERDUE
        daysUntilDue == 0 -> ReminderUrgency.DUE_TODAY
        else -> ReminderUrgency.UPCOMING
    }

    private fun advanceByRecurrence(date: LocalDate, recurrence: Recurrence): LocalDate = when (recurrence) {
        Recurrence.WEEKLY -> date.plusWeeks(1)
        Recurrence.BI_WEEKLY -> date.plusWeeks(2)
        Recurrence.MONTHLY -> date.plusMonths(1)
        Recurrence.YEARLY -> date.plusYears(1)
        Recurrence.NONE -> date
    }
}
