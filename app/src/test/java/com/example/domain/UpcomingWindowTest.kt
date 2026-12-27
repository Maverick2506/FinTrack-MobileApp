package com.example.domain

import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class UpcomingWindowTest {

    private fun tx(
        id: String,
        name: String,
        date: String,
        amount: Double = 50.0,
        type: TransactionType = TransactionType.EXPENSE,
        isPaid: Boolean = false,
        category: String = "Essentials",
        accountName: String = "Primary Checking"
    ): Transaction = Transaction(
        id = id,
        name = name,
        amount = amount,
        date = date,
        category = category,
        type = type,
        isPaid = isPaid,
        accountName = accountName
    )

    @Test
    fun endDate_usesNextPaydayInNextMonthAndNextYear() {
        val mar25 = LocalDate.of(2026, 3, 25)
        assertEquals(
            LocalDate.of(2026, 4, 8),
            UpcomingWindow.endDate(today = mar25, nextPaydayIso = "2026-04-08")
        )

        val dec23 = LocalDate.of(2026, 12, 23)
        assertEquals(
            LocalDate.of(2027, 1, 7),
            UpcomingWindow.endDate(today = dec23, nextPaydayIso = "2027-01-07")
        )
        assertEquals("until Jan 7", UpcomingWindow.formatUntilLabel(LocalDate.of(2027, 1, 7)))
    }

    @Test
    fun endDate_fallsBackTo14DaysWhenPaydayMissingUnreadableTodayOrPast() {
        val today = LocalDate.of(2026, 12, 23)
        val expectedFallback = LocalDate.of(2027, 1, 6)

        assertEquals(expectedFallback, UpcomingWindow.endDate(today, null))
        assertEquals(expectedFallback, UpcomingWindow.endDate(today, ""))
        assertEquals(expectedFallback, UpcomingWindow.endDate(today, "   "))
        assertEquals(expectedFallback, UpcomingWindow.endDate(today, "not-a-date"))
        assertEquals(expectedFallback, UpcomingWindow.endDate(today, "2026-12-23"))
        assertEquals(expectedFallback, UpcomingWindow.endDate(today, "2026-12-20"))
    }

    @Test
    fun formatDueDate_omitsCurrentYearAndAddsDifferentYear() {
        val today = LocalDate.of(2026, 12, 23)
        assertEquals("Dec 28", UpcomingWindow.formatDueDate("2026-12-28", today))
        assertEquals("Jan 5, 2027", UpcomingWindow.formatDueDate("2027-01-05", today))
        assertEquals("Jun 15, 2027", UpcomingWindow.formatDueDate("2027-06-15", today))
    }

    @Test
    fun partitionLedgerRows_splitsUpcomingAtPaydayInclusiveAndMovesAfterPaydayAndYearlyBillsToLater() {
        val today = LocalDate.of(2026, 12, 23)
        val payday = "2027-01-07"

        val rows = listOf(
            tx(id = "paid_past", name = "Groceries", date = "2026-12-20", amount = 80.0, isPaid = true),
            tx(id = "overdue", name = "Water Bill", date = "2026-12-21", amount = 60.0, isPaid = false),
            tx(id = "due_today", name = "Rogers", date = "2026-12-23", amount = 75.0, isPaid = false),
            tx(id = "paid_future", name = "Prepaid Rent", date = "2027-01-01", amount = 1500.0, isPaid = true),
            tx(id = "up_dec", name = "Prime Video", date = "2026-12-27", amount = 10.99, isPaid = false),
            tx(id = "up_jan", name = "Internet", date = "2027-01-05", amount = 89.99, isPaid = false),
            tx(id = "on_payday", name = "Gym", date = "2027-01-07", amount = 45.00, isPaid = false),
            tx(id = "day_after", name = "Phone", date = "2027-01-08", amount = 55.00, isPaid = false),
            tx(id = "yearly_jun", name = "Domain Renewal", date = "2027-06-15", amount = 25.00, isPaid = false),
            tx(id = "yearly_oct", name = "Car Insurance Annual", date = "2027-10-01", amount = 1200.00, isPaid = false),
            tx(id = "yearly_nov", name = "Cloud Backup", date = "2027-11-12", amount = 99.00, isPaid = false)
        )

        val partition = UpcomingWindow.partitionLedgerRows(
            filtered = rows,
            today = today,
            nextPaydayIso = payday
        )

        assertEquals(LocalDate.of(2027, 1, 7), partition.cutoffDate)

        // UPCOMING: unpaid rows with today < date <= payday (includes bill due ON payday), soonest first
        assertEquals(
            listOf("up_dec", "up_jan", "on_payday"),
            partition.upcomingRows.map { it.id }
        )
        val upcomingTotal = partition.upcomingRows
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amount }
        assertEquals(145.98, upcomingTotal, 0.001)

        // LATER: day after payday + yearly subscriptions months away, soonest first
        assertEquals(
            listOf("day_after", "yearly_jun", "yearly_oct", "yearly_nov"),
            partition.laterRows.map { it.id }
        )
        val laterTotal = partition.laterRows
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amount }
        assertEquals(1379.00, laterTotal, 0.001)

        // Main day groups: paid rows (including future paid) + overdue/today unpaid rows, descending by date
        val mainIds = partition.mainDayGroups.flatMap { it.second }.map { it.id }
        assertEquals(listOf("paid_future", "due_today", "overdue", "paid_past"), mainIds)

        // No row lost or duplicated across all three buckets
        val allPartitionedIds = partition.upcomingRows.map { it.id } +
            partition.laterRows.map { it.id } +
            mainIds
        assertEquals(rows.size, allPartitionedIds.size)
        assertEquals(rows.map { it.id }.toSet(), allPartitionedIds.toSet())
    }

    @Test
    fun partitionLedgerRows_missingOrPastPaydayUses14DayFallbackWithoutLosingOrDuplicatingRows() {
        val today = LocalDate.of(2026, 12, 23)
        val rows = listOf(
            tx(id = "day_14", name = "Within 14 Days", date = "2027-01-06", isPaid = false),
            tx(id = "day_15", name = "Day 15 Later", date = "2027-01-07", isPaid = false),
            tx(id = "today_row", name = "Today Row", date = "2026-12-23", isPaid = false)
        )

        val missingPartition = UpcomingWindow.partitionLedgerRows(rows, today = today, nextPaydayIso = null)
        assertEquals(LocalDate.of(2027, 1, 6), missingPartition.cutoffDate)
        assertEquals(listOf("day_14"), missingPartition.upcomingRows.map { it.id })
        assertEquals(listOf("day_15"), missingPartition.laterRows.map { it.id })
        assertEquals(listOf("today_row"), missingPartition.mainDayGroups.flatMap { it.second }.map { it.id })

        val pastPartition = UpcomingWindow.partitionLedgerRows(rows, today = today, nextPaydayIso = "2026-12-10")
        assertEquals(LocalDate.of(2027, 1, 6), pastPartition.cutoffDate)
        assertEquals(listOf("day_14"), pastPartition.upcomingRows.map { it.id })
        assertEquals(listOf("day_15"), pastPartition.laterRows.map { it.id })

        val combined = pastPartition.upcomingRows + pastPartition.laterRows + pastPartition.mainDayGroups.flatMap { it.second }
        assertEquals(rows.size, combined.size)
        assertEquals(rows.map { it.id }.toSet(), combined.map { it.id }.toSet())
    }

    @Test
    fun selectOverviewUpcomingBills_currentMonthCrossesMonthAndYearEndToNextPayday() {
        val today = LocalDate.of(2026, 12, 23)
        val currentMonth = YearMonth.of(2026, 12)
        val payday = "2027-01-07"

        val active = listOf(
            tx(id = "prior_month_overdue", name = "Old Nov Bill", date = "2026-11-28", isPaid = false),
            tx(id = "dec_overdue", name = "Overdue Dec Bill", date = "2026-12-18", isPaid = false),
            tx(id = "dec_paid", name = "Paid Dec Bill", date = "2026-12-24", isPaid = true),
            tx(id = "dec_today", name = "Due Today", date = "2026-12-23", isPaid = false),
            tx(id = "dec_upcoming", name = "Dec 28 Bill", date = "2026-12-28", isPaid = false),
            tx(id = "jan_income", name = "Paycheque", date = "2027-01-07", type = TransactionType.INCOME, isPaid = false),
            tx(id = "jan_before_payday", name = "Jan 5 Internet", date = "2027-01-05", isPaid = false),
            tx(id = "jan_on_payday", name = "Jan 7 Gym", date = "2027-01-07", isPaid = false),
            tx(id = "jan_after_payday", name = "Jan 8 Phone", date = "2027-01-08", isPaid = false),
            tx(id = "jun_yearly", name = "Yearly Sub", date = "2027-06-10", isPaid = false),
            tx(id = "adjustment", name = "Balance Adjustment", date = "2026-12-26", category = "Adjustment", isPaid = false)
        )

        val selected = UpcomingWindow.selectOverviewUpcomingBills(
            activeTransactions = active,
            selectedMonth = currentMonth,
            today = today,
            nextPaydayIso = payday
        )

        assertEquals(
            listOf("dec_overdue", "dec_today", "dec_upcoming", "jan_before_payday", "jan_on_payday"),
            selected.map { it.id }
        )
        // "N unpaid" count matches rows shown
        assertEquals(5, selected.size)
    }

    @Test
    fun selectOverviewUpcomingBills_otherSelectedMonthKeepsCalendarMonthBehavior() {
        val today = LocalDate.of(2026, 12, 23)
        val nextMonth = YearMonth.of(2027, 1)
        val pastMonth = YearMonth.of(2026, 11)
        val payday = "2027-01-07"

        val active = listOf(
            tx(id = "nov_unpaid", name = "Nov Bill", date = "2026-11-20", isPaid = false),
            tx(id = "nov_paid", name = "Nov Paid", date = "2026-11-25", isPaid = true),
            tx(id = "dec_unpaid", name = "Dec Bill", date = "2026-12-28", isPaid = false),
            tx(id = "jan_early", name = "Jan 5 Bill", date = "2027-01-05", isPaid = false),
            tx(id = "jan_late", name = "Jan 25 Bill", date = "2027-01-25", isPaid = false),
            tx(id = "feb_unpaid", name = "Feb Bill", date = "2027-02-02", isPaid = false)
        )

        val janSelected = UpcomingWindow.selectOverviewUpcomingBills(
            activeTransactions = active,
            selectedMonth = nextMonth,
            today = today,
            nextPaydayIso = payday
        )
        assertEquals(listOf("jan_early", "jan_late"), janSelected.map { it.id })

        val novSelected = UpcomingWindow.selectOverviewUpcomingBills(
            activeTransactions = active,
            selectedMonth = pastMonth,
            today = today,
            nextPaydayIso = payday
        )
        assertEquals(listOf("nov_unpaid"), novSelected.map { it.id })
        assertTrue(novSelected.none { it.isPaid })
    }
}
