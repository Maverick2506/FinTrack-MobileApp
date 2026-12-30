package com.example.domain

import com.example.data.model.FinTrackSnapshot
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.isAdjustment
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

enum class CalendarEventKind {
    INCOME_ACTUAL,
    PAYDAY_PROJECTED,
    EXPENSE_PAID,
    BILL_UNPAID,
    BILL_OVERDUE,
    RECURRING_PROJECTED,
    CARD_DUE,
    TRANSFER
}

data class CalendarEventItem(
    val id: String,
    val date: String,
    val title: String,
    val subtitle: String,
    val amount: Double,
    val kind: CalendarEventKind,
    val category: String,
    val transaction: Transaction? = null,
    val isPaid: Boolean = true
)

data class CalendarDaySummary(
    val date: LocalDate,
    val dateStr: String,
    val incomeTotal: Double,
    val expenseTotal: Double,
    val unpaidBillsTotal: Double,
    val hasPayday: Boolean,
    val hasDueBill: Boolean,
    val hasOverdueBill: Boolean,
    val hasActivity: Boolean,
    val events: List<CalendarEventItem>
)

data class MonthlyCalendarData(
    val yearMonth: YearMonth,
    val daysByDate: Map<String, CalendarDaySummary>,
    val totalIncome: Double,
    val totalExpenses: Double,
    val unpaidBillsCount: Int,
    val unpaidBillsTotal: Double,
    val paydayCount: Int,
    val projectedNet: Double,
    val upcomingBillEvents: List<CalendarEventItem>
)

data class CategoryRolloverItem(
    val category: String,
    val monthlyLimit: Double,
    val cycleBaseLimit: Double,
    val previousCycleSpent: Double,
    val rolloverDelta: Double,
    val effectiveCycleLimit: Double,
    val currentCycleSpent: Double,
    val remainingInCycle: Double
)

data class PaychequeCyclePlan(
    val cycleStart: LocalDate,
    val cycleEnd: LocalDate,
    val nextPayday: LocalDate,
    val cycleDays: Int,
    val daysRemaining: Int,
    val cadenceLabel: String,
    val isPayConfigured: Boolean,
    val paychequeAmount: Double,
    val rolloverEnabled: Boolean,
    val totalRolloverDelta: Double,
    val effectiveCyclePool: Double,
    val committedBillsTotal: Double,
    val spentSoFarTotal: Double,
    val unpaidBillsRemainingTotal: Double,
    val plannedSavingsTarget: Double,
    val plannedNeedsTarget: Double,
    val plannedWantsTarget: Double,
    val safeDiscretionaryLeft: Double,
    val needsPercent: Int,
    val wantsPercent: Int,
    val savingsPercent: Int,
    val cycleBillEvents: List<CalendarEventItem>,
    val categoryRollovers: List<CategoryRolloverItem>,
    val usingRealPaycheques: Boolean = false
)

/**
 * Pure domain engine powering:
 * 1) Monthly Cash-Flow Calendar (actuals + projected paydays + projected recurring bills + card due dates)
 * 2) Paycheque-to-Paycheque Budget Rollover & Allocation Helper
 */
object CashFlowCalendarEngine {

    private fun roundCents(v: Double): Double = (v * 100.0).roundToLong() / 100.0

