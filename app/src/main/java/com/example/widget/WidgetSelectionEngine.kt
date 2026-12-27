package com.example.widget

import com.example.data.model.Debt
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.Recurrence
import com.example.data.model.SavingsGoal
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.isAdjustment
import com.example.domain.FormatUtils
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round
import kotlin.math.truncate

@Serializable
data class WidgetOverviewPreferences(
    val pickedBillKeys: List<String> = emptyList(),
    val pickedDebtId: String? = null,
    val pickedGoalId: String? = null
) {
    fun normalized(): WidgetOverviewPreferences = copy(
        pickedBillKeys = pickedBillKeys
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(WidgetSelectionEngine.MAX_BILLS),
        pickedDebtId = pickedDebtId?.trim()?.takeIf { it.isNotEmpty() },
        pickedGoalId = pickedGoalId?.trim()?.takeIf { it.isNotEmpty() }
    )
}

@Serializable
data class WidgetDebtItem(
    val id: String,
    val name: String,
    val balanceLeft: Double,
    val totalAmount: Double,
    val progressFraction: Float
)

@Serializable
data class WidgetGoalItem(
    val id: String,
    val name: String,
    val currentAmount: Double,
    val targetAmount: Double,
    val progressFraction: Float
)

data class WidgetBillOption(
    val key: String,
    val name: String,
    val nextDate: String?,
    val amount: Double?,
    val accountName: String?
)

/**
 * Pure local selection logic for the Overview widget's bills (up to 2), featured debt,
 * and featured savings goal, including automatic defaults and graceful fallbacks when
 * picked items are missing, paid off, completed, or have no upcoming occurrence.
 */
object WidgetSelectionEngine {
    const val MAX_BILLS = 2
    const val AUTOMATIC_LABEL = "Automatic"

    fun billSelectionKey(tx: Transaction): String {
        val groupId = tx.recurringGroupId?.trim()?.takeIf { it.isNotEmpty() }
        return if (groupId != null) {
            "group:$groupId"
        } else {
            "name:${tx.name.trim().lowercase(Locale.US)}"
        }
    }

    fun isDebtEligible(debt: Debt): Boolean =
        debt.isActive && debt.totalRemaining > 0.004

    fun isGoalCompleted(goal: SavingsGoal): Boolean {
        if (goal.sinkingFund?.done == true) return true
        val target = goal.effectiveTargetAmount
        return target > 0.0 && goal.currentAmount >= target - 0.004
    }

    fun isGoalEligible(goal: SavingsGoal): Boolean = !isGoalCompleted(goal)

    fun selectBills(
        transactions: List<Transaction>,
        today: LocalDate,
        pickedBillKeys: List<String> = emptyList()
    ): List<WidgetBillItem> {
        val upcoming = transactions
            .asSequence()
            .filter {
                it.deletedAt == null &&
                    !it.isPaid &&
                    it.type == TransactionType.EXPENSE &&
                    !it.isAdjustment()
            }
            .mapNotNull { tx ->
                val dueDate = FormatUtils.parseDateOrNull(tx.date) ?: return@mapNotNull null
                if (dueDate.isBefore(today)) return@mapNotNull null
                dueDate to tx
            }
            .sortedWith(
                compareBy<Pair<LocalDate, Transaction>> { it.first }
                    .thenBy { it.second.name.lowercase(Locale.US) }
                    .thenBy { it.second.id }
            )
            .toList()

        val normalizedPicked = pickedBillKeys
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_BILLS)

        val chosen: List<Pair<LocalDate, Transaction>> = if (normalizedPicked.isEmpty()) {
            upcoming.take(MAX_BILLS)
        } else {
            val selected = mutableListOf<Pair<LocalDate, Transaction>>()
            val usedIds = mutableSetOf<String>()
            val usedKeys = mutableSetOf<String>()

            for (key in normalizedPicked) {
                val match = upcoming.firstOrNull { (_, tx) ->
                    billSelectionKey(tx) == key && tx.id !in usedIds
                }
                if (match != null) {
                    selected.add(match)
                    usedIds.add(match.second.id)
                    usedKeys.add(key)
                }
            }

            if (selected.size < MAX_BILLS) {
                for (entry in upcoming) {
                    if (selected.size >= MAX_BILLS) break
                    val key = billSelectionKey(entry.second)
                    if (entry.second.id !in usedIds && key !in usedKeys) {
                        selected.add(entry)
                        usedIds.add(entry.second.id)
                        usedKeys.add(key)
                    }
                }
            }
            if (selected.size < MAX_BILLS) {
                for (entry in upcoming) {
                    if (selected.size >= MAX_BILLS) break
                    if (entry.second.id !in usedIds) {
                        selected.add(entry)
                        usedIds.add(entry.second.id)
                    }
                }
            }

            selected.sortedWith(
                compareBy<Pair<LocalDate, Transaction>> { it.first }
                    .thenBy { it.second.name.lowercase(Locale.US) }
                    .thenBy { it.second.id }
            )
        }

