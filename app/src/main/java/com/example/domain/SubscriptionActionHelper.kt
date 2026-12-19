package com.example.domain

import com.example.data.model.Transaction
import java.time.LocalDate

sealed interface SubscriptionEditPlan {
    /**
     * Edits an existing unpaid scheduled transaction (nextDate != null).
     * Never wraps an already-paid transaction.
     */
    data class EditScheduled(val transaction: Transaction) : SubscriptionEditPlan

    /**
     * Creates a new unpaid expense on the calculated renewal date for a subscription
     * that currently has no scheduled charge (nextDate == null).
     */
    data class ScheduleNextCharge(val template: Transaction) : SubscriptionEditPlan
}

/**
 * Pure resolver enforcing safe subscription action targets:
 * - Never edits or marks paid a transaction whose [Transaction.isPaid] is true.
 * - Uses [Transaction.nextTransactionId] only when [Transaction.hasScheduledCharge] is true.
 * - Preserves the real ledger transaction's notes, tags, card, and tax settings when editing.
 * - Keeps using the series id ([Transaction.recurringGroupId]) for Stop Subscription.
 */
object SubscriptionActionHelper {

    fun resolveMarkPaidTransactionId(
        subscription: Transaction,
        ledgerTransactions: List<Transaction>,
        isServerSubscription: Boolean
    ): String? {
        if (!isServerSubscription) {
            return if (subscription.isPaid) null else subscription.id
        }
        if (!subscription.hasScheduledCharge) return null
        val nextTxId = subscription.nextTransactionId?.takeIf { it.isNotBlank() } ?: return null
        val ledgerTx = ledgerTransactions.firstOrNull { it.id == nextTxId }
        if (ledgerTx != null && ledgerTx.isPaid) return null
        return nextTxId
    }

    fun resolveEditPlan(
        subscription: Transaction,
        ledgerTransactions: List<Transaction>,
        isServerSubscription: Boolean,
        today: LocalDate = FormatUtils.torontoToday()
    ): SubscriptionEditPlan {
        if (!isServerSubscription) {
            if (!subscription.isPaid) {
                return SubscriptionEditPlan.EditScheduled(subscription)
            }
            val nextDate = BillReminderEngine.nextDueDateForSubscription(subscription, today)
                ?.toString()
                .orEmpty()
            return SubscriptionEditPlan.ScheduleNextCharge(
                template = subscription.copy(
                    date = nextDate,
                    isPaid = false,
                    nextTransactionId = null,
                    hasScheduledCharge = false
                )
            )
        }

        if (!subscription.hasScheduledCharge) {
            return SubscriptionEditPlan.ScheduleNextCharge(
                template = subscription.copy(
                    isPaid = false,
                    nextTransactionId = null,
                    hasScheduledCharge = false
                )
            )
        }

        val nextTxId = subscription.nextTransactionId?.takeIf { it.isNotBlank() }
        val ledgerTx = nextTxId?.let { id -> ledgerTransactions.firstOrNull { it.id == id } }
        if (nextTxId == null || (ledgerTx != null && ledgerTx.isPaid)) {
            return SubscriptionEditPlan.ScheduleNextCharge(
                template = subscription.copy(
                    isPaid = false,
                    nextTransactionId = null,
                    hasScheduledCharge = false
                )
            )
        }

        val target = ledgerTx ?: subscription.copy(
            id = nextTxId,
            isPaid = false
        )
        return SubscriptionEditPlan.EditScheduled(target)
    }

    fun resolveSeriesCancelId(subscription: Transaction): String =
        subscription.recurringGroupId?.takeIf { it.isNotBlank() } ?: subscription.id

    /**
     * Initial amount shown in the Subscriptions editor:
     * for tax-exclusive subscriptions, show pre-tax [Transaction.baseAmount] (falling back to amount).
     */
    fun editorInitialAmount(plan: SubscriptionEditPlan): Double {
        val tx = when (plan) {
            is SubscriptionEditPlan.EditScheduled -> plan.transaction
            is SubscriptionEditPlan.ScheduleNextCharge -> plan.template
        }
        return if (tx.isTaxExclusive == true) (tx.baseAmount ?: tx.amount) else tx.amount
    }

    /**
     * Builds the updated Transaction for [SubscriptionEditPlan.EditScheduled].
     * For an unpaid tax-exclusive transaction, the typed amount is already pre-tax and is saved
     * directly as [Transaction.baseAmount] without dividing by (1 + taxRate).
     */
    fun buildEditedTransaction(
        existing: Transaction,
        name: String,
        typedAmount: Double,
        category: String,
        date: String,
        accountId: String,
        accountName: String,
        accountType: com.example.data.model.AccountType,
        isPaid: Boolean,
        recurrence: com.example.data.model.Recurrence,
        notes: String
    ): Transaction {
        val taxExclusive = existing.isTaxExclusive == true
        return existing.copy(
            name = name.trim(),
            amount = typedAmount,
            category = category,
            date = date,
            accountId = accountId,
            accountName = accountName,
            accountType = accountType,
            isPaid = isPaid,
            recurrence = recurrence,
            notes = notes.trim(),
            tags = existing.tags,
            isTaxExclusive = existing.isTaxExclusive,
            taxRate = existing.taxRate,
            baseAmount = if (taxExclusive) typedAmount else existing.baseAmount
        )
    }

    /**
     * Builds the new unpaid Transaction for [SubscriptionEditPlan.ScheduleNextCharge],
     * preserving recurringGroupId, card, recurrence, and tax-exclusive settings.
     */
    fun buildScheduledChargeTransaction(
        template: Transaction,
        name: String,
        typedAmount: Double,
        category: String,
        date: String,
        accountId: String,
        accountName: String,
        accountType: com.example.data.model.AccountType,
        recurrence: com.example.data.model.Recurrence,
        notes: String,
        newId: String = ""
    ): Transaction {
        val taxExclusive = template.isTaxExclusive == true
        return Transaction(
            id = newId,
            name = name.trim(),
            amount = typedAmount,
            type = com.example.data.model.TransactionType.EXPENSE,
            category = category,
            date = date,
            accountId = accountId,
            accountName = accountName,
            accountType = accountType,
            isPaid = false,
            recurrence = recurrence,
            recurringGroupId = template.recurringGroupId,
            notes = notes.trim(),
            tags = template.tags,
            isTaxExclusive = if (taxExclusive) true else null,
            taxRate = if (taxExclusive) template.taxRate else null,
            baseAmount = if (taxExclusive) typedAmount else null
        )
    }
}