    fun buildMonthCalendar(
        snapshot: FinTrackSnapshot,
        yearMonth: YearMonth,
        today: LocalDate = FormatUtils.torontoToday(),
        forecast: CashForecast? = null
    ): MonthlyCalendarData {
        val activeTx = snapshot.transactions.filter { it.deletedAt == null }
        val monthStart = yearMonth.atDay(1)
        val monthEnd = yearMonth.atEndOfMonth()
        val eventsByDate = mutableMapOf<String, MutableList<CalendarEventItem>>()

        fun addEvent(item: CalendarEventItem) {
            eventsByDate.getOrPut(item.date) { mutableListOf() }.add(item)
        }

        // 1. Actual recorded transactions within this month
        val monthTx = activeTx.filter { tx ->
            val d = FormatUtils.parseDateOrNull(tx.date)
            d != null && !d.isBefore(monthStart) && !d.isAfter(monthEnd)
        }
        val recordedIncomeDates = mutableSetOf<LocalDate>()
        val recordedExpenseKeys = mutableSetOf<String>()

        for (tx in monthTx) {
            val d = FormatUtils.parseDateOrNull(tx.date) ?: continue
            val kind = when {
                tx.isAdjustment() -> CalendarEventKind.TRANSFER
                tx.type == TransactionType.INCOME -> {
                    recordedIncomeDates.add(d)
                    CalendarEventKind.INCOME_ACTUAL
                }
                tx.type == TransactionType.TRANSFER -> CalendarEventKind.TRANSFER
                !tx.isPaid && d.isBefore(today) -> CalendarEventKind.BILL_OVERDUE
                !tx.isPaid -> CalendarEventKind.BILL_UNPAID
                else -> CalendarEventKind.EXPENSE_PAID
            }
            if (tx.type == TransactionType.EXPENSE && !tx.isAdjustment()) {
                recordedExpenseKeys.add("${tx.name.trim().lowercase()}|${tx.date}")
            }
            addEvent(
                CalendarEventItem(
                    id = "tx_${tx.id}",
                    date = tx.date,
                    title = tx.name,
                    subtitle = "${tx.category} · ${tx.accountName}",
                    amount = tx.amount,
                    kind = kind,
                    category = tx.category,
                    transaction = tx,
                    isPaid = tx.isPaid
                )
            )
        }

        // 2. Projected Expected Paycheques in this month
        val payAmt = snapshot.settings.expectedPayAmount
        val payAnchor = FormatUtils.parseDateOrNull(snapshot.settings.expectedPayNextDate)
        if (payAmt != null && payAmt > 0.0 && payAnchor != null) {
            val cadence = snapshot.settings.expectedPayCadence
            val payDates = generateDatesInWindow(payAnchor, cadence, monthStart, monthEnd)
            for (pd in payDates) {
                val alreadyLogged = recordedIncomeDates.any { abs(ChronoUnit.DAYS.between(it, pd)) <= 1L }
                if (!alreadyLogged) {
                    addEvent(
                        CalendarEventItem(
                            id = "proj_pay_$pd",
                            date = pd.toString(),
                            title = "Expected Paycheque",
                            subtitle = "${cadence.label} scheduled income",
                            amount = payAmt,
                            kind = CalendarEventKind.PAYDAY_PROJECTED,
                            category = "Income",
                            isPaid = false
                        )
                    )
                }
            }
        }

        // 3. Projected future occurrences of recurring expenses not yet logged in this month
        val recurringTemplates = activeTx
            .filter { it.type == TransactionType.EXPENSE && it.recurrence != Recurrence.NONE }
            .groupBy { it.recurringGroupId ?: it.name.trim().lowercase() }
            .values
            .mapNotNull { group -> group.maxByOrNull { it.date } }

        for (tmpl in recurringTemplates) {
            val anchor = FormatUtils.parseDateOrNull(tmpl.date) ?: continue
            val occDates = generateDatesInWindow(anchor, tmpl.recurrence, monthStart, monthEnd)
            for (od in occDates) {
                // Only project strictly after the template's own date and not already recorded
                if (!od.isAfter(anchor)) continue
                val key = "${tmpl.name.trim().lowercase()}|$od"
                if (key in recordedExpenseKeys) continue
                addEvent(
                    CalendarEventItem(
                        id = "proj_rec_${tmpl.id}_$od",
                        date = od.toString(),
                        title = tmpl.name,
                        subtitle = "${tmpl.recurrence.label} projected bill · ${tmpl.category}",
                        amount = tmpl.amount,
                        kind = CalendarEventKind.RECURRING_PROJECTED,
                        category = tmpl.category,
                        isPaid = false
                    )
                )
            }
        }

        // 4. Credit Card Payment Due Dates
        if (forecast != null && forecast.isServerForecast) {
            forecast.days.forEachIndexed { dayIdx, day ->
                val d = FormatUtils.parseDateOrNull(day.date) ?: return@forEachIndexed
                if (!d.isBefore(monthStart) && !d.isAfter(monthEnd)) {
                    day.items.forEachIndexed { itemIdx, item ->
                        if (item.statement) {
                            val amt = roundCents(abs(item.amount))
                            if (amt > 0.0) {
                                addEvent(
                                    CalendarEventItem(
                                        id = "forecast_card_${day.date}_${dayIdx}_$itemIdx",
                                        date = day.date,
                                        title = item.title,
                                        subtitle = "Credit card payment",
                                        amount = amt,
                                        kind = CalendarEventKind.CARD_DUE,
                                        category = "Credit Card",
                                        isPaid = false
                                    )
                                )
                            }
                        }
                    }
                }
            }
        } else {
            for (card in snapshot.creditCards) {
                if (card.currentBalance <= 0.0) continue
                val due = FormatUtils.parseDateOrNull(card.dueDate) ?: continue
                if (!due.isBefore(monthStart) && !due.isAfter(monthEnd)) {
                    addEvent(
                        CalendarEventItem(
                            id = "card_due_${card.id}_$due",
                            date = due.toString(),
                            title = "${card.name} Due",
                            subtitle = "Credit card balance due",
                            amount = card.currentBalance,
                            kind = CalendarEventKind.CARD_DUE,
                            category = "Credit Card",
                            isPaid = false
                        )
                    )
                }
            }
        }

        // Assemble daily summaries for every day of the month
        val daysByDate = linkedMapOf<String, CalendarDaySummary>()
        var totalIncome = 0.0
        var totalExpenses = 0.0
        var unpaidCount = 0
        var unpaidTotal = 0.0
        var paydayCount = 0
        val upcomingBills = mutableListOf<CalendarEventItem>()

        for (dayNum in 1..yearMonth.lengthOfMonth()) {
            val date = yearMonth.atDay(dayNum)
            val dateStr = date.toString()
            val dayEvents = (eventsByDate[dateStr] ?: emptyList()).sortedBy { eventSortRank(it.kind) }

            val dayIncome = roundCents(
                dayEvents.filter {
                    it.kind == CalendarEventKind.INCOME_ACTUAL || it.kind == CalendarEventKind.PAYDAY_PROJECTED
                }.sumOf { it.amount }
            )
            val dayExpense = roundCents(
                dayEvents.filter {
                    it.kind == CalendarEventKind.EXPENSE_PAID ||
                        it.kind == CalendarEventKind.BILL_UNPAID ||
                        it.kind == CalendarEventKind.BILL_OVERDUE ||
                        it.kind == CalendarEventKind.RECURRING_PROJECTED
                }.sumOf { it.amount }
            )
            val dayUnpaid = roundCents(
                dayEvents.filter {
                    it.kind == CalendarEventKind.BILL_UNPAID ||
                        it.kind == CalendarEventKind.BILL_OVERDUE ||
                        it.kind == CalendarEventKind.RECURRING_PROJECTED ||
                        it.kind == CalendarEventKind.CARD_DUE
                }.sumOf { it.amount }
            )

            val hasPayday = dayEvents.any {
                it.kind == CalendarEventKind.INCOME_ACTUAL || it.kind == CalendarEventKind.PAYDAY_PROJECTED
            }
            val hasOverdue = dayEvents.any { it.kind == CalendarEventKind.BILL_OVERDUE }
            val hasDue = dayEvents.any {
                it.kind == CalendarEventKind.BILL_UNPAID ||
                    it.kind == CalendarEventKind.RECURRING_PROJECTED ||
                    it.kind == CalendarEventKind.CARD_DUE
            }

            if (hasPayday) paydayCount++
            totalIncome = roundCents(totalIncome + dayIncome)
            totalExpenses = roundCents(totalExpenses + dayExpense)

            dayEvents.forEach { ev ->
                if (ev.kind == CalendarEventKind.BILL_UNPAID ||
                    ev.kind == CalendarEventKind.BILL_OVERDUE ||
                    ev.kind == CalendarEventKind.RECURRING_PROJECTED ||
                    ev.kind == CalendarEventKind.CARD_DUE
                ) {
                    unpaidCount++
                    unpaidTotal = roundCents(unpaidTotal + ev.amount)
                    upcomingBills.add(ev)
                }
            }

            daysByDate[dateStr] = CalendarDaySummary(
                date = date,
                dateStr = dateStr,
                incomeTotal = dayIncome,
                expenseTotal = dayExpense,
                unpaidBillsTotal = dayUnpaid,
                hasPayday = hasPayday,
                hasDueBill = hasDue,
                hasOverdueBill = hasOverdue,
                hasActivity = dayEvents.isNotEmpty(),
                events = dayEvents
            )
        }

        return MonthlyCalendarData(
            yearMonth = yearMonth,
            daysByDate = daysByDate,
            totalIncome = totalIncome,
            totalExpenses = totalExpenses,
            unpaidBillsCount = unpaidCount,
            unpaidBillsTotal = unpaidTotal,
            paydayCount = paydayCount,
            projectedNet = roundCents(totalIncome - totalExpenses),
            upcomingBillEvents = upcomingBills.sortedBy { it.date }
        )
    }

