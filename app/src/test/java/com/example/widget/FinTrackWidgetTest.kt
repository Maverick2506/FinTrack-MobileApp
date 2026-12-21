package com.example.widget

import android.content.Context
import android.util.Base64
import com.example.data.model.CreditCard
import com.example.data.model.Debt
import com.example.data.model.FinTrackSettings
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.domain.CashForecast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FinTrackWidgetTest {

    private class FakeWidgetStorage(
        initialSnapshot: WidgetSnapshot = WidgetSnapshot(),
        initialHidden: Boolean = false
    ) : WidgetSnapshotStorage {
        private val _snapshotFlow = MutableStateFlow(initialSnapshot)
        override val snapshotFlow: StateFlow<WidgetSnapshot> = _snapshotFlow.asStateFlow()

        private val _hideAmountsFlow = MutableStateFlow(initialHidden)
        override val hideAmountsFlow: StateFlow<Boolean> = _hideAmountsFlow.asStateFlow()

        var snapshot: WidgetSnapshot
            get() = _snapshotFlow.value
            set(value) { _snapshotFlow.value = value }
        var hideAmounts: Boolean
            get() = _hideAmountsFlow.value
            set(value) { _hideAmountsFlow.value = value }
        var clearCalls: Int = 0
        var saveCalls: Int = 0

        override fun readSnapshot(): WidgetSnapshot = _snapshotFlow.value
        override fun saveSnapshot(snapshot: WidgetSnapshot): Boolean {
            _snapshotFlow.value = snapshot
            saveCalls += 1
            return true
        }
        override fun clearSnapshot() {
            _snapshotFlow.value = WidgetSnapshot()
            clearCalls += 1
        }
        override fun isHideAmountsEnabled(): Boolean = _hideAmountsFlow.value
        override fun setHideAmountsEnabled(enabled: Boolean) {
            _hideAmountsFlow.value = enabled
        }
        override fun toggleHideAmounts(): Boolean {
            val next = !_hideAmountsFlow.value
            _hideAmountsFlow.value = next
            return next
        }
    }

    private class ReversingTestCrypto : WidgetCrypto {
        override fun encrypt(plainText: String): String {
            val reversed = plainText.reversed().toByteArray(Charsets.UTF_8)
            return Base64.encodeToString(reversed, Base64.NO_WRAP)
        }

        override fun decrypt(encoded: String): String? = runCatching {
            String(Base64.decode(encoded, Base64.NO_WRAP), Charsets.UTF_8).reversed()
        }.getOrNull()
    }

    private fun sampleFinTrackSnapshot(): FinTrackSnapshot = FinTrackSnapshot(
        transactions = listOf(
            // Current month income (counted)
            Transaction(
                id = "inc-1",
                name = "Payroll",
                amount = 4200.00,
                type = TransactionType.INCOME,
                category = "Salary",
                date = "2026-12-05",
                isPaid = true
            ),
            // Current month balance adjustment (must be excluded like Home)
            Transaction(
                id = "adj-1",
                name = "Balance Adjustment",
                amount = 999.00,
                type = TransactionType.INCOME,
                category = "Adjustment",
                date = "2026-12-06",
                isPaid = true
            ),
            // Current month paid expense (counts toward out, not unpaid bills)
            Transaction(
                id = "exp-paid",
                name = "Groceries",
                amount = 320.50,
                type = TransactionType.EXPENSE,
                category = "Groceries",
                date = "2026-12-10",
                isPaid = true
            ),
            // Current month unpaid recurring bill #1
            Transaction(
                id = "bill-1",
                name = "Internet",
                amount = 89.99,
                type = TransactionType.EXPENSE,
                category = "Utilities",
                date = "2026-12-22",
                isPaid = false,
                recurrence = Recurrence.MONTHLY,
                recurringGroupId = "rg-internet"
            ),
            // Current month unpaid one-off bill #2
            Transaction(
                id = "bill-2",
                name = "Dentist",
                amount = 215.00,
                type = TransactionType.EXPENSE,
                category = "Health",
                date = "2026-12-26",
                isPaid = false,
                recurrence = Recurrence.NONE
            ),
            // Current month unpaid bill #3 (should be omitted since widget takes next 2)
            Transaction(
                id = "bill-3",
                name = "Gym",
                amount = 55.00,
                type = TransactionType.EXPENSE,
                category = "Fitness",
                date = "2026-12-29",
                isPaid = false,
                recurrence = Recurrence.MONTHLY
            ),
            // Trashed transaction (must be ignored)
            Transaction(
                id = "tx-trashed",
                name = "Deleted",
                amount = 500.00,
                type = TransactionType.EXPENSE,
                category = "Other",
                date = "2026-12-12",
                isPaid = false,
                deletedAt = 1_700_000_000L
            ),
            // Previous month transaction (must not count toward this month)
            Transaction(
                id = "tx-prev-month",
                name = "November Rent",
                amount = 1500.00,
                type = TransactionType.EXPENSE,
                category = "Housing",
                date = "2026-11-28",
                isPaid = true
            )
        ),
        creditCards = listOf(
            CreditCard(id = "c1", name = "Visa", currentBalance = 425.40, creditLimit = 5000.0),
            CreditCard(id = "c2", name = "Amex", currentBalance = -30.00, creditLimit = 3000.0) // credit balance ignored like Home
        ),
        debts = listOf(
            Debt(
                id = "d1",
                name = "Auto Loan",
                totalAmount = 10000.00,
                totalRemaining = 4500.00,
                monthlyPayment = 320.00,
                isActive = true
            ),
            Debt(
                id = "d2",
                name = "Paid Off Loan",
                totalAmount = 2000.00,
                totalRemaining = 900.00,
                monthlyPayment = 100.00,
                isActive = false
            )
        ),
        settings = FinTrackSettings(
            checkingBalance = 3410.25,
            forecastBuffer = 200.0
        ),
        dashboardNetBalance = -215.60,
        dashboardMonthIncome = 4200.00,
        dashboardMonthSpending = 320.50,
        dashboardMonthSummaryMonth = "2026-12",
        hasDashboardChecking = true
    )

    private fun sampleServerForecast(): CashForecast = CashForecast(
        safeToSpend = 1842.50,
        lowestBalance = 620.00,
        lowestDate = "2026-12-26",
        buffer = 200.0,
        isLow = false,
        nextPayday = "2026-12-24",
        nextPayAmount = 2100.00,
        days = emptyList(),
        isServerForecast = true
    )

    @Test
    fun snapshotMapping_matchesHomeCalculationsAndBillTargets() {
        val updatedAt = Instant.parse("2026-12-20T14:30:00Z").toEpochMilli()
        val mapped = WidgetSnapshotMapper.fromSnapshot(
            snapshot = sampleFinTrackSnapshot(),
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = updatedAt,
            today = LocalDate.of(2026, 12, 20),
            currentMonth = YearMonth.of(2026, 12)
        )

        assertEquals(WidgetStatus.READY, mapped.status)
        assertEquals(1842.50, mapped.safeToSpend!!, 0.001)
        assertFalse(mapped.safeToSpendIsLow)
        assertEquals("2026-12-24", mapped.nextPayday)
        assertEquals(-215.60, mapped.netBalance!!, 0.001)
        assertEquals(3410.25, mapped.checkingBalance!!, 0.001)
        assertEquals(425.40, mapped.cardsOwed!!, 0.001)
        assertEquals(4500.00, mapped.debtsOwed!!, 0.001)
        assertEquals(4200.00, mapped.monthIncome!!, 0.001)
        assertEquals(320.50, mapped.monthExpenses!!, 0.001) // Server totalSpending, excluding unpaid future bills
        assertEquals("2026-12", mapped.monthSummaryMonth)
        assertEquals(updatedAt, mapped.updatedAtEpochMillis)

        assertEquals(3, mapped.upcomingBills.size)
        assertEquals("Internet", mapped.upcomingBills[0].name)
        assertEquals("2026-12-22", mapped.upcomingBills[0].date)
        assertEquals(89.99, mapped.upcomingBills[0].amount!!, 0.001)
        assertTrue(mapped.upcomingBills[0].isSubscription)
        assertEquals(WidgetIntents.DEST_SUBSCRIPTIONS, WidgetIntents.destinationForBill(mapped.upcomingBills[0].isSubscription))

        assertEquals("Dentist", mapped.upcomingBills[1].name)
        assertEquals("2026-12-26", mapped.upcomingBills[1].date)
        assertEquals(215.00, mapped.upcomingBills[1].amount!!, 0.001)
        assertFalse(mapped.upcomingBills[1].isSubscription)
        assertEquals(WidgetIntents.DEST_LEDGER, WidgetIntents.destinationForBill(mapped.upcomingBills[1].isSubscription))

        assertEquals("Gym", mapped.upcomingBills[2].name)
        assertEquals("2026-12-29", mapped.upcomingBills[2].date)
        assertEquals(55.00, mapped.upcomingBills[2].amount!!, 0.001)
        assertTrue(mapped.upcomingBills[2].isSubscription)

        val presentation = WidgetPresentationMapper.buildOverview(
            snapshot = mapped,
            hideAmounts = false,
            zoneId = ZoneId.of("America/Toronto"),
            currentMonth = YearMonth.of(2026, 12)
        )
        assertEquals("$1,842.50", presentation.safeToSpendText)
        assertEquals("Next payday Dec 24", presentation.nextPaydayText)
        assertEquals("-$215.60", presentation.netBalanceText)
        assertTrue(presentation.netBalanceIsNegative)
        assertEquals("$3,410.25", presentation.checkingText)
        assertEquals("$425.40", presentation.cardsOwedText)
        assertEquals("$4,500.00", presentation.debtsOwedText)
        assertEquals("+$4,200.00", presentation.monthInText)
        assertEquals("-$320.50", presentation.monthOutText)
        assertEquals("Updated 9:30 AM", presentation.updatedText)
        assertEquals("Open Quick Add in FinTrack", presentation.addButtonContentDescription)

        val safeWidget = WidgetPresentationMapper.buildSafeToSpend(mapped)
        assertEquals("$1,842.50", safeWidget.safeToSpendText)
        assertEquals("Until Dec 24", safeWidget.untilDateText)
    }

    @Test
    fun nextBills_onLastDayOfMonth_includesTodayAndNextMonthBills() {
        val lastDay = LocalDate.of(2026, 12, 31)
        val snapshot = FinTrackSnapshot(
            transactions = listOf(
                // Old unpaid bill in prior month (must not crowd out next bills)
                Transaction(
                    id = "old-unpaid",
                    name = "Old Medical",
                    amount = 40.00,
                    type = TransactionType.EXPENSE,
                    category = "Health",
                    date = "2026-11-15",
                    isPaid = false
                ),
                // Paid expense this month (counts toward Dec monthExpenses, not unpaid bills)
                Transaction(
                    id = "dec-paid",
                    name = "Groceries",
                    amount = 120.00,
                    type = TransactionType.EXPENSE,
                    category = "Groceries",
                    date = "2026-12-18",
                    isPaid = true
                ),
                // Unpaid bill due today on the last day of December
                Transaction(
                    id = "dec-31-bill",
                    name = "Phone",
                    amount = 65.00,
                    type = TransactionType.EXPENSE,
                    category = "Utilities",
                    date = "2026-12-31",
                    isPaid = false,
                    recurrence = Recurrence.MONTHLY
                ),
                // Next month's Rent due Jan 1
                Transaction(
                    id = "jan-01-rent",
                    name = "Rent",
                    amount = 1850.00,
                    type = TransactionType.EXPENSE,
                    category = "Housing",
                    date = "2027-01-01",
                    isPaid = false,
                    recurrence = Recurrence.MONTHLY,
                    recurringGroupId = "rg-rent"
                ),
                // Next month's Hydro due Jan 5
                Transaction(
                    id = "jan-05-hydro",
                    name = "Hydro",
                    amount = 92.50,
                    type = TransactionType.EXPENSE,
                    category = "Utilities",
                    date = "2027-01-05",
                    isPaid = false,
                    recurrence = Recurrence.NONE
                )
            ),
            settings = FinTrackSettings(checkingBalance = 2500.0),
            dashboardNetBalance = 600.0,
            dashboardMonthIncome = 3000.00,
            dashboardMonthSpending = 120.00,
            dashboardMonthSummaryMonth = "2026-12",
            hasDashboardChecking = true
        )

        // Case A: Dec 31 bill is unpaid -> saves Dec 31 Phone, Jan 1 Rent, and Jan 5 Hydro in date order
        val mappedWithToday = WidgetSnapshotMapper.fromSnapshot(
            snapshot = snapshot,
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = 1_767_200_000_000L,
            today = lastDay
        )
        assertEquals(3, mappedWithToday.upcomingBills.size)
        assertEquals("Phone", mappedWithToday.upcomingBills[0].name)
        assertEquals("2026-12-31", mappedWithToday.upcomingBills[0].date)
        assertEquals("Rent", mappedWithToday.upcomingBills[1].name)
        assertEquals("2027-01-01", mappedWithToday.upcomingBills[1].date)
        assertEquals("Hydro", mappedWithToday.upcomingBills[2].name)
        assertEquals("2027-01-05", mappedWithToday.upcomingBills[2].date)
        // Month expenses come from server totalSpending (120.00), NOT unpaid Dec 31 or Jan bills
        assertEquals(120.00, mappedWithToday.monthExpenses!!, 0.001)

        // Case B: Dec 31 bill is already paid -> rolls directly into next month's Jan 1 & Jan 5 bills
        val snapshotAllDecPaid = snapshot.copy(
            transactions = snapshot.transactions.map {
                if (it.id == "dec-31-bill") it.copy(isPaid = true) else it
            }
        )
        val mappedNextMonthOnly = WidgetSnapshotMapper.fromSnapshot(
            snapshot = snapshotAllDecPaid,
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = 1_767_200_000_000L,
            today = lastDay
        )
        assertEquals(2, mappedNextMonthOnly.upcomingBills.size)
        assertEquals("Rent", mappedNextMonthOnly.upcomingBills[0].name)
        assertEquals("2027-01-01", mappedNextMonthOnly.upcomingBills[0].date)
        assertTrue(mappedNextMonthOnly.upcomingBills[0].isSubscription)
        assertEquals("Hydro", mappedNextMonthOnly.upcomingBills[1].name)
        assertEquals("2027-01-05", mappedNextMonthOnly.upcomingBills[1].date)
        assertFalse(mappedNextMonthOnly.upcomingBills[1].isSubscription)
    }

    @Test
    fun missingValues_showDashNeverZero_andBeforeFirstSyncShowsOpenFinTrack() {
        val noData = WidgetSnapshot(status = WidgetStatus.NO_DATA)
        val noDataOverview = WidgetPresentationMapper.buildOverview(noData, hideAmounts = false)
        val noDataSafe = WidgetPresentationMapper.buildSafeToSpend(noData)
        assertEquals("Open FinTrack to load", noDataOverview.statusMessage)
        assertEquals("Open FinTrack to load", noDataSafe.statusMessage)

        val partialSnapshot = WidgetSnapshot(
            status = WidgetStatus.READY,
            safeToSpend = null,
            nextPayday = null,
            netBalance = null,
            checkingBalance = null,
            cardsOwed = null,
            debtsOwed = null,
            monthIncome = null,
            monthExpenses = null,
            upcomingBills = listOf(
                WidgetBillItem(id = "b1", name = "Hydro", date = "2026-12-28", amount = null, isSubscription = true)
            ),
            updatedAtEpochMillis = null
        )

        val overview = WidgetPresentationMapper.buildOverview(partialSnapshot, hideAmounts = false)
        assertEquals("—", overview.safeToSpendText)
        assertEquals("—", overview.netBalanceText)
        assertEquals("—", overview.checkingText)
        assertEquals("—", overview.cardsOwedText)
        assertEquals("—", overview.debtsOwedText)
        assertEquals("—", overview.monthInText)
        assertEquals("—", overview.monthOutText)
        assertEquals("—", overview.bills.single().amountText)
        assertEquals("Next 60 days", overview.nextPaydayText)
        assertNotEquals("$0.00", overview.safeToSpendText)
        assertNotEquals("$0.00", overview.netBalanceText)
        assertNotEquals("$0.00", overview.checkingText)

        val safe = WidgetPresentationMapper.buildSafeToSpend(partialSnapshot)
        assertEquals("—", safe.safeToSpendText)
        assertEquals("Next 60 days", safe.untilDateText)

        // Also verify mapper honours hasDashboardChecking = false
        val mappedNoChecking = WidgetSnapshotMapper.fromSnapshot(
            snapshot = sampleFinTrackSnapshot().copy(hasDashboardChecking = false, dashboardNetBalance = null),
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = 1_766_000_000_000L,
            today = LocalDate.of(2026, 12, 20)
        )
        assertNull(mappedNoChecking.checkingBalance)
        assertNull(mappedNoChecking.netBalance)
    }

    @Test
    fun hiddenAmounts_keepsSafeToSpendAndNetBalanceVisible_hidesAllOtherAmountsAndContentDescriptions() {
        val snapshot = WidgetSnapshotMapper.fromSnapshot(
            snapshot = sampleFinTrackSnapshot(),
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = Instant.parse("2026-12-20T14:30:00Z").toEpochMilli(),
            today = LocalDate.of(2026, 12, 20)
        )

        val hidden = WidgetPresentationMapper.buildOverview(
            snapshot = snapshot,
            hideAmounts = true,
            zoneId = ZoneId.of("America/Toronto"),
            currentMonth = YearMonth.of(2026, 12)
        )

        // Safe to Spend and Net balance STAY visible
        assertEquals("$1,842.50", hidden.safeToSpendText)
        assertTrue(hidden.safeToSpendContentDescription.contains("$1,842.50"))
        assertEquals("-$215.60", hidden.netBalanceText)
        assertTrue(hidden.netBalanceContentDescription.contains("-$215.60"))

        // Every other amount is replaced with dots
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hidden.checkingText)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hidden.cardsOwedText)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hidden.debtsOwedText)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hidden.monthInText)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hidden.monthOutText)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hidden.bills[0].amountText)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hidden.bills[1].amountText)

        // Content descriptions for hidden amounts NEVER leak real figures
        val hiddenDescriptions = listOf(
            hidden.checkingContentDescription,
            hidden.cardsOwedContentDescription,
            hidden.debtsOwedContentDescription,
            hidden.monthInContentDescription,
            hidden.monthOutContentDescription,
            hidden.bills[0].contentDescription,
            hidden.bills[1].contentDescription
        )
        val secretNumbers = listOf("3,410", "425", "4,500", "4,200", "320.50", "89.99", "215")
        hiddenDescriptions.forEach { desc ->
            assertTrue("Expected hidden description to mention hidden: $desc", desc.contains("hidden", ignoreCase = true))
            secretNumbers.forEach { secret ->
                assertFalse("Description '$desc' must not leak '$secret'", desc.contains(secret))
            }
        }
        assertEquals("Show amounts on widgets", hidden.hideToggleContentDescription)
    }

    @Test
    fun overviewLayoutHeightsAndBreakpoints_fit4x4With2BillsAnd4x2WithNetBalanceAt1xAnd1_3x() {
        // Every non-fallback tier's threshold must cover its real rendered height at 1.0x and 1.3x
        for (fontScale in listOf(1.0f, 1.3f)) {
            for (tier in listOf(
                OverviewWidgetTier.FULL,
                OverviewWidgetTier.NO_BILLS,
                OverviewWidgetTier.NO_IN_OUT,
                OverviewWidgetTier.NET_BALANCE_ONLY
            )) {
                val realHeight = OverviewWidgetLayoutSpec.estimatedContentHeightDp(tier, fontScale, billCount = 2)
                val threshold = OverviewWidgetLayoutSpec.requiredHeightDp(tier, fontScale, billCount = 2)
                assertTrue(
                    "Threshold $threshold must be >= real height $realHeight for $tier @ ${fontScale}x",
                    threshold >= realHeight
                )
                // Resolving at threshold picks this exact tier; 1dp below drops to the next tier
                assertEquals(tier, OverviewWidgetTier.resolve(threshold, fontScale, billCount = 2))
                assertNotEquals(tier, OverviewWidgetTier.resolve(threshold - 1f, fontScale, billCount = 2))
            }
        }

        // Default 4x4 on a normal phone (~310dp @ 1.0x) fits EVERYTHING including 2 bills
        val default4x4 = OverviewWidgetTier.resolve(heightDp = 310f, fontScale = 1.0f, billCount = 2)
        assertEquals(OverviewWidgetTier.FULL, default4x4)
        assertTrue(default4x4.showBills && default4x4.showInOut && default4x4.showAccountFigures && default4x4.showNetBalance)

        // Drop order as height shrinks: bills -> in/out -> small figures -> Net balance last
        val noBills = OverviewWidgetTier.resolve(heightDp = 240f, fontScale = 1.0f, billCount = 2)
        assertEquals(OverviewWidgetTier.NO_BILLS, noBills)
        assertFalse(noBills.showBills)
        assertTrue(noBills.showInOut && noBills.showAccountFigures && noBills.showNetBalance)

        val noInOut = OverviewWidgetTier.resolve(heightDp = 180f, fontScale = 1.0f, billCount = 2)
        assertEquals(OverviewWidgetTier.NO_IN_OUT, noInOut)
        assertFalse(noInOut.showBills || noInOut.showInOut)
        assertTrue(noInOut.showAccountFigures && noInOut.showNetBalance)

        // 4x2 fits BOTH Safe to Spend and Net balance at 1.0x (even at 110dp minResizeHeight) AND 1.3x (~130dp)
        val compact4x2At1x = OverviewWidgetTier.resolve(heightDp = 110f, fontScale = 1.0f)
        assertEquals(OverviewWidgetTier.NET_BALANCE_ONLY, compact4x2At1x)
        assertTrue(compact4x2At1x.showNetBalance)
        assertFalse(compact4x2At1x.showAccountFigures)

        val compact4x2At1_3x = OverviewWidgetTier.resolve(heightDp = 130f, fontScale = 1.3f)
        assertEquals(OverviewWidgetTier.NET_BALANCE_ONLY, compact4x2At1_3x)
        assertTrue(compact4x2At1_3x.showNetBalance)

        // Extremely short height drops Net balance last
        val heroOnly = OverviewWidgetTier.resolve(heightDp = 100f, fontScale = 1.3f)
        assertEquals(OverviewWidgetTier.HERO_ONLY, heroOnly)
        assertFalse(heroOnly.showNetBalance)

        // Header fits 3 x 48dp touch targets (Add, Hide, Refresh) + FinTrack/Updated at 360dp phone width (~300dp widget)
        assertTrue(OverviewWidgetLayoutSpec.HEADER_TOUCH_TARGET_DP >= 48f)
        assertEquals(3, OverviewWidgetLayoutSpec.HEADER_BUTTON_COUNT)
        val innerWidth360Phone = 300f - 2f * OverviewWidgetLayoutSpec.OUTER_HORIZONTAL_PAD_DP
        val remainingHeaderTextWidth = innerWidth360Phone -
            (OverviewWidgetLayoutSpec.HEADER_BUTTON_COUNT * OverviewWidgetLayoutSpec.HEADER_TOUCH_TARGET_DP)
        assertTrue("Header text area ($remainingHeaderTextWidth dp) must stay spacious", remainingHeaderTextWidth >= 120f)

        // Large amounts never exceed their tile width at 360dp phone width and 1.3x font scale
        val longAmount = "-$12,345.67"
        val tileTextWidth = ((innerWidth360Phone - OverviewWidgetLayoutSpec.METRIC_TILE_GAP_DP) / 2f) -
            (2f * OverviewWidgetLayoutSpec.METRIC_TILE_HPAD_DP)
        val tileSp = WidgetTextSizing.fitMonospaceSp(
            textLength = longAmount.length,
            availableWidthDp = tileTextWidth,
            maxSp = OverviewWidgetLayoutSpec.METRIC_VALUE_MAX_SP,
            minSp = OverviewWidgetLayoutSpec.METRIC_VALUE_MIN_SP,
            fontScale = 1.3f
        )
        assertTrue(
            WidgetTextSizing.estimatedMonospaceWidthDp(longAmount.length, tileSp, 1.3f) <= tileTextWidth + 0.5f
        )

        // Smaller resolved layouts keep compact 1.0x scale and exact drop order
        val resolved4x4Compact = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 300f,
            heightDp = 300f,
            fontScale = 1.0f,
            availableBills = 5
        )
        assertEquals(OverviewWidgetTier.FULL, resolved4x4Compact.tier)
        assertEquals(2, resolved4x4Compact.visibleBillCount)
        assertTrue(resolved4x4Compact.estimatedContentHeightDp <= 300f)

        val resolvedNoBills = OverviewWidgetLayoutSpec.resolveLayout(300f, 240f, 1.0f, availableBills = 5)
        assertEquals(OverviewWidgetTier.NO_BILLS, resolvedNoBills.tier)
        assertEquals(1.0f, resolvedNoBills.scale, 0.001f)
        assertEquals(0, resolvedNoBills.visibleBillCount)

        val resolved4x2 = OverviewWidgetLayoutSpec.resolveLayout(300f, 110f, 1.0f, availableBills = 5)
        assertEquals(OverviewWidgetTier.NET_BALANCE_ONLY, resolved4x2.tier)
        assertEquals(1.0f, resolved4x2.scale, 0.001f)
    }

    @Test
    fun tallOverview430x495_scalesUpTo1_5xEnlargesSafeToSpendMostAddsWholeBillsAndSpreadsRemainder() {
        // 430dp wide x 495dp tall at 1.0x font scale with 5 stored bills
        val tall1x = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 430f,
            heightDp = 495f,
            fontScale = 1.0f,
            availableBills = 5
        )
        assertEquals(OverviewWidgetTier.FULL, tall1x.tier)
        assertEquals(1.5f, tall1x.scale, 0.01f)

        // Safe to Spend grows by the largest ratio of all text elements
        val heroGrowth = tall1x.heroAmountMaxSp / OverviewWidgetLayoutSpec.HERO_AMOUNT_MAX_SP
        val metricGrowth = tall1x.metricValueMaxSp / OverviewWidgetLayoutSpec.METRIC_VALUE_MAX_SP
        val inOutGrowth = tall1x.inOutValueMaxSp / OverviewWidgetLayoutSpec.IN_OUT_VALUE_MAX_SP
        val billGrowth = tall1x.billAmountMaxSp / OverviewWidgetLayoutSpec.BILL_AMOUNT_MAX_SP
        assertTrue("Safe to Spend ($heroGrowth) must enlarge more than metrics ($metricGrowth)", heroGrowth > metricGrowth)
        assertTrue("Safe to Spend ($heroGrowth) must enlarge more than in/out ($inOutGrowth)", heroGrowth > inOutGrowth)
        assertTrue("Safe to Spend ($heroGrowth) must enlarge more than bills ($billGrowth)", heroGrowth > billGrowth)

        // All labels reach at least 12sp when there is room
        assertTrue("Header updated label should be >= 12sp (${tall1x.headerUpdatedSp})", tall1x.headerUpdatedSp >= 12f)
        assertTrue("Hero label should be >= 12sp (${tall1x.heroLabelSp})", tall1x.heroLabelSp >= 12f)
        assertTrue("Metric label should be >= 12sp (${tall1x.metricLabelSp})", tall1x.metricLabelSp >= 12f)
        assertTrue("In/Out label should be >= 12sp (${tall1x.inOutLabelSp})", tall1x.inOutLabelSp >= 12f)
        assertTrue("Bill date label should be >= 12sp (${tall1x.billDateSp})", tall1x.billDateSp >= 12f)

        // Padding and gaps scaled up meaningfully above compact defaults
        assertTrue(tall1x.outerTopPadDp > OverviewWidgetLayoutSpec.OUTER_TOP_PAD_DP)
        assertTrue(tall1x.sectionGapDp > OverviewWidgetLayoutSpec.SECTION_GAP_DP)
        assertTrue(tall1x.tileVPadDp > OverviewWidgetLayoutSpec.METRIC_TILE_VPAD_DP)

        // Whole extra bills added beyond 2 (3 fit at 495dp, up to 5 when even taller)
        assertTrue("Expected > 2 bills at 430x495, got ${tall1x.visibleBillCount}", tall1x.visibleBillCount in 3..5)
        assertTrue(tall1x.billRowHeightDp >= OverviewWidgetLayoutSpec.BILL_ROW_TOUCH_TARGET_DP)

        // Remainder spread evenly: fills height without overflow and leaves no large bottom gap
        assertTrue(
            "Estimated height ${tall1x.estimatedContentHeightDp}dp must fit inside 495dp",
            tall1x.estimatedContentHeightDp <= 495f
        )
        assertTrue(
            "Bottom gap ${495f - tall1x.estimatedContentHeightDp}dp must be small (<= 8dp)",
            495f - tall1x.estimatedContentHeightDp <= 8f
        )

        // Adding another bill row beyond visibleBillCount would not fit within 495dp
        if (tall1x.visibleBillCount < 5) {
            val extraRowNeeded = tall1x.billRowHeightDp + OverviewWidgetLayoutSpec.BILL_GAP_MAX_DP
            val withoutSpreadHeight = tall1x.estimatedContentHeightDp -
                (7 + (tall1x.visibleBillCount - 1)) * (tall1x.sectionGapDp - OverviewWidgetLayoutSpec.SECTION_GAP_MAX_DP).coerceAtLeast(0f)
            assertTrue(withoutSpreadHeight + extraRowNeeded > 495f - OverviewWidgetLayoutSpec.STANDARD_SAFETY_BUFFER_DP)
        }

        // Even taller widget (~600dp) fits all 5 whole bill rows without exceeding 5
        val extraTall = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 430f,
            heightDp = 600f,
            fontScale = 1.0f,
            availableBills = 5
        )
        assertEquals(5, extraTall.visibleBillCount)
        assertTrue(extraTall.estimatedContentHeightDp <= 600f)
        assertTrue(600f - extraTall.estimatedContentHeightDp <= 8f)

        // 430x495 at 1.3x font scale also scales cleanly with zero clipping and no large bottom gap
        val tall1_3x = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 430f,
            heightDp = 495f,
            fontScale = 1.3f,
            availableBills = 5
        )
        assertEquals(OverviewWidgetTier.FULL, tall1_3x.tier)
        assertTrue("Should scale up at 430x495 @ 1.3x (${tall1_3x.scale})", tall1_3x.scale > 1.25f)
        assertTrue(tall1_3x.metricLabelSp >= 12f)
        assertTrue(tall1_3x.estimatedContentHeightDp <= 495f)
        assertTrue(495f - tall1_3x.estimatedContentHeightDp <= 8f)

        // Narrow 360dp phone (~300dp widget) stretched tall to 495dp at 1.3x font scale never cuts off amounts
        val narrowTall1_3x = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 300f,
            heightDp = 495f,
            fontScale = 1.3f,
            availableBills = 5
        )
        assertEquals(OverviewWidgetTier.FULL, narrowTall1_3x.tier)
        assertTrue(narrowTall1_3x.estimatedContentHeightDp <= 495f)
        val innerWidth = 300f - 2f * narrowTall1_3x.outerHorizontalPadDp
        val tileTextWidth = ((innerWidth - OverviewWidgetLayoutSpec.METRIC_TILE_GAP_DP) / 2f) -
            (2f * narrowTall1_3x.tileHPadDp)
        val longAmount = "-$12,345.67"
        val fittedTileSp = WidgetTextSizing.fitMonospaceSp(
            textLength = longAmount.length,
            availableWidthDp = tileTextWidth,
            maxSp = narrowTall1_3x.metricValueMaxSp,
            minSp = OverviewWidgetLayoutSpec.METRIC_VALUE_MIN_SP,
            fontScale = 1.3f
        )
        assertTrue(
            WidgetTextSizing.estimatedMonospaceWidthDp(longAmount.length, fittedTileSp, 1.3f) <= tileTextWidth + 0.5f
        )
    }

    @Test
    fun snapshotSavesUpToFiveBills_andHideAmountsMasksAllFiveBillsAndDescriptions() {
        val sixBills = (1..6).map { idx ->
            Transaction(
                id = "bill-$idx",
                name = "Bill $idx",
                amount = 100.0 + idx * 11.11,
                type = TransactionType.EXPENSE,
                category = "Utilities",
                date = "2027-01-0$idx",
                isPaid = false,
                recurrence = if (idx % 2 == 0) Recurrence.MONTHLY else Recurrence.NONE
            )
        }
        val mapped = WidgetSnapshotMapper.fromSnapshot(
            snapshot = FinTrackSnapshot(
                transactions = sixBills,
                settings = FinTrackSettings(checkingBalance = 2500.0),
                dashboardNetBalance = 420.0,
                hasDashboardChecking = true
            ),
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = 1_767_200_000_000L,
            today = LocalDate.of(2026, 12, 31)
        )

        // Snapshot caps at 5 bills in date order
        assertEquals(5, mapped.upcomingBills.size)
        assertEquals(listOf("Bill 1", "Bill 2", "Bill 3", "Bill 4", "Bill 5"), mapped.upcomingBills.map { it.name })

        // Hide amounts masks every single one of the 5 bills and never leaks their figures in descriptions
        val hidden = WidgetPresentationMapper.buildOverview(mapped, hideAmounts = true)
        assertEquals(5, hidden.bills.size)
        assertEquals("$1,842.50", hidden.safeToSpendText)
        assertEquals("$420.00", hidden.netBalanceText)
        hidden.bills.forEachIndexed { index, bill ->
            val rawAmt = mapped.upcomingBills[index].amount!!
            assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, bill.amountText)
            assertTrue(bill.contentDescription.contains("hidden", ignoreCase = true))
            assertFalse(bill.contentDescription.contains(rawAmt.toInt().toString()))
        }
    }

    @Test
    fun safeToSpend2x2Layout_fitsWidthAndHeightAt360dpAnd1_3xFontScale() {
        val testCases = listOf(
            // (widthDp, heightDp, fontScale, amount)
            Triple(110f, 110f, 1.0f) to "$1,842.50",
            Triple(148f, 135f, 1.3f) to "-$12,345.67",
            Triple(130f, 120f, 1.3f) to "$1,842.50"
        )
        for ((dims, amount) in testCases) {
            val (w, h, fs) = dims
            val metrics = SafeToSpendWidgetLayoutSpec.resolve(
                widthDp = w,
                heightDp = h,
                fontScale = fs,
                amountLength = amount.length,
                netBalanceLength = "-$215.60".length
            )
            assertTrue("Add button must be >= 48dp", metrics.addButtonHeightDp >= 48f)
            assertFalse("Smallest 2x2 must drop Net balance first", metrics.showNetBalance)
            assertTrue(
                "2x2 height ${metrics.estimatedContentHeightDp}dp must fit inside ${h}dp @ ${fs}x",
                metrics.estimatedContentHeightDp <= h + 0.5f
            )
            assertTrue(
                "2x2 amount width ${metrics.estimatedAmountWidthDp}dp must fit inside ${metrics.availableTextWidthDp}dp @ ${fs}x",
                metrics.estimatedAmountWidthDp <= metrics.availableTextWidthDp + 0.5f
            )
        }
    }

    @Test
    fun safeToSpend200x233Layout_scalesAmountAndLabelsAndShowsNetBalanceWithoutClipping() {
        // 200dp wide x 233dp tall @ 1.0x with typical amount ($1,842.50) and negative Net balance (-$215.60)
        val medium = SafeToSpendWidgetLayoutSpec.resolve(
            widthDp = 200f,
            heightDp = 233f,
            fontScale = 1.0f,
            amountLength = "$1,842.50".length,
            netBalanceLength = "-$215.60".length
        )
        assertTrue("Add button must be >= 48dp", medium.addButtonHeightDp >= 48f)
        assertTrue("Amount should scale up well above 18sp (${medium.amountSp})", medium.amountSp >= 28f)
        assertTrue("Amount must cap at <= 40sp (${medium.amountSp})", medium.amountSp <= 40f)
        assertTrue("Label should scale up towards 16sp (${medium.labelSp})", medium.labelSp >= 15f)
        assertTrue("Label must cap at <= 16sp (${medium.labelSp})", medium.labelSp <= 16f)
        assertEquals(medium.labelSp, medium.untilSp, 0.01f)
        assertTrue("Net balance should show when room remains at 200x233", medium.showNetBalance)
        assertEquals("Net balance", medium.netBalanceLabelText)
        assertTrue(medium.estimatedContentHeightDp <= 233f)
        assertTrue(medium.estimatedAmountWidthDp <= medium.availableTextWidthDp + 0.5f)
        assertTrue(medium.estimatedNetBalanceRowWidthDp <= medium.availableTextWidthDp + 0.5f)

        // Shorter amount ($95.00) at 200x233dp scales right up to ~40sp
        val shortAmt = SafeToSpendWidgetLayoutSpec.resolve(
            widthDp = 200f,
            heightDp = 233f,
            fontScale = 1.0f,
            amountLength = "$95.00".length,
            netBalanceLength = "$420.00".length
        )
        assertEquals(40f, shortAmt.amountSp, 0.5f)
        assertTrue(shortAmt.showNetBalance)
        assertTrue(shortAmt.estimatedContentHeightDp <= 233f)

        // Long amounts (-$12,345.67 for both Safe to Spend and Net balance) at 200x233dp @ 1.3x never clip
        val longAt1_3x = SafeToSpendWidgetLayoutSpec.resolve(
            widthDp = 200f,
            heightDp = 233f,
            fontScale = 1.3f,
            amountLength = "-$12,345.67".length,
            netBalanceLength = "-$12,345.67".length
        )
        assertTrue("Add button must be >= 48dp", longAt1_3x.addButtonHeightDp >= 48f)
        assertTrue(longAt1_3x.estimatedContentHeightDp <= 233f)
        assertTrue(longAt1_3x.estimatedAmountWidthDp <= longAt1_3x.availableTextWidthDp + 0.5f)
        if (longAt1_3x.showNetBalance) {
            assertTrue(longAt1_3x.estimatedNetBalanceRowWidthDp <= longAt1_3x.availableTextWidthDp + 0.5f)
        }

        // Narrow 360dp phone (148dp widget width) stretched tall to 233dp @ 1.3x with -$12,345.67 never clips
        val narrowTall1_3x = SafeToSpendWidgetLayoutSpec.resolve(
            widthDp = 148f,
            heightDp = 233f,
            fontScale = 1.3f,
            amountLength = "-$12,345.67".length,
            netBalanceLength = "-$12,345.67".length
        )
        assertTrue(narrowTall1_3x.estimatedContentHeightDp <= 233f)
        assertTrue(narrowTall1_3x.estimatedAmountWidthDp <= narrowTall1_3x.availableTextWidthDp + 0.5f)
        if (narrowTall1_3x.showNetBalance) {
            assertTrue(narrowTall1_3x.estimatedNetBalanceRowWidthDp <= narrowTall1_3x.availableTextWidthDp + 0.5f)
        }

        // Net balance on Safe to Spend stays visible even when Hide amounts is on, and shows dash when missing
        val readyWithNet = WidgetSnapshot(
            status = WidgetStatus.READY,
            safeToSpend = 1842.50,
            nextPayday = "2026-12-24",
            netBalance = -215.60
        )
        val safePresentation = WidgetPresentationMapper.buildSafeToSpend(readyWithNet)
        assertEquals("-$215.60", safePresentation.netBalanceText)
        assertTrue(safePresentation.netBalanceIsNegative)
        assertTrue(safePresentation.netBalanceContentDescription.contains("-$215.60"))
        assertNotEquals(WidgetPresentationMapper.MASKED_AMOUNT, safePresentation.netBalanceText)

        val missingNet = WidgetPresentationMapper.buildSafeToSpend(readyWithNet.copy(netBalance = null))
        assertEquals(WidgetPresentationMapper.MISSING_VALUE, missingNet.netBalanceText)
        assertFalse(missingNet.netBalanceIsNegative)
        assertNotEquals("$0.00", missingNet.netBalanceText)
    }

    @Test
    fun liveStoreFlows_emitImmediatelyOnTwoHideTapsRefreshExpiryAndSignOut() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("test_live_flow_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store = WidgetSnapshotStore(prefs = prefs, crypto = ReversingTestCrypto())

        val ready = WidgetSnapshotMapper.fromSnapshot(
            snapshot = sampleFinTrackSnapshot(),
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = Instant.parse("2026-12-20T14:30:00Z").toEpochMilli(),
            today = LocalDate.of(2026, 12, 20)
        )

        // Initial state
        assertEquals(WidgetStatus.NO_DATA, store.snapshotFlow.value.status)
        assertFalse(store.hideAmountsFlow.value)

        // Refresh emits immediately to live flow
        assertTrue(store.saveSnapshot(ready))
        assertEquals(ready, store.snapshotFlow.value)

        // Tap 1 on Hide amounts -> flow immediately becomes true and hides non-hero figures
        assertTrue(store.toggleHideAmounts())
        assertTrue(store.hideAmountsFlow.value)
        val afterFirstTap = WidgetPresentationMapper.buildOverview(
            store.snapshotFlow.value,
            store.hideAmountsFlow.value
        )
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, afterFirstTap.checkingText)
        assertEquals("$1,842.50", afterFirstTap.safeToSpendText)

        // Tap 2 on Hide amounts immediately after -> flow immediately flips back to false
        assertFalse(store.toggleHideAmounts())
        assertFalse(store.hideAmountsFlow.value)
        val afterSecondTap = WidgetPresentationMapper.buildOverview(
            store.snapshotFlow.value,
            store.hideAmountsFlow.value
        )
        assertEquals("$3,410.25", afterSecondTap.checkingText)

        // Session expiry emits immediately
        assertTrue(store.saveSnapshot(WidgetSnapshot(status = WidgetStatus.SESSION_EXPIRED)))
        assertEquals(WidgetStatus.SESSION_EXPIRED, store.snapshotFlow.value.status)

        // Sign out clears snapshot and emits NO_DATA immediately
        store.clearSnapshot()
        assertEquals(WidgetStatus.NO_DATA, store.snapshotFlow.value.status)
        assertNull(store.snapshotFlow.value.safeToSpend)
    }

    @Test
    fun expiredSession_marksSessionExpiredCancelsJobAndUpdatesWidgets() = runTest {
        val previous = WidgetSnapshot(
            status = WidgetStatus.READY,
            safeToSpend = 900.0,
            updatedAtEpochMillis = 1_766_000_000_000L
        )
        val store = FakeWidgetStorage(initialSnapshot = previous)
        var cancelled = 0
        var updated = 0
        val unauthorized = HttpException(
            Response.error<String>(401, """{"error":"Unauthorized"}""".toResponseBody("application/json".toMediaType()))
        )

        val coordinator = WidgetRefreshCoordinator(
            currentSessionToken = { "session-token-1" },
            fetchRemoteSnapshot = { Result.failure(unauthorized) },
            fetchServerForecast = { Result.success(sampleServerForecast()) },
            widgetStore = store,
            onWidgetsUpdated = { updated += 1 },
            onCancelScheduledWork = { cancelled += 1 }
        )

        val outcome = coordinator.refresh()

        assertEquals(WidgetRefreshOutcome.SESSION_EXPIRED, outcome)
        assertEquals(WidgetStatus.SESSION_EXPIRED, store.snapshot.status)
        assertEquals(1, cancelled)
        assertEquals(1, updated)
        assertEquals(
            "Sign in to update",
            WidgetPresentationMapper.buildOverview(store.snapshot, false).statusMessage
        )
        assertEquals(
            "Sign in to update",
            WidgetPresentationMapper.buildSafeToSpend(store.snapshot).statusMessage
        )
    }

    @Test
    fun failedRefresh_keepsLastNumbersAndLastUpdatedTime() = runTest {
        val lastUpdated = 1_766_100_000_000L
        val lastGood = WidgetSnapshot(
            status = WidgetStatus.READY,
            safeToSpend = 1525.75,
            nextPayday = "2026-12-24",
            netBalance = 410.00,
            checkingBalance = 2800.00,
            updatedAtEpochMillis = lastUpdated
        )
        val store = FakeWidgetStorage(initialSnapshot = lastGood)
        var cancelled = 0
        var updated = 0

        val coordinator = WidgetRefreshCoordinator(
            currentSessionToken = { "session-token-1" },
            fetchRemoteSnapshot = { Result.failure(IOException("Server waking up")) },
            fetchServerForecast = { Result.success(sampleServerForecast()) },
            widgetStore = store,
            onWidgetsUpdated = { updated += 1 },
            onCancelScheduledWork = { cancelled += 1 }
        )

        val outcome = coordinator.refresh()

        assertEquals(WidgetRefreshOutcome.FAILED_KEPT_LAST, outcome)
        assertEquals(lastGood, store.snapshot)
        assertEquals(1525.75, store.snapshot.safeToSpend!!, 0.001)
        assertEquals(lastUpdated, store.snapshot.updatedAtEpochMillis)
        assertEquals(0, cancelled)
        assertEquals(0, updated)
        assertEquals(0, store.saveCalls)
    }

    @Test
    fun signOutDuringInFlightRefresh_neverBringsBackWidgetData() = runTest {
        var activeToken: String? = "session-token-A"
        val store = FakeWidgetStorage(
            initialSnapshot = WidgetSnapshot(
                status = WidgetStatus.READY,
                safeToSpend = 1000.0,
                updatedAtEpochMillis = 1_766_000_000_000L
            )
        )
        var updated = 0

        // Case 1: Sign out happens while fetchServerForecast is in flight and succeeds
        val coordinator = WidgetRefreshCoordinator(
            currentSessionToken = { activeToken },
            fetchRemoteSnapshot = { Result.success(sampleFinTrackSnapshot()) },
            fetchServerForecast = {
                // User signs out before background refresh finishes
                activeToken = null
                store.clearSnapshot()
                Result.success(sampleServerForecast())
            },
            widgetStore = store,
            onWidgetsUpdated = { updated += 1 },
            onCancelScheduledWork = {},
            todayProvider = { LocalDate.of(2026, 12, 20) }
        )

        val outcome = coordinator.refresh()
        assertEquals(WidgetRefreshOutcome.NO_SESSION, outcome)
        assertEquals(WidgetStatus.NO_DATA, store.snapshot.status)
        assertNull(store.snapshot.safeToSpend)
        assertEquals(0, store.saveCalls)
        assertEquals(0, updated)

        // Case 2: Sign out happens while fetchRemoteSnapshot returns 401 -> stays NO_DATA, not SESSION_EXPIRED
        activeToken = "session-token-B"
        val unauthorized = HttpException(
            Response.error<String>(401, """{"error":"Unauthorized"}""".toResponseBody("application/json".toMediaType()))
        )
        val coordinator401 = WidgetRefreshCoordinator(
            currentSessionToken = { activeToken },
            fetchRemoteSnapshot = {
                activeToken = null
                store.clearSnapshot()
                Result.failure(unauthorized)
            },
            fetchServerForecast = { Result.success(sampleServerForecast()) },
            widgetStore = store,
            onWidgetsUpdated = { updated += 1 },
            onCancelScheduledWork = {}
        )

        val outcome401 = coordinator401.refresh()
        assertEquals(WidgetRefreshOutcome.NO_SESSION, outcome401)
        assertEquals(WidgetStatus.NO_DATA, store.snapshot.status)
        assertEquals(0, store.saveCalls)

        // Case 3: User signs out and signs into a different session token mid-refresh -> old fetch aborted
        activeToken = "session-token-old"
        val coordinatorSwitched = WidgetRefreshCoordinator(
            currentSessionToken = { activeToken },
            fetchRemoteSnapshot = {
                activeToken = "session-token-new"
                Result.success(sampleFinTrackSnapshot())
            },
            fetchServerForecast = { Result.success(sampleServerForecast()) },
            widgetStore = store,
            onWidgetsUpdated = { updated += 1 },
            onCancelScheduledWork = {}
        )
        assertEquals(WidgetRefreshOutcome.NO_SESSION, coordinatorSwitched.refresh())
        assertEquals(0, store.saveCalls)
    }

    @Test
    fun signOut_deletesSnapshotCancelsJobAndClearsWidgets() = runTest {
        val existing = WidgetSnapshot(
            status = WidgetStatus.READY,
            safeToSpend = 1234.56,
            netBalance = 500.00,
            checkingBalance = 3000.00,
            updatedAtEpochMillis = 1_766_100_000_000L
        )
        val store = FakeWidgetStorage(initialSnapshot = existing, initialHidden = true)
        var cancelled = 0
        var updated = 0

        val coordinator = WidgetRefreshCoordinator(
            currentSessionToken = { null },
            fetchRemoteSnapshot = { Result.success(FinTrackSnapshot()) },
            fetchServerForecast = { Result.success(sampleServerForecast()) },
            widgetStore = store,
            onWidgetsUpdated = { updated += 1 },
            onCancelScheduledWork = { cancelled += 1 }
        )

        coordinator.handleSignOut()

        assertEquals(1, store.clearCalls)
        assertEquals(WidgetStatus.NO_DATA, store.snapshot.status)
        assertNull(store.snapshot.safeToSpend)
        assertNull(store.snapshot.updatedAtEpochMillis)
        assertEquals(1, cancelled)
        assertEquals(1, updated)
        assertEquals(
            "Open FinTrack to load",
            WidgetPresentationMapper.buildOverview(store.snapshot, store.hideAmounts).statusMessage
        )
        assertEquals(
            "Open FinTrack to load",
            WidgetPresentationMapper.buildSafeToSpend(store.snapshot).statusMessage
        )
    }

    @Test
    fun encryptedWidgetStore_persistsEncryptedSnapshotAndHideAmountsDefaultOff() {
        val context = RuntimeEnvironment.getApplication()
        val prefs = context.getSharedPreferences("test_widget_store_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val store = WidgetSnapshotStore(prefs = prefs, crypto = ReversingTestCrypto())
        assertFalse(store.isHideAmountsEnabled())
        assertEquals(WidgetStatus.NO_DATA, store.readSnapshot().status)

        val snap = WidgetSnapshot(
            status = WidgetStatus.READY,
            safeToSpend = 1842.50,
            netBalance = -215.60,
            checkingBalance = 3410.25,
            updatedAtEpochMillis = 1_766_100_000_000L
        )
        assertTrue(store.saveSnapshot(snap))

        // Stored preference value must not contain plaintext dollar amounts
        val rawStored = prefs.getString("widget_enc_snapshot_v1", null)!!
        assertFalse(rawStored.contains("1842.5"))
        assertFalse(rawStored.contains("3410.25"))

        // Round-trip decryption returns exact snapshot
        assertEquals(snap, store.readSnapshot())
        assertEquals(snap, store.snapshotFlow.value)

        // Hide amounts toggle persists
        assertTrue(store.toggleHideAmounts())
        assertTrue(store.isHideAmountsEnabled())
        assertTrue(store.hideAmounts.value)

        // Clearing snapshot wipes financial data while preserving privacy choice
        store.clearSnapshot()
        assertEquals(WidgetStatus.NO_DATA, store.readSnapshot().status)
        assertEquals(WidgetStatus.NO_DATA, store.snapshotFlow.value.status)
        assertTrue(store.isHideAmountsEnabled())
    }

    @Test
    fun widgetIntents_createDistinctExplicitIntentsAndImmutablePendingIntents() {
        val context = RuntimeEnvironment.getApplication()
        val homeIntent = WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_HOME)
        val addIntent = WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_QUICK_ADD)
        val subsIntent = WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_SUBSCRIPTIONS)
        val ledgerIntent = WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_LEDGER)

        assertEquals(WidgetIntents.DEST_HOME, homeIntent.getStringExtra(WidgetIntents.EXTRA_WIDGET_DESTINATION))
        assertEquals(WidgetIntents.DEST_QUICK_ADD, addIntent.getStringExtra(WidgetIntents.EXTRA_WIDGET_DESTINATION))
        assertEquals(WidgetIntents.DEST_SUBSCRIPTIONS, subsIntent.getStringExtra(WidgetIntents.EXTRA_WIDGET_DESTINATION))
        assertEquals(WidgetIntents.DEST_LEDGER, ledgerIntent.getStringExtra(WidgetIntents.EXTRA_WIDGET_DESTINATION))

        assertNotEquals(homeIntent.data, addIntent.data)
        assertNotEquals(subsIntent.data, ledgerIntent.data)

        val pi = WidgetIntents.createImmutablePendingIntent(context, WidgetIntents.DEST_QUICK_ADD)
        assertEquals(context.packageName, pi.creatorPackage)
    }

    @Test
    fun widgetInAndOut_matchServerTotalsAndIgnoreUnpaidFutureBillsAndFutureIncome() {
        val snapshot = FinTrackSnapshot(
            transactions = listOf(
                // Cleared spending so far this month: $1,990.11
                Transaction(
                    id = "exp-cleared",
                    name = "Rent & Groceries",
                    amount = 1990.11,
                    type = TransactionType.EXPENSE,
                    category = "Housing",
                    date = "2026-12-10",
                    isPaid = true
                ),
                // Unpaid future bills later this month totaling $204.64 (must NOT be added to Out)
                Transaction(
                    id = "bill-gym",
                    name = "Gym",
                    amount = 54.99,
                    type = TransactionType.EXPENSE,
                    category = "Fitness",
                    date = "2026-12-22",
                    isPaid = false,
                    recurrence = Recurrence.MONTHLY
                ),
                Transaction(
                    id = "bill-rogers",
                    name = "Rogers",
                    amount = 74.66,
                    type = TransactionType.EXPENSE,
                    category = "Utilities",
                    date = "2026-12-23",
                    isPaid = false,
                    recurrence = Recurrence.MONTHLY
                ),
                Transaction(
                    id = "bill-bus",
                    name = "Bus Pass",
                    amount = 65.00,
                    type = TransactionType.EXPENSE,
                    category = "Transit",
                    date = "2026-12-25",
                    isPaid = false,
                    recurrence = Recurrence.MONTHLY
                ),
                Transaction(
                    id = "bill-prime",
                    name = "Prime Video",
                    amount = 9.99,
                    type = TransactionType.EXPENSE,
                    category = "Subscriptions",
                    date = "2026-12-27",
                    isPaid = false,
                    recurrence = Recurrence.MONTHLY
                ),
                // Cleared income so far this month: $2,100.00
                Transaction(
                    id = "inc-cleared",
                    name = "Paycheque 1",
                    amount = 2100.00,
                    type = TransactionType.INCOME,
                    category = "Salary",
                    date = "2026-12-12",
                    isPaid = true
                ),
                // Income dated later this month: $2,100.00 (must NOT be added to In)
                Transaction(
                    id = "inc-future",
                    name = "Paycheque 2",
                    amount = 2100.00,
                    type = TransactionType.INCOME,
                    category = "Salary",
                    date = "2026-12-26",
                    isPaid = false
                )
            ),
            settings = FinTrackSettings(checkingBalance = 3410.25, forecastBuffer = 200.0),
            dashboardNetBalance = 412.50,
            dashboardMonthIncome = 2100.00,
            dashboardMonthSpending = 1990.11,
            dashboardMonthSummaryMonth = "2026-12",
            hasDashboardChecking = true
        )

        val mapped = WidgetSnapshotMapper.fromSnapshot(
            snapshot = snapshot,
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = Instant.parse("2026-12-20T14:30:00Z").toEpochMilli(),
            today = LocalDate.of(2026, 12, 20),
            currentMonth = YearMonth.of(2026, 12)
        )

        // Out equals server totalSpending ($1,990.11), NOT sum of all Dec expenses ($2,194.75)
        assertEquals(1990.11, mapped.monthExpenses!!, 0.001)
        // In equals server totalIncome ($2,100.00), NOT sum of all Dec income ($4,200.00)
        assertEquals(2100.00, mapped.monthIncome!!, 0.001)
        assertEquals("2026-12", mapped.monthSummaryMonth)
        // Upcoming unpaid bills list is unaffected and still contains all 4 unpaid future bills
        assertEquals(4, mapped.upcomingBills.size)

        val visible = WidgetPresentationMapper.buildOverview(
            snapshot = mapped,
            hideAmounts = false,
            currentMonth = YearMonth.of(2026, 12)
        )
        assertEquals("+$2,100.00", visible.monthInText)
        assertEquals("-$1,990.11", visible.monthOutText)

        // Hide amounts still masks both In and Out
        val hidden = WidgetPresentationMapper.buildOverview(
            snapshot = mapped,
            hideAmounts = true,
            currentMonth = YearMonth.of(2026, 12)
        )
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hidden.monthInText)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hidden.monthOutText)
        assertFalse(hidden.monthInContentDescription.contains("2,100"))
        assertFalse(hidden.monthOutContentDescription.contains("1,990"))
    }

    @Test
    fun missingServerMonthlySummary_keepsLastSavedTotalsOrShowsDashNeverSumsTransactions() = runTest {
        val dec2026 = YearMonth.of(2026, 12)
        val txOnlySnapshot = sampleFinTrackSnapshot().copy(
            dashboardMonthIncome = null,
            dashboardMonthSpending = null,
            dashboardMonthSummaryMonth = null
        )

        // 1) Never had server totals -> stays null and displays dash, NEVER sums transactions
        val firstMapped = WidgetSnapshotMapper.fromSnapshot(
            snapshot = txOnlySnapshot,
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = Instant.parse("2026-12-20T14:30:00Z").toEpochMilli(),
            today = LocalDate.of(2026, 12, 20),
            currentMonth = dec2026,
            previousSnapshot = WidgetSnapshot(status = WidgetStatus.NO_DATA)
        )
        assertNull(firstMapped.monthIncome)
        assertNull(firstMapped.monthExpenses)
        assertNull(firstMapped.monthSummaryMonth)
        val firstPresentation = WidgetPresentationMapper.buildOverview(
            snapshot = firstMapped,
            hideAmounts = false,
            currentMonth = dec2026
        )
        assertEquals(WidgetPresentationMapper.MISSING_VALUE, firstPresentation.monthInText)
        assertEquals(WidgetPresentationMapper.MISSING_VALUE, firstPresentation.monthOutText)
        assertNotEquals("$0.00", firstPresentation.monthInText)
        assertNotEquals("$0.00", firstPresentation.monthOutText)

        // 2) Previously saved server totals exist for the SAME month -> background refresh with missing summary keeps them
        val previousReady = WidgetSnapshot(
            status = WidgetStatus.READY,
            safeToSpend = 1500.00,
            monthIncome = 2100.00,
            monthExpenses = 1990.11,
            monthSummaryMonth = "2026-12",
            updatedAtEpochMillis = 1_766_000_000_000L
        )
        val store = FakeWidgetStorage(initialSnapshot = previousReady)
        val coordinator = WidgetRefreshCoordinator(
            currentSessionToken = { "session-token-1" },
            fetchRemoteSnapshot = { Result.success(txOnlySnapshot) },
            fetchServerForecast = { Result.success(sampleServerForecast()) },
            widgetStore = store,
            onWidgetsUpdated = {},
            onCancelScheduledWork = {},
            todayProvider = { LocalDate.of(2026, 12, 20) }
        )
        val outcome = coordinator.refresh()
        assertEquals(WidgetRefreshOutcome.UPDATED, outcome)
        assertEquals(2100.00, store.snapshot.monthIncome!!, 0.001)
        assertEquals(1990.11, store.snapshot.monthExpenses!!, 0.001)
        assertEquals("2026-12", store.snapshot.monthSummaryMonth)
        val keptPresentation = WidgetPresentationMapper.buildOverview(
            snapshot = store.snapshot,
            hideAmounts = false,
            currentMonth = dec2026
        )
        assertEquals("+$2,100.00", keptPresentation.monthInText)
        assertEquals("-$1,990.11", keptPresentation.monthOutText)

        // 3) Partial summary for the SAME month: new totalIncome arrives, totalSpending missing -> updates In, keeps saved Out
        val partialRemote = txOnlySnapshot.copy(
            dashboardMonthIncome = 3500.00,
            dashboardMonthSpending = null,
            dashboardMonthSummaryMonth = "2026-12"
        )
        val partialMapped = WidgetSnapshotMapper.fromSnapshot(
            snapshot = partialRemote,
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = Instant.parse("2026-12-20T15:00:00Z").toEpochMilli(),
            today = LocalDate.of(2026, 12, 20),
            currentMonth = dec2026,
            previousSnapshot = store.snapshot
        )
        assertEquals(3500.00, partialMapped.monthIncome!!, 0.001)
        assertEquals(1990.11, partialMapped.monthExpenses!!, 0.001)
        assertEquals("2026-12", partialMapped.monthSummaryMonth)

        // 4) Non-READY previous snapshot (e.g. SESSION_EXPIRED) does not carry forward stale totals
        val expiredPrevious = WidgetSnapshot(
            status = WidgetStatus.SESSION_EXPIRED,
            monthIncome = 2100.00,
            monthExpenses = 1990.11,
            monthSummaryMonth = "2026-12"
        )
        val afterExpiredMapped = WidgetSnapshotMapper.fromSnapshot(
            snapshot = txOnlySnapshot,
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = Instant.parse("2026-12-20T16:00:00Z").toEpochMilli(),
            today = LocalDate.of(2026, 12, 20),
            currentMonth = dec2026,
            previousSnapshot = expiredPrevious
        )
        assertNull(afterExpiredMapped.monthIncome)
        assertNull(afterExpiredMapped.monthExpenses)
        assertNull(afterExpiredMapped.monthSummaryMonth)
    }

    @Test
    fun monthRolloverAndMissingMonthTag_showDashOnWidgetAndHomeUntilNewMonthRefreshSucceeds() = runTest {
        val dec2026 = YearMonth.of(2026, 12)
        val jan2027 = YearMonth.of(2027, 1)
        val jan1 = LocalDate.of(2027, 1, 1)

        val savedDecAppSnapshot = sampleFinTrackSnapshot().copy(
            transactions = sampleFinTrackSnapshot().transactions + listOf(
                Transaction(
                    id = "jan-inc",
                    name = "Jan Bonus",
                    amount = 500.00,
                    type = TransactionType.INCOME,
                    category = "Salary",
                    date = "2027-01-01",
                    isPaid = true
                ),
                Transaction(
                    id = "jan-exp",
                    name = "Jan Coffee",
                    amount = 18.50,
                    type = TransactionType.EXPENSE,
                    category = "Food & Drink",
                    date = "2027-01-01",
                    isPaid = true
                )
            ),
            dashboardMonthIncome = 2100.00,
            dashboardMonthSpending = 1990.11,
            dashboardMonthSummaryMonth = "2026-12"
        )

        val savedDecWidgetSnapshot = WidgetSnapshotMapper.fromSnapshot(
            snapshot = savedDecAppSnapshot,
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = Instant.parse("2026-12-31T23:50:00Z").toEpochMilli(),
            today = LocalDate.of(2026, 12, 31),
            currentMonth = dec2026
        )
        assertEquals("2026-12", savedDecWidgetSnapshot.monthSummaryMonth)

        // 1) Current month (Dec 2026): totals still show on both widget and Home screen
        val decWidgetView = WidgetPresentationMapper.buildOverview(
            snapshot = savedDecWidgetSnapshot,
            hideAmounts = false,
            currentMonth = dec2026
        )
        assertEquals("+$2,100.00", decWidgetView.monthInText)
        assertEquals("-$1,990.11", decWidgetView.monthOutText)

        val decHomeView = com.example.ui.screens.resolveHomeMonthlyCashFlow(
            isSignedIn = true,
            selectedMonth = dec2026,
            currentTorontoMonth = dec2026,
            snapshot = savedDecAppSnapshot,
            localMonthIncome = 9999.00,
            localMonthExpenses = 8888.00
        )
        assertEquals(2100.00, decHomeView.income!!, 0.001)
        assertEquals(1990.11, decHomeView.expenses!!, 0.001)
        assertEquals(109.89, decHomeView.net!!, 0.001)

        // 2) Jan 1 while server is unreachable (cached Dec snapshot still on disk) -> widget & Home show dash
        val janCachedWidgetView = WidgetPresentationMapper.buildOverview(
            snapshot = savedDecWidgetSnapshot,
            hideAmounts = false,
            currentMonth = jan2027
        )
        assertEquals(WidgetPresentationMapper.MISSING_VALUE, janCachedWidgetView.monthInText)
        assertEquals(WidgetPresentationMapper.MISSING_VALUE, janCachedWidgetView.monthOutText)
        // Other widget values (Safe to Spend, Net balance, Checking) stay unchanged
        assertEquals("$1,842.50", janCachedWidgetView.safeToSpendText)
        assertEquals("-$215.60", janCachedWidgetView.netBalanceText)
        assertEquals("$3,410.25", janCachedWidgetView.checkingText)

        // Hide amounts on Jan 1 still masks In and Out
        val janHiddenWidgetView = WidgetPresentationMapper.buildOverview(
            snapshot = savedDecWidgetSnapshot,
            hideAmounts = true,
            currentMonth = jan2027
        )
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, janHiddenWidgetView.monthInText)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, janHiddenWidgetView.monthOutText)

        // Jan 1 refresh succeeds for ledger/balances but server summary is unavailable -> does NOT reuse Dec totals or sum Jan tx
        val store = FakeWidgetStorage(initialSnapshot = savedDecWidgetSnapshot)
        val janMissingSummaryRemote = savedDecAppSnapshot.copy(
            dashboardMonthIncome = null,
            dashboardMonthSpending = null,
            dashboardMonthSummaryMonth = null
        )
        val janMissingCoordinator = WidgetRefreshCoordinator(
            currentSessionToken = { "session-token-1" },
            fetchRemoteSnapshot = { Result.success(janMissingSummaryRemote) },
            fetchServerForecast = { Result.success(sampleServerForecast()) },
            widgetStore = store,
            onWidgetsUpdated = {},
            onCancelScheduledWork = {},
            todayProvider = { jan1 }
        )
        assertEquals(WidgetRefreshOutcome.UPDATED, janMissingCoordinator.refresh())
        assertNull(store.snapshot.monthIncome)
        assertNull(store.snapshot.monthExpenses)
        assertNull(store.snapshot.monthSummaryMonth)
        val janAfterMissingView = WidgetPresentationMapper.buildOverview(
            snapshot = store.snapshot,
            hideAmounts = false,
            currentMonth = jan2027
        )
        assertEquals(WidgetPresentationMapper.MISSING_VALUE, janAfterMissingView.monthInText)
        assertEquals(WidgetPresentationMapper.MISSING_VALUE, janAfterMissingView.monthOutText)

        // Home screen on Jan 1 with December's saved totals -> shows dash for Income, Expenses, and Net (never sums Jan tx)
        val janHomeView = com.example.ui.screens.resolveHomeMonthlyCashFlow(
            isSignedIn = true,
            selectedMonth = jan2027,
            currentTorontoMonth = jan2027,
            snapshot = savedDecAppSnapshot,
            localMonthIncome = 500.00,
            localMonthExpenses = 18.50
        )
        assertNull(janHomeView.income)
        assertNull(janHomeView.expenses)
        assertNull(janHomeView.net)

        // Past-month Home screen (viewing Dec 2026 while today is Jan 2027) remains unchanged
        val pastMonthHomeView = com.example.ui.screens.resolveHomeMonthlyCashFlow(
            isSignedIn = true,
            selectedMonth = dec2026,
            currentTorontoMonth = jan2027,
            snapshot = savedDecAppSnapshot,
            localMonthIncome = 4200.00,
            localMonthExpenses = 680.49
        )
        assertEquals(4200.00, pastMonthHomeView.income!!, 0.001)
        assertEquals(680.49, pastMonthHomeView.expenses!!, 0.001)
        assertEquals(3519.51, pastMonthHomeView.net!!, 0.001)

        // 3) Old saved data without a month tag -> counts as not matching and shows dash on both widget and Home
        val legacyWidgetNoMonth = savedDecWidgetSnapshot.copy(monthSummaryMonth = null)
        val legacyWidgetView = WidgetPresentationMapper.buildOverview(
            snapshot = legacyWidgetNoMonth,
            hideAmounts = false,
            currentMonth = dec2026
        )
        assertEquals(WidgetPresentationMapper.MISSING_VALUE, legacyWidgetView.monthInText)
        assertEquals(WidgetPresentationMapper.MISSING_VALUE, legacyWidgetView.monthOutText)

        val legacyMapped = WidgetSnapshotMapper.fromSnapshot(
            snapshot = savedDecAppSnapshot.copy(dashboardMonthSummaryMonth = null),
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = Instant.parse("2026-12-20T14:30:00Z").toEpochMilli(),
            today = LocalDate.of(2026, 12, 20),
            currentMonth = dec2026,
            previousSnapshot = legacyWidgetNoMonth
        )
        assertNull(legacyMapped.monthIncome)
        assertNull(legacyMapped.monthExpenses)
        assertNull(legacyMapped.monthSummaryMonth)

        val legacyHomeView = com.example.ui.screens.resolveHomeMonthlyCashFlow(
            isSignedIn = true,
            selectedMonth = dec2026,
            currentTorontoMonth = dec2026,
            snapshot = savedDecAppSnapshot.copy(dashboardMonthSummaryMonth = null),
            localMonthIncome = 4200.00,
            localMonthExpenses = 680.49
        )
        assertNull(legacyHomeView.income)
        assertNull(legacyHomeView.expenses)
        assertNull(legacyHomeView.net)

        // 4) Successful refresh in Jan 2027 -> shows the new January totals on widget and Home screen
        val janFreshAppSnapshot = savedDecAppSnapshot.copy(
            dashboardMonthIncome = 1750.00,
            dashboardMonthSpending = 310.25,
            dashboardMonthSummaryMonth = "2027-01"
        )
        val janFreshCoordinator = WidgetRefreshCoordinator(
            currentSessionToken = { "session-token-1" },
            fetchRemoteSnapshot = { Result.success(janFreshAppSnapshot) },
            fetchServerForecast = { Result.success(sampleServerForecast()) },
            widgetStore = store,
            onWidgetsUpdated = {},
            onCancelScheduledWork = {},
            todayProvider = { jan1 }
        )
        assertEquals(WidgetRefreshOutcome.UPDATED, janFreshCoordinator.refresh())
        assertEquals(1750.00, store.snapshot.monthIncome!!, 0.001)
        assertEquals(310.25, store.snapshot.monthExpenses!!, 0.001)
        assertEquals("2027-01", store.snapshot.monthSummaryMonth)

        val janFreshWidgetView = WidgetPresentationMapper.buildOverview(
            snapshot = store.snapshot,
            hideAmounts = false,
            currentMonth = jan2027
        )
        assertEquals("+$1,750.00", janFreshWidgetView.monthInText)
        assertEquals("-$310.25", janFreshWidgetView.monthOutText)

        val janFreshHomeView = com.example.ui.screens.resolveHomeMonthlyCashFlow(
            isSignedIn = true,
            selectedMonth = jan2027,
            currentTorontoMonth = jan2027,
            snapshot = janFreshAppSnapshot,
            localMonthIncome = 500.00,
            localMonthExpenses = 18.50
        )
        assertEquals(1750.00, janFreshHomeView.income!!, 0.001)
        assertEquals(310.25, janFreshHomeView.expenses!!, 0.001)
        assertEquals(1439.75, janFreshHomeView.net!!, 0.001)
    }
}
