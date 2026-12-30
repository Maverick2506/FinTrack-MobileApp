package com.example.domain

import com.example.data.model.AccountType
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.isAdjustment
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

data class DueBillAccountSplit(
    val accountName: String,
    val accountType: AccountType,
    val total: Double,
    val formatted: String
)

data class DueBillRowModel(
    val transaction: Transaction,
    val isOverdue: Boolean,
    val isDueToday: Boolean,
    val overdueDateLabel: String?,
    val accountSubtitle: String?
)

data class DueBillGroup(
    val key: String,
    val header: String,
    val isOverdue: Boolean,
    val rows: List<DueBillRowModel>
)

data class DueBillsSectionModel(
    val title: String,
    val totalAmount: Double,
    val totalCount: Int,
    val countLabel: String,
    val accountSplits: List<DueBillAccountSplit>,
    val accountSplitLine: String,
    val allGroups: List<DueBillGroup>,
    val collapsedGroups: List<DueBillGroup>,
    val hiddenCount: Int
)

data class CategoryNetSpending(
    val category: String,
    val amount: Double,
    val transactionCount: Int,
    val transactions: List<Transaction>
)

/**
 * Pure Kotlin rules for Overview Version 39:
 * - Item 2: Safe to spend breakdown line from forecast days before nextPayday
 * - Item 4: Due by payday / Bills in Month grouping, account split, and collapse/expand
 * - Item 7: Single rule for what counts as spent / month totals (matching the server)
 * - Item 9: Singular/plural account subtitle formatting
 */