        return chosen.map { (_, tx) ->
            WidgetBillItem(
                id = tx.id,
                name = tx.name,
                date = tx.date,
                amount = tx.amount,
                isSubscription = tx.recurrence != Recurrence.NONE || !tx.recurringGroupId.isNullOrBlank(),
                accountName = tx.accountName.trim().takeIf { it.isNotEmpty() }
            )
        }
    }

    fun selectDebt(
        debts: List<Debt>,
        pickedDebtId: String? = null
    ): WidgetDebtItem? {
        val eligible = debts.filter { isDebtEligible(it) }
        val cleanPicked = pickedDebtId?.trim()?.takeIf { it.isNotEmpty() }
        val chosen = cleanPicked?.let { id -> eligible.firstOrNull { it.id == id } }
            ?: eligible.firstOrNull()
            ?: return null

        val remaining = max(0.0, chosen.totalRemaining)
        val total = max(0.0, chosen.totalAmount)
        val progress = if (total > 0.0) {
            ((total - remaining) / total).coerceIn(0.0, 1.0).toFloat()
        } else {
            0f
        }
        return WidgetDebtItem(
            id = chosen.id,
            name = chosen.name,
            balanceLeft = remaining,
            totalAmount = total,
            progressFraction = progress
        )
    }

    fun selectGoal(
        goals: List<SavingsGoal>,
        pickedGoalId: String? = null
    ): WidgetGoalItem? {
        val eligible = goals.filter { isGoalEligible(it) }
        val cleanPicked = pickedGoalId?.trim()?.takeIf { it.isNotEmpty() }
        val chosen = cleanPicked?.let { id -> eligible.firstOrNull { it.id == id } }
            ?: eligible.firstOrNull()
            ?: return null

        val saved = max(0.0, chosen.currentAmount)
        val target = max(0.0, chosen.effectiveTargetAmount)
        val progress = if (target > 0.0) {
            (saved / target).coerceIn(0.0, 1.0).toFloat()
        } else {
            0f
        }
        return WidgetGoalItem(
            id = chosen.id,
            name = chosen.name,
            currentAmount = saved,
            targetAmount = target,
            progressFraction = progress
        )
    }

    fun availableBillOptions(
        snapshot: FinTrackSnapshot,
        today: LocalDate = FormatUtils.torontoToday(),
        pickedBillKeys: List<String> = emptyList()
    ): List<WidgetBillOption> {
        val activeExpenses = snapshot.transactions
            .filter { it.deletedAt == null && it.type == TransactionType.EXPENSE && !it.isAdjustment() }

        val upcoming = activeExpenses
            .asSequence()
            .filter { !it.isPaid }
            .mapNotNull { tx ->
                val dueDate = FormatUtils.parseDateOrNull(tx.date) ?: return@mapNotNull null
                if (dueDate.isBefore(today)) return@mapNotNull null
                dueDate to tx
            }
            .sortedWith(
                compareBy<Pair<LocalDate, Transaction>> { it.first }
                    .thenBy { it.second.name.lowercase(Locale.US) }
                    .thenBy { it.second.id }
            )
            .toList()

        val optionsByKey = LinkedHashMap<String, WidgetBillOption>()
        for ((_, tx) in upcoming) {
            val key = billSelectionKey(tx)
            if (key !in optionsByKey) {
                optionsByKey[key] = WidgetBillOption(
                    key = key,
                    name = tx.name,
                    nextDate = tx.date,
                    amount = tx.amount,
                    accountName = tx.accountName.trim().takeIf { it.isNotEmpty() }
                )
            }
        }

        // Preserve any currently picked key that temporarily has no upcoming unpaid occurrence
        // so the user can see and uncheck it cleanly in the picker.
        for (rawKey in pickedBillKeys.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_BILLS)) {
            if (rawKey !in optionsByKey) {
                val historicalMatch = activeExpenses.firstOrNull { billSelectionKey(it) == rawKey }
                val fallbackName = historicalMatch?.name ?: rawKey
                    .removePrefix("name:")
                    .removePrefix("group:")
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
                optionsByKey[rawKey] = WidgetBillOption(
                    key = rawKey,
                    name = fallbackName,
                    nextDate = null,
                    amount = historicalMatch?.amount,
                    accountName = historicalMatch?.accountName?.trim()?.takeIf { it.isNotEmpty() }
                )
            }
        }

        return optionsByKey.values.toList()
    }

    fun availableDebtOptions(snapshot: FinTrackSnapshot): List<Debt> =
        snapshot.debts.filter { isDebtEligible(it) }

    fun availableGoalOptions(snapshot: FinTrackSnapshot): List<SavingsGoal> =
        snapshot.savingsGoals.filter { isGoalEligible(it) }

    fun billsSummaryLabel(
        preferences: WidgetOverviewPreferences,
        options: List<WidgetBillOption>
    ): String {
        val picked = preferences.normalized().pickedBillKeys
        if (picked.isEmpty()) return AUTOMATIC_LABEL
        val namesByKey = options.associate { it.key to it.name }
        val names = picked.mapNotNull { key -> namesByKey[key] }
        return if (names.isEmpty()) AUTOMATIC_LABEL else names.joinToString(", ")
    }

    fun debtSummaryLabel(
        preferences: WidgetOverviewPreferences,
        eligibleDebts: List<Debt>
    ): String {
        val pickedId = preferences.normalized().pickedDebtId ?: return AUTOMATIC_LABEL
        return eligibleDebts.firstOrNull { it.id == pickedId }?.name ?: AUTOMATIC_LABEL
    }

    fun goalSummaryLabel(
        preferences: WidgetOverviewPreferences,
        eligibleGoals: List<SavingsGoal>
    ): String {
        val pickedId = preferences.normalized().pickedGoalId ?: return AUTOMATIC_LABEL
        return eligibleGoals.firstOrNull { it.id == pickedId }?.name ?: AUTOMATIC_LABEL
    }

    fun formatCompactGoalCurrency(amount: Double): String {
        val rounded = round(amount * 100.0) / 100.0
        val hasCents = abs(rounded - truncate(rounded)) > 0.004
        return FormatUtils.formatCurrency(rounded, showCents = hasCents)
    }

    fun formatGoalProgressAmount(currentAmount: Double, targetAmount: Double): String {
        val savedText = formatCompactGoalCurrency(max(0.0, currentAmount))
        return if (targetAmount > 0.004) {
            "$savedText / ${formatCompactGoalCurrency(targetAmount)}"
        } else {
            savedText
        }
    }
}