    fun buildPaychequePlan(
        snapshot: FinTrackSnapshot,
        today: LocalDate = FormatUtils.torontoToday(),
        forecast: CashForecast? = null
    ): PaychequeCyclePlan {
        val settings = snapshot.settings
        val activeTx = snapshot.transactions.filter { it.deletedAt == null && !it.isAdjustment() }

        val serverNextPayday = if (forecast != null && forecast.isServerForecast && forecast.expectedPayActive != true) {
            FormatUtils.parseDateOrNull(forecast.nextPayday)?.takeIf { !it.isBefore(today) }
        } else {
            null
        }
        val usingRealPaycheques = serverNextPayday != null

        val savedCadence = if (settings.expectedPayCadence == Recurrence.NONE) {
            Recurrence.BI_WEEKLY
        } else {
            settings.expectedPayCadence
        }
        val cadence = if (usingRealPaycheques) {
            forecast?.paySeriesCadence ?: savedCadence
        } else {
            savedCadence
        }

        val payAnchor = FormatUtils.parseDateOrNull(settings.expectedPayNextDate)
        val isConfigured = if (usingRealPaycheques) {
            true
        } else {
            settings.expectedPayAmount != null && settings.expectedPayAmount > 0.0 && payAnchor != null
        }

        // Determine current paycheque cycle window [cycleStart .. cycleEnd] where nextPayday = cycleEnd + 1
        val (cycleStart, nextPayday) = when {
            serverNextPayday != null -> {
                retreat(serverNextPayday, cadence) to serverNextPayday
            }
            payAnchor != null -> {
                var next: LocalDate = payAnchor
                var guard = 0
                while (!next.isAfter(today) && guard < 120) {
                    next = advance(next, cadence)
                    guard++
                }
                guard = 0
                while (!retreat(next, cadence).isBefore(today.plusDays(1)) && guard < 120) {
                    next = retreat(next, cadence)
                    guard++
                }
                val start = retreat(next, cadence)
                start to next
            }
            else -> {
                // Default semi-monthly fallback (1st–15th or 16th–end of month)
                val ym = YearMonth.from(today)
                if (today.dayOfMonth <= 15) {
                    ym.atDay(1) to ym.atDay(16)
                } else {
                    ym.atDay(16) to ym.plusMonths(1).atDay(1)
                }
            }
        }
        val cycleEnd = nextPayday.minusDays(1)
        val cycleDays = ChronoUnit.DAYS.between(cycleStart, nextPayday).toInt().coerceAtLeast(1)
        val daysRemaining = ChronoUnit.DAYS.between(today, nextPayday).toInt().coerceAtLeast(0)

        // Previous paycheque cycle window for rollover calculation
        val prevCycleStart = if (usingRealPaycheques || payAnchor != null) {
            retreat(cycleStart, cadence)
        } else {
            cycleStart.minusDays(cycleDays.toLong())
        }
        val prevCycleEnd = cycleStart.minusDays(1)
        val prevCycleDays = ChronoUnit.DAYS.between(prevCycleStart, cycleStart).toInt().coerceAtLeast(1)

        val currentCycleTx = activeTx.filter { tx ->
            val d = FormatUtils.parseDateOrNull(tx.date)
            d != null && !d.isBefore(cycleStart) && !d.isAfter(cycleEnd)
        }
        val prevCycleTx = activeTx.filter { tx ->
            val d = FormatUtils.parseDateOrNull(tx.date)
            d != null && !d.isBefore(prevCycleStart) && !d.isAfter(prevCycleEnd)
        }

        val loggedCycleIncome = currentCycleTx.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val prevCycleIncome = prevCycleTx.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val paychequeAmount = roundCents(
            if (usingRealPaycheques) {
                val planning = forecast?.planningAmount?.takeIf { it > 0.0 }
                when {
                    loggedCycleIncome > 0.0 -> loggedCycleIncome
                    planning != null -> planning
                    else -> prevCycleIncome
                }
            } else {
                when {
                    settings.expectedPayAmount != null && settings.expectedPayAmount > 0.0 -> settings.expectedPayAmount
                    loggedCycleIncome > 0.0 -> loggedCycleIncome
                    else -> prevCycleIncome
                }
            }
        )

        // Compute per-category budget rollover from previous paycheque cycle
        val prevScale = prevCycleDays / 30.4375
        val currScale = cycleDays / 30.4375
        val rolloverEnabled = settings.paychequeRolloverEnabled

        val categoryRollovers = snapshot.budgets
            .filter { it.monthlyLimit > 0.0 }
            .map { budget ->
                val prevLimit = roundCents(budget.monthlyLimit * prevScale)
                val currBase = roundCents(budget.monthlyLimit * currScale)
                val prevSpent = roundCents(
                    prevCycleTx.filter { it.type == TransactionType.EXPENSE && it.category == budget.category }
                        .sumOf { it.amount }
                )
                val rawDelta = roundCents(prevLimit - prevSpent)
                // Cap rollover carry-in at +/- 100% of one cycle base so it stays realistic
                val cappedDelta = rawDelta.coerceIn(-currBase, currBase)
                val appliedDelta = if (rolloverEnabled) cappedDelta else 0.0
                val effectiveLimit = roundCents(max(0.0, currBase + appliedDelta))
                val currSpent = roundCents(
                    currentCycleTx.filter { it.type == TransactionType.EXPENSE && it.category == budget.category }
                        .sumOf { it.amount }
                )
                CategoryRolloverItem(
                    category = budget.category,
                    monthlyLimit = budget.monthlyLimit,
                    cycleBaseLimit = currBase,
                    previousCycleSpent = prevSpent,
                    rolloverDelta = cappedDelta,
                    effectiveCycleLimit = effectiveLimit,
                    currentCycleSpent = currSpent,
                    remainingInCycle = roundCents(effectiveLimit - currSpent)
                )
            }
            .sortedByDescending { abs(it.rolloverDelta) }

        val rawTotalRollover = if (categoryRollovers.isNotEmpty()) {
            roundCents(categoryRollovers.sumOf { it.rolloverDelta })
        } else {
            val prevInc = prevCycleTx.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
            val prevExp = prevCycleTx.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
            if (prevInc > 0.0) roundCents((prevInc - prevExp).coerceIn(-paychequeAmount * 0.5, paychequeAmount * 0.5)) else 0.0
        }
        val appliedRollover = if (rolloverEnabled) rawTotalRollover else 0.0
        val effectivePool = roundCents(max(0.0, paychequeAmount + appliedRollover))

        // Gather bills & card due dates landing inside this paycheque cycle
        val cycleBillEvents = mutableListOf<CalendarEventItem>()
        currentCycleTx
            .filter { it.type == TransactionType.EXPENSE && (!it.isPaid || it.recurrence != Recurrence.NONE) }
            .forEach { tx ->
                val d = FormatUtils.parseDateOrNull(tx.date) ?: today
                val kind = when {
                    tx.isPaid -> CalendarEventKind.EXPENSE_PAID
                    d.isBefore(today) -> CalendarEventKind.BILL_OVERDUE
                    else -> CalendarEventKind.BILL_UNPAID
                }
                cycleBillEvents.add(
                    CalendarEventItem(
                        id = "cycle_tx_${tx.id}",
                        date = tx.date,
                        title = tx.name,
                        subtitle = "${tx.category} · ${tx.accountName}",
                        amount = tx.amount,
                        kind = kind,
                        category = tx.category,
                        transaction = tx,
                        isPaid = tx.isPaid
                    )
                )
            }
        if (forecast != null && forecast.isServerForecast) {
            forecast.days.forEachIndexed { dayIdx, day ->
                val d = FormatUtils.parseDateOrNull(day.date) ?: return@forEachIndexed
                if (!d.isBefore(cycleStart) && !d.isAfter(cycleEnd)) {
                    day.items.forEachIndexed { itemIdx, item ->
                        if (item.statement) {
                            val amt = roundCents(abs(item.amount))
                            if (amt > 0.0) {
                                cycleBillEvents.add(
                                    CalendarEventItem(
                                        id = "cycle_forecast_card_${day.date}_${dayIdx}_$itemIdx",
                                        date = day.date,
                                        title = item.title,
                                        subtitle = "Credit card payment",
                                        amount = amt,
                                        kind = CalendarEventKind.CARD_DUE,
                                        category = "Credit Card",
                                        isPaid = false
                                    )
                                )
                            }
                        }
                    }
                }
            }
        } else {
            snapshot.creditCards.forEach { card ->
                val due = FormatUtils.parseDateOrNull(card.dueDate) ?: return@forEach
                if (card.currentBalance > 0.0 && !due.isBefore(cycleStart) && !due.isAfter(cycleEnd)) {
                    cycleBillEvents.add(
                        CalendarEventItem(
                            id = "cycle_card_${card.id}",
                            date = due.toString(),
                            title = "${card.name} Due",
                            subtitle = "Credit card statement due",
                            amount = card.currentBalance,
                            kind = CalendarEventKind.CARD_DUE,
                            category = "Credit Card",
                            isPaid = false
                        )
                    )
                }
            }
        }
        val sortedCycleBills = cycleBillEvents.sortedWith(
            compareBy<CalendarEventItem> { it.isPaid }.thenBy { it.date }
        )

        val spentSoFar = roundCents(
            currentCycleTx.filter { it.type == TransactionType.EXPENSE && it.isPaid }.sumOf { it.amount }
        )
        val unpaidBillsRemaining = roundCents(
            sortedCycleBills.filterNot { it.isPaid }.sumOf { it.amount }
        )
        val committedBillsTotal = roundCents(sortedCycleBills.sumOf { it.amount })

        val needsPct = settings.paychequeNeedsPercent
        val wantsPct = settings.paychequeWantsPercent
        val savingsPct = settings.paychequeSavingsPercent

        val plannedNeeds = roundCents(effectivePool * (needsPct / 100.0))
        val plannedWants = roundCents(effectivePool * (wantsPct / 100.0))
        val plannedSavings = roundCents(effectivePool * (savingsPct / 100.0))
        val safeLeft = roundCents(effectivePool - spentSoFar - unpaidBillsRemaining - plannedSavings)

        return PaychequeCyclePlan(
            cycleStart = cycleStart,
            cycleEnd = cycleEnd,
            nextPayday = nextPayday,
            cycleDays = cycleDays,
            daysRemaining = daysRemaining,
            cadenceLabel = if (isConfigured) cadence.label else "Semi-monthly",
            isPayConfigured = isConfigured,
            paychequeAmount = paychequeAmount,
            rolloverEnabled = rolloverEnabled,
            totalRolloverDelta = rawTotalRollover,
            effectiveCyclePool = effectivePool,
            committedBillsTotal = committedBillsTotal,
            spentSoFarTotal = spentSoFar,
            unpaidBillsRemainingTotal = unpaidBillsRemaining,
            plannedSavingsTarget = plannedSavings,
            plannedNeedsTarget = plannedNeeds,
            plannedWantsTarget = plannedWants,
            safeDiscretionaryLeft = safeLeft,
            needsPercent = needsPct,
            wantsPercent = wantsPct,
            savingsPercent = savingsPct,
            cycleBillEvents = sortedCycleBills,
            categoryRollovers = categoryRollovers,
            usingRealPaycheques = usingRealPaycheques
        )
    }