object OverviewSummary {
    private val DAY_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
    private val DAY_DATE_YEAR_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)
    private const val UNICODE_MINUS = "\u2212"

    // --- Item 2: Safe to spend breakdown line ---

    fun safeToSpendLine(
        forecast: CashForecast,
        checkingBalance: Double = 0.0,
        today: LocalDate = FormatUtils.torontoToday()
    ): String {
        val allDays = forecast.days
        if (allDays.isEmpty()) {
            return "Low ${FormatUtils.formatCurrency(forecast.lowestBalance, showCents = false)} on ${FormatUtils.formatShortDate(forecast.lowestDate)}"
        }

        val firstDayDate = FormatUtils.parseDateOrNull(allDays.first().date) ?: today
        val parsedPayday = FormatUtils.parseDateOrNull(forecast.nextPayday)
        val hasPaydayBeforeHorizon = parsedPayday != null && parsedPayday.isAfter(firstDayDate)

        val windowDays = if (hasPaydayBeforeHorizon) {
            allDays.filter { day ->
                val d = FormatUtils.parseDateOrNull(day.date)
                d != null && d.isBefore(parsedPayday)
            }
        } else {
            allDays
        }

        if (windowDays.isEmpty()) {
            return "Low ${FormatUtils.formatCurrency(forecast.lowestBalance, showCents = false)} on ${FormatUtils.formatShortDate(forecast.lowestDate)}"
        }

        // First day with the lowest balance among days before nextPayday (all days if no payday)
        val lowestDay = windowDays.minByOrNull { it.balance } ?: windowDays.first()
        val lowestIdx = windowDays.indexOfFirst { it === lowestDay }.coerceAtLeast(0)
        val daysThroughLowest = windowDays.subList(0, lowestIdx + 1)

        val items = daysThroughLowest.flatMap { it.items }
        val moneyIn = roundCents(items.filter { it.amount > 0.0 }.sumOf { it.amount })
        val outgoingItems = items.filter { it.amount < 0.0 }
        val moneyOut = roundCents(outgoingItems.sumOf { -it.amount })

        val firstDay = windowDays.first()
        val inferredStart = roundCents(firstDay.balance - firstDay.delta)
        val start = roundCents(forecast.startBalance ?: inferredStart.takeIf { it.isFinite() } ?: checkingBalance)
        val cushion = roundCents(forecast.buffer)

        val safeToSpendCents = toCents(forecast.safeToSpend)
        val lowestBalanceCents = toCents(lowestDay.balance)
        val cushionCents = toCents(cushion)

        // When safeToSpend is 0 because balance drops below cushion
        if (safeToSpendCents == 0L && lowestBalanceCents < cushionCents) {
            return "Drops to ${FormatUtils.formatCurrency(lowestDay.balance, showCents = false)} on ${FormatUtils.formatShortDate(lowestDay.date)}, below your ${formatCushion(cushion)} cushion"
        }

        // Show exact sum only when start + in - out - cushion equals safeToSpend to the cent
        val computedSafeToSpend = roundCents(start + moneyIn - moneyOut - cushion)
        if (toCents(computedSafeToSpend) == safeToSpendCents) {
            val outLabel = if (outgoingItems.any { isCardOrDebtPayment(it) }) {
                "bills and payments"
            } else {
                "bills"
            }
            return buildString {
                append("${FormatUtils.formatCurrency(start, showCents = true)} checking")
                if (toCents(moneyIn) > 0L) {
                    append(" + ${FormatUtils.formatCurrency(moneyIn, showCents = true)} in")
                }
                if (toCents(moneyOut) > 0L) {
                    append(" $UNICODE_MINUS ${FormatUtils.formatCurrency(moneyOut, showCents = true)} $outLabel")
                }
                if (cushionCents > 0L) {
                    append(" $UNICODE_MINUS ${formatCushion(cushion)} cushion")
                }
            }
        }

        // Every other case: Low $X on <lowest day>
        return "Low ${FormatUtils.formatCurrency(lowestDay.balance, showCents = false)} on ${FormatUtils.formatShortDate(lowestDay.date)}"
    }

    private fun isCardOrDebtPayment(item: ForecastDayItem): Boolean {
        if (item.statement || !item.debtId.isNullOrBlank()) return true
        val t = item.type?.trim()?.lowercase(Locale.US).orEmpty()
        return t.contains("card") ||
            t.contains("debt") ||
            t.contains("loan") ||
            t.contains("payment") ||
            t == "transfer"
    }

    private fun formatCushion(cushion: Double): String {
        val cents = toCents(abs(cushion))
        val isWholeDollars = cents % 100L == 0L
        return FormatUtils.formatCurrency(cushion, showCents = !isWholeDollars)
    }

    // --- Item 4: Due by payday / Bills in Month ---

    fun hasKnownPayday(
        nextPaydayIso: String?,
        today: LocalDate = FormatUtils.torontoToday()
    ): Boolean {
        val parsed = FormatUtils.parseDateOrNull(nextPaydayIso) ?: return false
        return parsed.isAfter(today)
    }

    fun dueBillsTitle(
        selectedMonth: YearMonth,
        currentMonth: YearMonth,
        nextPaydayIso: String?,
        today: LocalDate = FormatUtils.torontoToday()
    ): String {
        if (selectedMonth != currentMonth) {
            return "Bills in ${OverviewMonth.monthDisplayName(selectedMonth)}"
        }
        return if (hasKnownPayday(nextPaydayIso, today)) {
            "Due by payday"
        } else {
            "Due in the next 14 days"
        }
    }

    fun isMoreThan11MonthsAway(date: LocalDate, today: LocalDate): Boolean =
        date.isAfter(today.plusMonths(11)) || date.isBefore(today.minusMonths(11))

    fun formatBillDayHeader(date: LocalDate, today: LocalDate): String {
        if (date == today) return "Today"
        if (date == today.plusDays(1)) return "Tomorrow"
        val dateText = if (isMoreThan11MonthsAway(date, today)) {
            date.format(DAY_DATE_YEAR_FORMAT)
        } else {
            date.format(DAY_DATE_FORMAT)
        }
        val daysUntil = ChronoUnit.DAYS.between(today, date)
        return if (daysUntil in 2..14) {
            "$dateText · in $daysUntil days"
        } else {
            dateText
        }
    }

    fun formatOverdueRowDate(date: LocalDate, today: LocalDate): String {
        return if (isMoreThan11MonthsAway(date, today)) {
            FormatUtils.formatShortDateWithYear(date.toString())
        } else {
            FormatUtils.formatShortDate(date.toString())
        }
    }

    fun isPrimaryChecking(tx: Transaction): Boolean =
        tx.accountType == AccountType.CHECKING &&
            (tx.accountName.equals("Primary Checking", ignoreCase = true) || tx.accountName.isBlank())

    fun splitBillsByAccount(bills: List<Transaction>): List<DueBillAccountSplit> {
        if (bills.isEmpty()) return emptyList()
        data class BucketKey(val accountType: AccountType, val displayName: String)

        val grouped = bills.groupBy { tx ->
            val displayName = when {
                isPrimaryChecking(tx) -> "Checking"
                tx.accountName.isNotBlank() -> tx.accountName.trim()
                else -> "Account"
            }
            BucketKey(tx.accountType, displayName)
        }

        return grouped.entries
            .map { (key, list) ->
                val sum = roundCents(list.sumOf { it.amount })
                val prep = if (key.accountType == AccountType.CREDIT_CARD) "on" else "from"
                DueBillAccountSplit(
                    accountName = key.displayName,
                    accountType = key.accountType,
                    total = sum,
                    formatted = "${FormatUtils.formatCurrency(sum, showCents = true)} $prep ${key.displayName}"
                )
            }
            .sortedWith(
                compareByDescending<DueBillAccountSplit> { it.total }
                    .thenBy { it.accountName.lowercase(Locale.US) }
            )
    }

    fun buildDueBillsSection(
        bills: List<Transaction>,
        selectedMonth: YearMonth,
        currentMonth: YearMonth,
        nextPaydayIso: String?,
        today: LocalDate = FormatUtils.torontoToday()
    ): DueBillsSectionModel {
        val title = dueBillsTitle(selectedMonth, currentMonth, nextPaydayIso, today)
        val totalAmount = roundCents(bills.sumOf { it.amount })
        val totalCount = bills.size
        val countLabel = countLabel(totalCount, "bill", "bills")
        val splits = splitBillsByAccount(bills)
        val splitLine = splits.joinToString(" · ") { it.formatted }

        if (bills.isEmpty()) {
            return DueBillsSectionModel(
                title = title,
                totalAmount = 0.0,
                totalCount = 0,
                countLabel = countLabel,
                accountSplits = emptyList(),
                accountSplitLine = "",
                allGroups = emptyList(),
                collapsedGroups = emptyList(),
                hiddenCount = 0
            )
        }

        val todayStr = today.toString()
        val sortedBills = bills.sortedBy { it.date }

        data class TaggedRow(
            val groupKey: String,
            val groupHeader: String,
            val isOverdue: Boolean,
            val row: DueBillRowModel
        )

        val overdueTagged = mutableListOf<TaggedRow>()
        val scheduledTagged = mutableListOf<TaggedRow>()

        for (tx in sortedBills) {
            val parsed = FormatUtils.parseDateOrNull(tx.date)
            val isOverdue = if (parsed != null) parsed.isBefore(today) else tx.date < todayStr
            val isDueToday = if (parsed != null) parsed == today else tx.date == todayStr
            val accountSubtitle = if (isPrimaryChecking(tx)) null else tx.accountName.trim().takeIf { it.isNotEmpty() }

            if (isOverdue) {
                val overdueDate = parsed?.let { formatOverdueRowDate(it, today) } ?: tx.date
                overdueTagged.add(
                    TaggedRow(
                        groupKey = "overdue",
                        groupHeader = "Overdue",
                        isOverdue = true,
                        row = DueBillRowModel(
                            transaction = tx,
                            isOverdue = true,
                            isDueToday = false,
                            overdueDateLabel = overdueDate,
                            accountSubtitle = accountSubtitle
                        )
                    )
                )
            } else {
                val header = parsed?.let { formatBillDayHeader(it, today) } ?: tx.date
                scheduledTagged.add(
                    TaggedRow(
                        groupKey = tx.date,
                        groupHeader = header,
                        isOverdue = false,
                        row = DueBillRowModel(
                            transaction = tx,
                            isOverdue = false,
                            isDueToday = isDueToday,
                            overdueDateLabel = null,
                            accountSubtitle = accountSubtitle
                        )
                    )
                )
            }
        }

        val ordered = overdueTagged + scheduledTagged
        val mustShowCount = ordered.count { it.isOverdue || it.row.isDueToday }
        val collapsedLimit = max(3, mustShowCount).coerceAtMost(ordered.size)
        val hiddenCount = (ordered.size - collapsedLimit).coerceAtLeast(0)

        fun groupTagged(list: List<TaggedRow>): List<DueBillGroup> {
            val groups = LinkedHashMap<String, MutableList<TaggedRow>>()
            for (item in list) {
                groups.getOrPut(item.groupKey) { mutableListOf() }.add(item)
            }
            return groups.entries.map { (key, entries) ->
                val first = entries.first()
                DueBillGroup(
                    key = key,
                    header = first.groupHeader,
                    isOverdue = first.isOverdue,
                    rows = entries.map { it.row }
                )
            }
        }

        return DueBillsSectionModel(
            title = title,
            totalAmount = totalAmount,
            totalCount = totalCount,
            countLabel = countLabel,
            accountSplits = splits,
            accountSplitLine = splitLine,
            allGroups = groupTagged(ordered),
            collapsedGroups = groupTagged(ordered.take(collapsedLimit)),
            hiddenCount = hiddenCount
        )
    }

    // --- Item 7: Single rule for what counts as spent / month totals ---

    /**
     * Single rule matching the FinTrack server:
     * - Deleted transactions and Balance Adjustments are always excluded.
     * - For the current Toronto month (`YearMonth.from(today)`): only PAID items dated
     *   on or before `today` count.
     * - For any other month (past or future): all non-deleted, non-adjustment items in
     *   that month count.
     */
    fun countsTowardMonthTotals(
        tx: Transaction,
        month: YearMonth,
        today: LocalDate = FormatUtils.torontoToday()
    ): Boolean {
        if (tx.deletedAt != null || tx.isAdjustment()) return false
        val parsed = FormatUtils.parseDateOrNull(tx.date)
        val inMonth = if (parsed != null) {
            YearMonth.from(parsed) == month
        } else {
            tx.date.startsWith(month.toString())
        }
        if (!inMonth) return false

        val currentMonth = YearMonth.from(today)
        if (month == currentMonth) {
            if (!tx.isPaid) return false
            return if (parsed != null) {
                !parsed.isAfter(today)
            } else {
                tx.date <= today.toString()
            }
        }
        return true
    }

    /**
     * Groups counted expense transactions by category, including negative expenses (refunds)
     * in each category's total and transaction list. Categories whose net total is <= 0
     * are omitted, matching the server's spending breakdown.
     */
    fun groupCategorySpending(countedMonthTx: List<Transaction>): List<CategoryNetSpending> {
        return countedMonthTx
            .filter { it.type == TransactionType.EXPENSE }
            .groupBy { it.category }
            .entries
            .mapNotNull { (cat, txList) ->
                val totalAmt = roundCents(txList.sumOf { it.amount })
                if (totalAmt <= 0.0) return@mapNotNull null
                CategoryNetSpending(
                    category = cat,
                    amount = totalAmt,
                    transactionCount = txList.size,
                    transactions = txList.sortedWith(
                        compareByDescending<Transaction> { it.amount }.thenByDescending { it.date }
                    )
                )
            }
            .sortedByDescending { it.amount }
    }

    // --- Item 9: Singular/plural helper ---

    fun countLabel(count: Int, singular: String, plural: String): String =
        "$count ${if (count == 1) singular else plural}"

    private fun roundCents(value: Double): Double {
        val rounded = round(value * 100.0) / 100.0
        return if (rounded == 0.0) 0.0 else rounded
    }

    private fun toCents(value: Double): Long = round(value * 100.0).toLong()
}