    private fun generateDatesInWindow(
        anchor: LocalDate,
        recurrence: Recurrence,
        windowStart: LocalDate,
        windowEnd: LocalDate
    ): List<LocalDate> {
        if (recurrence == Recurrence.NONE) {
            return if (!anchor.isBefore(windowStart) && !anchor.isAfter(windowEnd)) listOf(anchor) else emptyList()
        }
        var cursor = anchor
        var guard = 0
        while (cursor.isAfter(windowStart) && guard < 120) {
            cursor = retreat(cursor, recurrence)
            guard++
        }
        guard = 0
        while (cursor.isBefore(windowStart) && guard < 120) {
            cursor = advance(cursor, recurrence)
            guard++
        }
        val out = mutableListOf<LocalDate>()
        guard = 0
        while (!cursor.isAfter(windowEnd) && guard < 40) {
            if (!cursor.isBefore(windowStart)) out.add(cursor)
            cursor = advance(cursor, recurrence)
            guard++
        }
        return out
    }

    private fun advance(date: LocalDate, recurrence: Recurrence): LocalDate = when (recurrence) {
        Recurrence.WEEKLY -> date.plusWeeks(1)
        Recurrence.BI_WEEKLY -> date.plusWeeks(2)
        Recurrence.MONTHLY -> date.plusMonths(1)
        Recurrence.YEARLY -> date.plusYears(1)
        Recurrence.NONE -> date.plusDays(14)
    }

    private fun retreat(date: LocalDate, recurrence: Recurrence): LocalDate = when (recurrence) {
        Recurrence.WEEKLY -> date.minusWeeks(1)
        Recurrence.BI_WEEKLY -> date.minusWeeks(2)
        Recurrence.MONTHLY -> date.minusMonths(1)
        Recurrence.YEARLY -> date.minusYears(1)
        Recurrence.NONE -> date.minusDays(14)
    }

    private fun eventSortRank(kind: CalendarEventKind): Int = when (kind) {
        CalendarEventKind.BILL_OVERDUE -> 0
        CalendarEventKind.BILL_UNPAID -> 1
        CalendarEventKind.CARD_DUE -> 2
        CalendarEventKind.RECURRING_PROJECTED -> 3
        CalendarEventKind.INCOME_ACTUAL -> 4
        CalendarEventKind.PAYDAY_PROJECTED -> 5
        CalendarEventKind.EXPENSE_PAID -> 6
        CalendarEventKind.TRANSFER -> 7
    }
}
