package com.example.widget

import android.content.Context
import android.util.Base64
import com.example.data.model.CreditCard
import com.example.data.model.Debt
import com.example.data.model.FinTrackSettings
import com.example.data.model.FinTrackSnapshot
import com.example.data.model.Recurrence
import com.example.data.model.SavingsGoal
import com.example.data.model.SinkingFundInfo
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
        initialHidden: Boolean = false,
        initialOverviewPreferences: WidgetOverviewPreferences = WidgetOverviewPreferences()
    ) : WidgetSnapshotStorage {
        private val _snapshotFlow = MutableStateFlow(initialSnapshot)
        override val snapshotFlow: StateFlow<WidgetSnapshot> = _snapshotFlow.asStateFlow()

        private val _hideAmountsFlow = MutableStateFlow(initialHidden)
        override val hideAmountsFlow: StateFlow<Boolean> = _hideAmountsFlow.asStateFlow()

        private val _overviewPreferencesFlow = MutableStateFlow(initialOverviewPreferences.normalized())
        override val overviewPreferencesFlow: StateFlow<WidgetOverviewPreferences> = _overviewPreferencesFlow.asStateFlow()

        var snapshot: WidgetSnapshot
            get() = _snapshotFlow.value
            set(value) { _snapshotFlow.value = value }
        var hideAmounts: Boolean
            get() = _hideAmountsFlow.value
            set(value) { _hideAmountsFlow.value = value }
        var overviewPreferences: WidgetOverviewPreferences
            get() = _overviewPreferencesFlow.value
            set(value) { _overviewPreferencesFlow.value = value.normalized() }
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
        override fun readOverviewPreferences(): WidgetOverviewPreferences = _overviewPreferencesFlow.value
        override fun saveOverviewPreferences(preferences: WidgetOverviewPreferences): Boolean {
            _overviewPreferencesFlow.value = preferences.normalized()
            return true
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

        // Overview widget caps bills at 2 (next 2 due by default)
        assertEquals(2, mapped.upcomingBills.size)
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

        // First active debt in list order is captured automatically
        assertEquals("Auto Loan", mapped.featuredDebt?.name)
        assertEquals(4500.00, mapped.featuredDebt?.balanceLeft!!, 0.001)
        assertEquals(0.55f, mapped.featuredDebt?.progressFraction!!, 0.001f)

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

        // Case A: Dec 31 bill is unpaid -> saves next 2 bills: Dec 31 Phone and Jan 1 Rent in date order
        val mappedWithToday = WidgetSnapshotMapper.fromSnapshot(
            snapshot = snapshot,
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = 1_767_200_000_000L,
            today = lastDay
        )
        assertEquals(2, mappedWithToday.upcomingBills.size)
        assertEquals("Phone", mappedWithToday.upcomingBills[0].name)
        assertEquals("2026-12-31", mappedWithToday.upcomingBills[0].date)
        assertEquals("Rent", mappedWithToday.upcomingBills[1].name)
        assertEquals("2027-01-01", mappedWithToday.upcomingBills[1].date)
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

        // Drop order as height shrinks (with rounded tiles for Hero, Net/Checking, In/Out, Bills):
        // 2 bills -> 1 bill -> NO_BILLS -> NO_IN_OUT -> NET_BALANCE_ONLY -> HERO_ONLY
        val reqNoBills1x = OverviewWidgetLayoutSpec.requiredHeightDp(OverviewWidgetTier.NO_BILLS, 1.0f, billCount = 0)
        val reqNoInOut1x = OverviewWidgetLayoutSpec.requiredHeightDp(OverviewWidgetTier.NO_IN_OUT, 1.0f, billCount = 0)
        val noBills = OverviewWidgetTier.resolve(heightDp = reqNoBills1x + 1f, fontScale = 1.0f, billCount = 2)
        assertEquals(OverviewWidgetTier.NO_BILLS, noBills)
        assertFalse(noBills.showBills)
        assertTrue(noBills.showInOut && noBills.showAccountFigures && noBills.showNetBalance)

        val noInOut = OverviewWidgetTier.resolve(heightDp = reqNoInOut1x + 1f, fontScale = 1.0f, billCount = 2)
        assertEquals(OverviewWidgetTier.NO_IN_OUT, noInOut)
        assertFalse(noInOut.showBills || noInOut.showInOut)
        assertTrue(noInOut.showAccountFigures && noInOut.showNetBalance)

        // 4x2 fits BOTH Safe to Spend and Net balance at 1.0x (even at 110dp minResizeHeight) AND 1.3x (~130dp)
        val compact4x2At1x = OverviewWidgetTier.resolve(heightDp = 110f, fontScale = 1.0f)
        assertEquals(OverviewWidgetTier.NET_BALANCE_ONLY, compact4x2At1x)
        assertTrue(compact4x2At1x.showNetBalance)
        assertFalse(compact4x2At1x.showAccountFigures)

        val compact4x2At1_3x = OverviewWidgetTier.resolve(heightDp = 132f, fontScale = 1.3f)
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
        val longParts = WidgetPresentationMapper.splitCurrency(longAmount)
        val tileSp = WidgetTextSizing.fitSplitCurrencySp(
            parts = longParts,
            availableWidthDp = tileTextWidth,
            maxSp = OverviewWidgetLayoutSpec.METRIC_VALUE_MAX_SP,
            minSp = OverviewWidgetLayoutSpec.METRIC_VALUE_MIN_SP,
            fontScale = 1.3f
        )
        val estSplitWidth = (longParts.major.length + longParts.minor.length * 0.68f) *
            tileSp * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * 1.3f
        assertTrue(estSplitWidth <= tileTextWidth + 0.5f)

        // Compact 4x4 (300x315dp) fits 2 bills inside tiles and drops Goal/Debt cleanly per drop order
        val resolved4x4Compact = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 300f,
            heightDp = 315f,
            fontScale = 1.0f,
            availableBills = 2,
            hasDebt = true,
            hasGoal = true
        )
        assertEquals(OverviewWidgetTier.FULL, resolved4x4Compact.tier)
        assertEquals(2, resolved4x4Compact.visibleBillCount)
        assertTrue(resolved4x4Compact.estimatedContentHeightDp <= 315f)
        assertTrue(315f - resolved4x4Compact.estimatedContentHeightDp <= 6f)

        val resolvedNoBills = OverviewWidgetLayoutSpec.resolveLayout(300f, reqNoBills1x + 1f, 1.0f, availableBills = 2)
        assertEquals(OverviewWidgetTier.NO_BILLS, resolvedNoBills.tier)
        assertEquals(1.0f, resolvedNoBills.scale, 0.001f)
        assertEquals(0, resolvedNoBills.visibleBillCount)
        assertFalse(resolvedNoBills.showDebt)
        assertFalse(resolvedNoBills.showGoal)

        val resolved4x2 = OverviewWidgetLayoutSpec.resolveLayout(300f, 110f, 1.0f, availableBills = 2)
        assertEquals(OverviewWidgetTier.NET_BALANCE_ONLY, resolved4x2.tier)
        assertEquals(1.0f, resolved4x2.scale, 0.001f)
    }

    @Test
    fun tallOverview430x495_scalesUpTo1_5xEnlargesSafeToSpendMostShowsTrackersAndSpreadsRemainder() {
        // 430dp wide x 495dp tall at 1.0x font scale with 2 bills + side-by-side Debt & Savings goal tiles
        val tall1x = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 430f,
            heightDp = 495f,
            fontScale = 1.0f,
            availableBills = 5,
            hasDebt = true,
            hasGoal = true
        )
        assertEquals(OverviewWidgetTier.FULL, tall1x.tier)
        assertTrue("Expected scale >= 1.25x at 430x495 (${tall1x.scale})", tall1x.scale >= 1.25f)
        assertEquals(2, tall1x.visibleBillCount)
        assertTrue(tall1x.showDebt)
        assertTrue(tall1x.showGoal)
        assertTrue("Debt & Goal tiles should sit side-by-side at 430dp wide", tall1x.trackersSideBySide)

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
        assertTrue("Tracker label should be >= 12sp (${tall1x.trackerLabelSp})", tall1x.trackerLabelSp >= 12f)

        // Padding and gaps scaled up meaningfully above compact defaults
        assertTrue(tall1x.outerTopPadDp > OverviewWidgetLayoutSpec.OUTER_TOP_PAD_DP)
        assertTrue(tall1x.sectionGapDp > OverviewWidgetLayoutSpec.SECTION_GAP_DP)
        assertTrue(tall1x.tileVPadDp > OverviewWidgetLayoutSpec.METRIC_TILE_VPAD_DP)
        assertTrue(tall1x.billRowHeightDp >= OverviewWidgetLayoutSpec.BILL_ROW_TOUCH_TARGET_DP)

        // Remainder spread into tiles: fills height without overflow and leaves no empty bottom gap
        assertTrue(
            "Estimated height ${tall1x.estimatedContentHeightDp}dp must fit inside 495dp",
            tall1x.estimatedContentHeightDp <= 495f
        )
        assertTrue(
            "Bottom gap ${495f - tall1x.estimatedContentHeightDp}dp must be small (<= 6dp)",
            495f - tall1x.estimatedContentHeightDp <= 6f
        )

        // Even taller widget (~600dp) reaches full 1.5x scale, caps bills at 2, and leaves no bottom gap
        val extraTall = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 430f,
            heightDp = 600f,
            fontScale = 1.0f,
            availableBills = 5,
            hasDebt = true,
            hasGoal = true
        )
        assertEquals(1.5f, extraTall.scale, 0.01f)
        assertEquals(2, extraTall.visibleBillCount)
        assertTrue(extraTall.showDebt && extraTall.showGoal)
        assertTrue(extraTall.estimatedContentHeightDp <= 600f)
        assertTrue(600f - extraTall.estimatedContentHeightDp <= 6f)

        // 430x495 at 1.3x font scale also fits cleanly with zero clipping and no large bottom gap
        val tall1_3x = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 430f,
            heightDp = 495f,
            fontScale = 1.3f,
            availableBills = 5,
            hasDebt = true,
            hasGoal = true
        )
        assertEquals(OverviewWidgetTier.FULL, tall1_3x.tier)
        assertEquals(2, tall1_3x.visibleBillCount)
        assertTrue(tall1_3x.showDebt && tall1_3x.showGoal)
        assertTrue(tall1_3x.estimatedContentHeightDp <= 495f)
        assertTrue(495f - tall1_3x.estimatedContentHeightDp <= 6f)

        // Narrow 360dp phone (~300dp widget) stretched tall to 495dp at 1.3x font scale never cuts off amounts
        val narrowTall1_3x = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 300f,
            heightDp = 495f,
            fontScale = 1.3f,
            availableBills = 2,
            hasDebt = true,
            hasGoal = true
        )
        assertEquals(OverviewWidgetTier.FULL, narrowTall1_3x.tier)
        assertFalse("Trackers should stack on narrow 300dp width", narrowTall1_3x.trackersSideBySide)
        assertTrue(narrowTall1_3x.estimatedContentHeightDp <= 495f)
        assertTrue(495f - narrowTall1_3x.estimatedContentHeightDp <= 6f)
        val innerWidth = 300f - 2f * narrowTall1_3x.outerHorizontalPadDp
        val tileTextWidth = ((innerWidth - narrowTall1_3x.tileRowGapDp) / 2f) -
            (2f * narrowTall1_3x.tileHPadDp)
        val longAmount = "-$12,345.67"
        val longParts = WidgetPresentationMapper.splitCurrency(longAmount)
        val fittedTileSp = WidgetTextSizing.fitSplitCurrencySp(
            parts = longParts,
            availableWidthDp = tileTextWidth,
            maxSp = narrowTall1_3x.metricValueMaxSp,
            minSp = OverviewWidgetLayoutSpec.METRIC_VALUE_MIN_SP,
            fontScale = 1.3f
        )
        val estWidth = (longParts.major.length + longParts.minor.length * 0.68f) *
            fittedTileSp * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * 1.3f
        assertTrue(estWidth <= tileTextWidth + 0.5f)
    }

    @Test
    fun snapshotCapsAtTwoBills_andHideAmountsMasksBillsDebtAndGoalAmountsAndProgressBars() {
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
                debts = listOf(
                    Debt(
                        id = "debt-1",
                        name = "Car Loan",
                        totalAmount = 12000.0,
                        totalRemaining = 4250.50,
                        monthlyPayment = 350.0,
                        isActive = true
                    )
                ),
                savingsGoals = listOf(
                    SavingsGoal(
                        id = "goal-1",
                        name = "Emergency Fund",
                        targetAmount = 1000.0,
                        currentAmount = 420.0
                    )
                ),
                settings = FinTrackSettings(checkingBalance = 2500.0),
                dashboardNetBalance = 420.0,
                hasDashboardChecking = true
            ),
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = 1_767_200_000_000L,
            today = LocalDate.of(2026, 12, 31)
        )

        // Snapshot caps at 2 bills in date order
        assertEquals(2, mapped.upcomingBills.size)
        assertEquals(listOf("Bill 1", "Bill 2"), mapped.upcomingBills.map { it.name })

        // Hide amounts masks every bill, debt amount & bar, and goal amount & bar while keeping names visible
        val hidden = WidgetPresentationMapper.buildOverview(mapped, hideAmounts = true)
        assertEquals(2, hidden.bills.size)
        assertEquals("$1,842.50", hidden.safeToSpendText)
        assertEquals("$420.00", hidden.netBalanceText)
        hidden.bills.forEachIndexed { index, bill ->
            val rawAmt = mapped.upcomingBills[index].amount!!
            assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, bill.amountText)
            assertTrue(bill.contentDescription.contains("hidden", ignoreCase = true))
            assertFalse(bill.contentDescription.contains(rawAmt.toInt().toString()))
        }

        val debtPres = hidden.debt!!
        assertEquals("Car Loan", debtPres.name)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, debtPres.amountText)
        assertFalse(debtPres.showProgressBar)
        assertNull(debtPres.progressPercentText)
        assertTrue(debtPres.contentDescription.contains("Car Loan"))
        assertTrue(debtPres.contentDescription.contains("hidden", ignoreCase = true))
        assertFalse(debtPres.contentDescription.contains("4,250"))
        assertFalse(debtPres.contentDescription.contains("65"))

        val goalPres = hidden.goal!!
        assertEquals("Emergency Fund", goalPres.name)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, goalPres.amountText)
        assertFalse(goalPres.showProgressBar)
        assertNull(goalPres.progressPercentText)
        assertTrue(goalPres.contentDescription.contains("Emergency Fund"))
        assertTrue(goalPres.contentDescription.contains("hidden", ignoreCase = true))
        assertFalse(goalPres.contentDescription.contains("420"))
        assertFalse(goalPres.contentDescription.contains("1,000"))
        assertFalse(goalPres.contentDescription.contains("42"))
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
        assertEquals("NET BALANCE", medium.netBalanceLabelText)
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
        // Upcoming unpaid bills list takes the next 2 unpaid future bills
        assertEquals(2, mapped.upcomingBills.size)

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

    @Test
    fun safeToSpendTone_isRedBelowZeroAmberAtZeroGreenAboveZeroOnBothWidgets() {
        val base = WidgetSnapshot(
            status = WidgetStatus.READY,
            nextPayday = "2026-12-24",
            netBalance = 120.0,
            monthSummaryMonth = "2026-12"
        )

        // Below $0 -> NEGATIVE (red)
        val negSnap = base.copy(safeToSpend = -45.25, safeToSpendIsLow = true)
        assertEquals(
            SafeToSpendTone.NEGATIVE,
            WidgetPresentationMapper.buildOverview(negSnap, hideAmounts = false).safeToSpendTone
        )
        assertEquals(
            SafeToSpendTone.NEGATIVE,
            WidgetPresentationMapper.buildSafeToSpend(negSnap).safeToSpendTone
        )

        // Exactly $0 (including -0.0 and tiny rounding dust) -> ZERO (amber)
        for (zeroVal in listOf(0.0, -0.0, 0.002, -0.002)) {
            val zeroSnap = base.copy(safeToSpend = zeroVal, safeToSpendIsLow = true)
            assertEquals(
                "Expected ZERO for $zeroVal on Overview",
                SafeToSpendTone.ZERO,
                WidgetPresentationMapper.buildOverview(zeroSnap, hideAmounts = false).safeToSpendTone
            )
            assertEquals(
                "Expected ZERO for $zeroVal on Safe to Spend",
                SafeToSpendTone.ZERO,
                WidgetPresentationMapper.buildSafeToSpend(zeroSnap).safeToSpendTone
            )
        }

        // Above $0 -> POSITIVE (green), even when forecast.isLow is true
        val posLowSnap = base.copy(safeToSpend = 25.00, safeToSpendIsLow = true)
        assertEquals(
            SafeToSpendTone.POSITIVE,
            WidgetPresentationMapper.buildOverview(posLowSnap, hideAmounts = false).safeToSpendTone
        )
        assertEquals(
            SafeToSpendTone.POSITIVE,
            WidgetPresentationMapper.buildSafeToSpend(posLowSnap).safeToSpendTone
        )

        val posSnap = base.copy(safeToSpend = 1842.50, safeToSpendIsLow = false)
        assertEquals(
            SafeToSpendTone.POSITIVE,
            WidgetPresentationMapper.buildOverview(posSnap, hideAmounts = false).safeToSpendTone
        )
        assertEquals(
            SafeToSpendTone.POSITIVE,
            WidgetPresentationMapper.buildSafeToSpend(posSnap).safeToSpendTone
        )

        // Missing -> UNAVAILABLE (neutral)
        val missingSnap = base.copy(safeToSpend = null)
        assertEquals(
            SafeToSpendTone.UNAVAILABLE,
            WidgetPresentationMapper.buildOverview(missingSnap, hideAmounts = false).safeToSpendTone
        )
        assertEquals(
            SafeToSpendTone.UNAVAILABLE,
            WidgetPresentationMapper.buildSafeToSpend(missingSnap).safeToSpendTone
        )
    }

    @Test
    fun billDueText_formatsRelativeDaysAndUpdatesWhenDrawnTheDayAfterRefresh() {
        val drawDay = LocalDate.of(2026, 12, 20)
        assertEquals("Today", WidgetPresentationMapper.formatBillDueLabel("2026-12-20", drawDay))
        assertEquals("Tomorrow", WidgetPresentationMapper.formatBillDueLabel("2026-12-21", drawDay))
        assertEquals("In 3 days", WidgetPresentationMapper.formatBillDueLabel("2026-12-23", drawDay))
        assertEquals("In 6 days", WidgetPresentationMapper.formatBillDueLabel("2026-12-26", drawDay))
        assertEquals("Dec 27", WidgetPresentationMapper.formatBillDueLabel("2026-12-27", drawDay))

        // Snapshot refreshed on Dec 20, then drawn on Dec 21 without another refresh
        val refreshedOnDec20 = WidgetSnapshot(
            status = WidgetStatus.READY,
            safeToSpend = 500.0,
            monthSummaryMonth = "2026-12",
            upcomingBills = listOf(
                WidgetBillItem(id = "b1", name = "Internet", date = "2026-12-21", amount = 89.99, accountName = "Checking"),
                WidgetBillItem(id = "b3", name = "Rent", date = "2026-12-27", amount = 1800.00, accountName = "Visa")
            ),
            updatedAtEpochMillis = Instant.parse("2026-12-20T14:30:00Z").toEpochMilli()
        )

        val drawnDec20 = WidgetPresentationMapper.buildOverview(
            snapshot = refreshedOnDec20,
            hideAmounts = false,
            currentMonth = YearMonth.of(2026, 12),
            today = LocalDate.of(2026, 12, 20)
        )
        assertEquals("Tomorrow", drawnDec20.bills[0].dateLabel)
        assertEquals("Tomorrow · Checking", drawnDec20.bills[0].subtitle)
        assertEquals("Dec 27", drawnDec20.bills[1].dateLabel)
        assertEquals("Dec 27 · Visa", drawnDec20.bills[1].subtitle)

        // Same un-refreshed snapshot drawn the next day (Dec 21) -> relative labels advance cleanly!
        val drawnDec21 = WidgetPresentationMapper.buildOverview(
            snapshot = refreshedOnDec20,
            hideAmounts = false,
            currentMonth = YearMonth.of(2026, 12),
            today = LocalDate.of(2026, 12, 21)
        )
        assertEquals("Today", drawnDec21.bills[0].dateLabel)
        assertEquals("Today · Checking", drawnDec21.bills[0].subtitle)
        assertEquals("In 6 days", drawnDec21.bills[1].dateLabel)
        assertEquals("In 6 days · Visa", drawnDec21.bills[1].subtitle)
    }

    @Test
    fun billRow_showsOptionalPayingAccountAndHideAmountsKeepsSubtitleVisible() {
        val snapshot = WidgetSnapshotMapper.fromSnapshot(
            snapshot = FinTrackSnapshot(
                transactions = listOf(
                    Transaction(
                        id = "bill-acct",
                        name = "Internet",
                        amount = 89.99,
                        type = TransactionType.EXPENSE,
                        category = "Utilities",
                        date = "2026-12-21",
                        accountName = "Checking",
                        isPaid = false
                    ),
                    Transaction(
                        id = "bill-no-acct",
                        name = "Dentist",
                        amount = 215.00,
                        type = TransactionType.EXPENSE,
                        category = "Health",
                        date = "2026-12-23",
                        accountName = "   ",
                        isPaid = false
                    )
                ),
                settings = FinTrackSettings(checkingBalance = 1500.0),
                dashboardNetBalance = 300.0,
                dashboardMonthIncome = 2000.0,
                dashboardMonthSpending = 500.0,
                dashboardMonthSummaryMonth = "2026-12",
                hasDashboardChecking = true
            ),
            serverForecast = sampleServerForecast(),
            updatedAtEpochMillis = Instant.parse("2026-12-20T14:30:00Z").toEpochMilli(),
            today = LocalDate.of(2026, 12, 20)
        )

        assertEquals("Checking", snapshot.upcomingBills[0].accountName)
        assertNull(snapshot.upcomingBills[1].accountName)

        val visible = WidgetPresentationMapper.buildOverview(
            snapshot = snapshot,
            hideAmounts = false,
            currentMonth = YearMonth.of(2026, 12),
            today = LocalDate.of(2026, 12, 20)
        )
        assertEquals("Tomorrow · Checking", visible.bills[0].subtitle)
        assertEquals("In 3 days", visible.bills[1].subtitle)
        assertFalse(visible.bills[1].subtitle.contains("·"))
        assertTrue(visible.bills[0].contentDescription.contains("Checking"))
        assertTrue(visible.bills[0].contentDescription.contains("$89.99"))

        // Hide amounts masks only the amount while keeping bill name, due text, and account visible
        val hidden = WidgetPresentationMapper.buildOverview(
            snapshot = snapshot,
            hideAmounts = true,
            currentMonth = YearMonth.of(2026, 12),
            today = LocalDate.of(2026, 12, 20)
        )
        assertEquals("Internet", hidden.bills[0].name)
        assertEquals("Tomorrow · Checking", hidden.bills[0].subtitle)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hidden.bills[0].amountText)
        assertTrue(hidden.bills[0].contentDescription.contains("Internet"))
        assertTrue(hidden.bills[0].contentDescription.contains("Tomorrow"))
        assertTrue(hidden.bills[0].contentDescription.contains("Checking"))
        assertTrue(hidden.bills[0].contentDescription.contains("hidden"))
        assertFalse(hidden.bills[0].contentDescription.contains("89.99"))

        assertEquals("Dentist", hidden.bills[1].name)
        assertEquals("In 3 days", hidden.bills[1].subtitle)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hidden.bills[1].amountText)
        assertFalse(hidden.bills[1].contentDescription.contains("215"))
    }

    @Test
    fun refreshedLayouts_fit430x495_430x365_200x233_andSmallest2x2WithQuieterHeaderButtons() {
        // Quiet header buttons stay visually small (<= 28dp visual, <= 14dp icon) with >= 40dp tap area
        assertTrue(OverviewWidgetLayoutSpec.HEADER_TOUCH_TARGET_DP >= 40f)
        assertTrue(OverviewWidgetLayoutSpec.HEADER_BUTTON_VISUAL_MIN_DP <= 26f)
        assertTrue(OverviewWidgetLayoutSpec.HEADER_BUTTON_VISUAL_MAX_DP <= 28f)
        assertTrue(OverviewWidgetLayoutSpec.HEADER_ICON_MAX_DP <= 14f)

        // 430x495dp @ 1.0x: fits 2 bills + side-by-side Debt & Savings goal tiles with zero empty bottom gap
        val tall495 = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 430f,
            heightDp = 495f,
            fontScale = 1.0f,
            availableBills = 2,
            hasDebt = true,
            hasGoal = true
        )
        assertEquals(OverviewWidgetTier.FULL, tall495.tier)
        assertTrue(tall495.scale >= 1.25f)
        assertEquals(2, tall495.visibleBillCount)
        assertTrue(tall495.showDebt)
        assertTrue(tall495.showGoal)
        assertTrue(tall495.trackersSideBySide)
        assertTrue(tall495.estimatedContentHeightDp <= 495f)
        assertTrue(495f - tall495.estimatedContentHeightDp <= 6f)

        // 430x365dp @ 1.0x and 1.3x: fits FULL cleanly with zero clipping and zero empty bottom gap
        val mid365At1x = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 430f,
            heightDp = 365f,
            fontScale = 1.0f,
            availableBills = 2,
            hasDebt = true,
            hasGoal = true
        )
        assertEquals(OverviewWidgetTier.FULL, mid365At1x.tier)
        assertEquals(2, mid365At1x.visibleBillCount)
        assertTrue(mid365At1x.estimatedContentHeightDp <= 365f)
        assertTrue(365f - mid365At1x.estimatedContentHeightDp <= 6f)

        val mid365At1_3x = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 430f,
            heightDp = 365f,
            fontScale = 1.3f,
            availableBills = 2,
            hasDebt = true,
            hasGoal = true
        )
        assertEquals(OverviewWidgetTier.FULL, mid365At1_3x.tier)
        assertTrue(mid365At1_3x.visibleBillCount >= 1)
        assertTrue(mid365At1_3x.estimatedContentHeightDp <= 365f)
        assertTrue(365f - mid365At1_3x.estimatedContentHeightDp <= 6f)

        // 200x233dp Safe to Spend @ 1.0x and 1.3x with long negative amounts never clips
        val safe200 = SafeToSpendWidgetLayoutSpec.resolve(
            widthDp = 200f,
            heightDp = 233f,
            fontScale = 1.0f,
            amountLength = "-$12,345.67".length,
            netBalanceLength = "-$12,345.67".length
        )
        assertTrue(safe200.showNetBalance)
        assertTrue(safe200.addButtonHeightDp >= 48f)
        assertTrue(safe200.estimatedContentHeightDp <= 233f)
        assertTrue(safe200.estimatedAmountWidthDp <= safe200.availableTextWidthDp + 0.5f)
        assertTrue(safe200.estimatedNetBalanceRowWidthDp <= safe200.availableTextWidthDp + 0.5f)

        // Smallest 2x2 (110x110dp @ 1.0x and 148x135dp @ 1.3x) stays compact and drops Net balance first
        val smallest1x = SafeToSpendWidgetLayoutSpec.resolve(
            widthDp = 110f,
            heightDp = 110f,
            fontScale = 1.0f,
            amountLength = "-$12,345.67".length,
            netBalanceLength = "-$12,345.67".length
        )
        assertFalse(smallest1x.showNetBalance)
        assertTrue(smallest1x.addButtonHeightDp >= 48f)
        assertTrue(smallest1x.estimatedContentHeightDp <= 110.5f)
        assertTrue(smallest1x.estimatedAmountWidthDp <= smallest1x.availableTextWidthDp + 0.5f)
    }

    // -------------------------------------------------------------------------
    // Version 31 tests: Overview content changes, pickers, fallbacks, drop order
    // -------------------------------------------------------------------------

    @Test
    fun billSelection_automaticPickedRecurringNextOccurrenceAndMissingFallback() {
        val today = LocalDate.of(2026, 12, 20)
        val txRentDec = Transaction(
            id = "rent-dec",
            name = "Rent",
            amount = 1800.0,
            type = TransactionType.EXPENSE,
            category = "Housing",
            date = "2026-12-01",
            isPaid = true,
            recurrence = Recurrence.MONTHLY,
            recurringGroupId = "rg-rent",
            accountName = "Primary Checking"
        )
        val txRentJan = Transaction(
            id = "rent-jan",
            name = "Rent",
            amount = 1800.0,
            type = TransactionType.EXPENSE,
            category = "Housing",
            date = "2027-01-01",
            isPaid = false,
            recurrence = Recurrence.MONTHLY,
            recurringGroupId = "rg-rent",
            accountName = "Primary Checking"
        )
        val txRentFeb = Transaction(
            id = "rent-feb",
            name = "Rent",
            amount = 1800.0,
            type = TransactionType.EXPENSE,
            category = "Housing",
            date = "2027-02-01",
            isPaid = false,
            recurrence = Recurrence.MONTHLY,
            recurringGroupId = "rg-rent",
            accountName = "Primary Checking"
        )
        val txGym = Transaction(
            id = "gym-1",
            name = "Gym",
            amount = 55.0,
            type = TransactionType.EXPENSE,
            category = "Fitness",
            date = "2026-12-22",
            isPaid = false,
            recurrence = Recurrence.MONTHLY,
            recurringGroupId = "rg-gym",
            accountName = "Visa"
        )
        val txPhone = Transaction(
            id = "phone-1",
            name = "Rogers",
            amount = 90.0,
            type = TransactionType.EXPENSE,
            category = "Utilities",
            date = "2026-12-24",
            isPaid = false,
            recurrence = Recurrence.MONTHLY,
            recurringGroupId = "rg-rogers",
            accountName = "Primary Checking"
        )
        val txCarIns = Transaction(
            id = "ins-1",
            name = "Car Insurance",
            amount = 165.0,
            type = TransactionType.EXPENSE,
            category = "Auto",
            date = "2026-12-28",
            isPaid = false,
            recurrence = Recurrence.MONTHLY,
            recurringGroupId = "rg-ins",
            accountName = "Primary Checking"
        )
        val allTxs = listOf(txRentDec, txRentJan, txRentFeb, txGym, txPhone, txCarIns)

        // 1) Automatic -> next 2 due in date order
        val auto = WidgetSelectionEngine.selectBills(allTxs, today, pickedBillKeys = emptyList())
        assertEquals(listOf("Gym", "Rogers"), auto.map { it.name })

        // 2) Pick 2 bills (Rent + Car Insurance) -> shows next due occurrence of Rent (Jan 1, not Feb 1), sorted by date
        val pickedTwo = WidgetSelectionEngine.selectBills(
            allTxs,
            today,
            pickedBillKeys = listOf(
                WidgetSelectionEngine.billSelectionKey(txRentJan),
                WidgetSelectionEngine.billSelectionKey(txCarIns)
            )
        )
        assertEquals(listOf("Car Insurance", "Rent"), pickedTwo.map { it.name })
        assertEquals(listOf("2026-12-28", "2027-01-01"), pickedTwo.map { it.date })
        assertEquals("Primary Checking", pickedTwo[1].accountName)

        // 3) Pick 1 bill (Rent) -> fills second slot with next due bill (Gym), sorted by date
        val pickedOne = WidgetSelectionEngine.selectBills(
            allTxs,
            today,
            pickedBillKeys = listOf(WidgetSelectionEngine.billSelectionKey(txRentJan))
        )
        assertEquals(listOf("Gym", "Rent"), pickedOne.map { it.name })
        assertEquals(listOf("2026-12-22", "2027-01-01"), pickedOne.map { it.date })

        // 4) Picked bill has NO upcoming occurrence -> fills that slot with next due bill instead
        val pickedWithMissing = WidgetSelectionEngine.selectBills(
            allTxs,
            today,
            pickedBillKeys = listOf("group:rg-cancelled", WidgetSelectionEngine.billSelectionKey(txCarIns))
        )
        assertEquals(listOf("Gym", "Car Insurance"), pickedWithMissing.map { it.name })

        // 5) Both picked bills have no upcoming occurrence -> falls back to next 2 due
        val bothMissing = WidgetSelectionEngine.selectBills(
            allTxs,
            today,
            pickedBillKeys = listOf("group:rg-gone-1", "name:gone-2")
        )
        assertEquals(listOf("Gym", "Rogers"), bothMissing.map { it.name })

        // 6) No upcoming bills at all -> empty list
        val none = WidgetSelectionEngine.selectBills(listOf(txRentDec), today, pickedBillKeys = listOf("group:rg-rent"))
        assertTrue(none.isEmpty())
    }

    @Test
    fun debtSelection_respectsListOrderPickedItemPaidOffDeletedAndNoDebts() {
        val paidOffFirst = Debt(
            id = "d0",
            name = "Old Phone",
            totalAmount = 1000.0,
            totalRemaining = 0.0,
            monthlyPayment = 50.0,
            isActive = true
        )
        val firstActive = Debt(
            id = "d1",
            name = "Student Loan",
            totalAmount = 20000.0,
            totalRemaining = 12000.0,
            monthlyPayment = 400.0,
            isActive = true
        )
        val secondActive = Debt(
            id = "d2",
            name = "Car Loan",
            totalAmount = 15000.0,
            totalRemaining = 6000.0,
            monthlyPayment = 320.0,
            isActive = true
        )
        val inactiveDebt = Debt(
            id = "d3",
            name = "Archived Loan",
            totalAmount = 5000.0,
            totalRemaining = 1000.0,
            monthlyPayment = 100.0,
            isActive = false
        )
        val debts = listOf(paidOffFirst, firstActive, secondActive, inactiveDebt)

        // Default (Automatic): first active debt with remaining balance > 0 in list order
        val auto = WidgetSelectionEngine.selectDebt(debts, pickedDebtId = null)!!
        assertEquals("d1", auto.id)
        assertEquals("Student Loan", auto.name)
        assertEquals(12000.0, auto.balanceLeft, 0.001)
        assertEquals(0.4f, auto.progressFraction, 0.001f)

        // Picked active debt: returns Car Loan with 60% paid off
        val picked = WidgetSelectionEngine.selectDebt(debts, pickedDebtId = "d2")!!
        assertEquals("d2", picked.id)
        assertEquals("Car Loan", picked.name)
        assertEquals(6000.0, picked.balanceLeft, 0.001)
        assertEquals(0.6f, picked.progressFraction, 0.001f)

        // Picked debt was paid off (remaining = 0) -> falls back to default (Student Loan)
        val pickedPaidOff = WidgetSelectionEngine.selectDebt(debts, pickedDebtId = "d0")!!
        assertEquals("d1", pickedPaidOff.id)

        // Picked debt was marked inactive -> falls back to default (Student Loan)
        val pickedInactive = WidgetSelectionEngine.selectDebt(debts, pickedDebtId = "d3")!!
        assertEquals("d1", pickedInactive.id)

        // Picked debt was deleted -> falls back to default (Student Loan)
        val pickedDeleted = WidgetSelectionEngine.selectDebt(debts, pickedDebtId = "d-missing")!!
        assertEquals("d1", pickedDeleted.id)

        // No active debts -> returns null (row omitted)
        assertNull(WidgetSelectionEngine.selectDebt(listOf(paidOffFirst, inactiveDebt), pickedDebtId = "d2"))
        assertNull(WidgetSelectionEngine.selectDebt(emptyList(), pickedDebtId = null))
    }

    @Test
    fun savingsGoalSelection_respectsListOrderPickedItemCompletedDeletedAndNoGoals() {
        val completedByAmount = SavingsGoal(
            id = "g0",
            name = "New Laptop",
            targetAmount = 1500.0,
            currentAmount = 1500.0
        )
        val completedSinkingFund = SavingsGoal(
            id = "g1",
            name = "Car Tires",
            targetAmount = 800.0,
            currentAmount = 600.0,
            sinkingFund = SinkingFundInfo(
                targetAmount = 800.0,
                done = true
            )
        )
        val firstActive = SavingsGoal(
            id = "g2",
            name = "Emergency Fund",
            targetAmount = 1000.0,
            currentAmount = 420.0
        )
        val secondActive = SavingsGoal(
            id = "g3",
            name = "Japan Trip",
            targetAmount = 5000.0,
            currentAmount = 1250.50
        )
        val goals = listOf(completedByAmount, completedSinkingFund, firstActive, secondActive)

        // Default (Automatic): first uncompleted goal in Savings list order
        val auto = WidgetSelectionEngine.selectGoal(goals, pickedGoalId = null)!!
        assertEquals("g2", auto.id)
        assertEquals("Emergency Fund", auto.name)
        assertEquals(420.0, auto.currentAmount, 0.001)
        assertEquals(1000.0, auto.targetAmount, 0.001)
        assertEquals(0.42f, auto.progressFraction, 0.001f)
        assertEquals("$420 / $1,000", WidgetSelectionEngine.formatGoalProgressAmount(auto.currentAmount, auto.targetAmount))

        // Picked uncompleted goal: returns Japan Trip
        val picked = WidgetSelectionEngine.selectGoal(goals, pickedGoalId = "g3")!!
        assertEquals("g3", picked.id)
        assertEquals("Japan Trip", picked.name)
        assertEquals("$1,250.50 / $5,000", WidgetSelectionEngine.formatGoalProgressAmount(picked.currentAmount, picked.targetAmount))

        // Picked goal completed via currentAmount >= target -> falls back to default (Emergency Fund)
        val pickedCompletedAmount = WidgetSelectionEngine.selectGoal(goals, pickedGoalId = "g0")!!
        assertEquals("g2", pickedCompletedAmount.id)

        // Picked goal completed via sinkingFund.done == true -> falls back to default (Emergency Fund)
        val pickedCompletedFund = WidgetSelectionEngine.selectGoal(goals, pickedGoalId = "g1")!!
        assertEquals("g2", pickedCompletedFund.id)

        // Picked goal deleted -> falls back to default (Emergency Fund)
        val pickedDeleted = WidgetSelectionEngine.selectGoal(goals, pickedGoalId = "g-deleted")!!
        assertEquals("g2", pickedDeleted.id)

        // No active goals -> returns null (row omitted)
        assertNull(WidgetSelectionEngine.selectGoal(listOf(completedByAmount, completedSinkingFund), pickedGoalId = "g2"))
        assertNull(WidgetSelectionEngine.selectGoal(emptyList(), pickedGoalId = null))
    }

    @Test
    fun overviewDropOrder_dropsGoalThenDebtThenSecondBillThenFirstBillAndNeverClipsLongAmounts() {
        val fs = 1.0f
        val reqFull = OverviewWidgetLayoutSpec.requiredHeightDp(
            OverviewWidgetTier.FULL, fs, billCount = 2, showDebt = true, showGoal = true
        )
        val reqNoGoal = OverviewWidgetLayoutSpec.requiredHeightDp(
            OverviewWidgetTier.FULL, fs, billCount = 2, showDebt = true, showGoal = false
        )
        val reqNoTrackers = OverviewWidgetLayoutSpec.requiredHeightDp(
            OverviewWidgetTier.FULL, fs, billCount = 2, showDebt = false, showGoal = false
        )
        val reqOneBill = OverviewWidgetLayoutSpec.requiredHeightDp(
            OverviewWidgetTier.FULL, fs, billCount = 1, showDebt = false, showGoal = false
        )
        val reqNoBills = OverviewWidgetLayoutSpec.requiredHeightDp(OverviewWidgetTier.NO_BILLS, fs, billCount = 0)
        val reqNoInOut = OverviewWidgetLayoutSpec.requiredHeightDp(OverviewWidgetTier.NO_IN_OUT, fs, billCount = 0)
        val reqNetOnly = OverviewWidgetLayoutSpec.requiredHeightDp(OverviewWidgetTier.NET_BALANCE_ONLY, fs, billCount = 0)

        // Strict descending order of height thresholds
        assertTrue(reqFull > reqNoGoal)
        assertTrue(reqNoGoal > reqNoTrackers)
        assertTrue(reqNoTrackers > reqOneBill)
        assertTrue(reqOneBill > reqNoBills)
        assertTrue(reqNoBills > reqNoInOut)
        assertTrue(reqNoInOut > reqNetOnly)

        // Step 1: Full fits 2 bills + Debt + Goal
        val sFull = OverviewWidgetLayoutSpec.resolveLayout(300f, reqFull + 1f, fs, availableBills = 2, hasDebt = true, hasGoal = true)
        assertEquals(OverviewWidgetTier.FULL, sFull.tier)
        assertEquals(2, sFull.visibleBillCount)
        assertTrue(sFull.showDebt && sFull.showGoal)

        // Step 2: Just below full -> drops Savings goal FIRST
        val sDropGoal = OverviewWidgetLayoutSpec.resolveLayout(300f, reqFull - 1f, fs, availableBills = 2, hasDebt = true, hasGoal = true)
        assertEquals(OverviewWidgetTier.FULL, sDropGoal.tier)
        assertEquals(2, sDropGoal.visibleBillCount)
        assertTrue(sDropGoal.showDebt)
        assertFalse(sDropGoal.showGoal)

        // Step 3: Below Debt -> drops Debt SECOND
        val sDropDebt = OverviewWidgetLayoutSpec.resolveLayout(300f, reqNoGoal - 1f, fs, availableBills = 2, hasDebt = true, hasGoal = true)
        assertEquals(OverviewWidgetTier.FULL, sDropDebt.tier)
        assertEquals(2, sDropDebt.visibleBillCount)
        assertFalse(sDropDebt.showDebt)
        assertFalse(sDropDebt.showGoal)

        // Step 4: Below 2 bills -> drops SECOND bill THIRD (keeps 1 bill)
        val sDropSecondBill = OverviewWidgetLayoutSpec.resolveLayout(300f, reqNoTrackers - 1f, fs, availableBills = 2, hasDebt = true, hasGoal = true)
        assertEquals(OverviewWidgetTier.FULL, sDropSecondBill.tier)
        assertEquals(1, sDropSecondBill.visibleBillCount)
        assertFalse(sDropSecondBill.showDebt || sDropSecondBill.showGoal)

        // Step 5: Below 1 bill -> NO_BILLS
        val sNoBills = OverviewWidgetLayoutSpec.resolveLayout(300f, reqOneBill - 1f, fs, availableBills = 2, hasDebt = true, hasGoal = true)
        assertEquals(OverviewWidgetTier.NO_BILLS, sNoBills.tier)
        assertEquals(0, sNoBills.visibleBillCount)

        // Step 6: Below NO_BILLS -> NO_IN_OUT (single Net balance / Checking row still visible)
        val sNoInOut = OverviewWidgetLayoutSpec.resolveLayout(300f, reqNoBills - 1f, fs, availableBills = 2, hasDebt = true, hasGoal = true)
        assertEquals(OverviewWidgetTier.NO_IN_OUT, sNoInOut.tier)
        assertTrue(sNoInOut.tier.showAccountFigures && sNoInOut.tier.showNetBalance)

        // Step 7: Below NO_IN_OUT -> NET_BALANCE_ONLY
        val sNetOnly = OverviewWidgetLayoutSpec.resolveLayout(300f, reqNoInOut - 1f, fs, availableBills = 2, hasDebt = true, hasGoal = true)
        assertEquals(OverviewWidgetTier.NET_BALANCE_ONLY, sNetOnly.tier)
        assertTrue(sNetOnly.tier.showNetBalance)
        assertFalse(sNetOnly.tier.showAccountFigures)

        // Step 8: Below NET_BALANCE_ONLY -> HERO_ONLY
        val sHeroOnly = OverviewWidgetLayoutSpec.resolveLayout(300f, reqNetOnly - 1f, fs, availableBills = 2, hasDebt = true, hasGoal = true)
        assertEquals(OverviewWidgetTier.HERO_ONLY, sHeroOnly.tier)

        // Long goal amount ("$12,345 / $50,000") never clips at 360dp phone width (~300dp widget) and 1.3x font scale
        val narrow1_3x = OverviewWidgetLayoutSpec.resolveLayout(300f, 380f, 1.3f, availableBills = 2, hasDebt = true, hasGoal = true)
        val innerWidth = 300f - 2f * narrow1_3x.outerHorizontalPadDp
        val goalValueWidth = (innerWidth * 0.56f).coerceAtLeast(110f)
        val longGoalAmount = "$12,345 / $50,000"
        val fittedGoalSp = WidgetTextSizing.fitMonospaceSp(
            textLength = longGoalAmount.length,
            availableWidthDp = goalValueWidth,
            maxSp = narrow1_3x.trackerValueMaxSp,
            minSp = OverviewWidgetLayoutSpec.TRACKER_VALUE_MIN_SP,
            fontScale = 1.3f
        )
        assertTrue(
            WidgetTextSizing.estimatedMonospaceWidthDp(longGoalAmount.length, fittedGoalSp, 1.3f) <= goalValueWidth + 0.5f
        )
    }

    @Test
    fun widgetOverviewPreferences_persistLocallyInStoreAndAreUsedByReadOnlyRefresh() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val prefsName = "test_widget_overview_prefs_${System.nanoTime()}"
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val crypto = ReversingTestCrypto()

        val store1 = WidgetSnapshotStore(prefs, crypto)
        assertEquals(WidgetOverviewPreferences(), store1.readOverviewPreferences())

        val chosen = WidgetOverviewPreferences(
            pickedBillKeys = listOf("group:rg-rent", "group:rg-gym", "group:rg-third-ignored"),
            pickedDebtId = "d2",
            pickedGoalId = "g3"
        )
        store1.saveOverviewPreferences(chosen)
        // Normalized to max 2 bills
        assertEquals(listOf("group:rg-rent", "group:rg-gym"), store1.readOverviewPreferences().pickedBillKeys)
        assertEquals("d2", store1.readOverviewPreferences().pickedDebtId)
        assertEquals("g3", store1.readOverviewPreferences().pickedGoalId)
        assertEquals(store1.readOverviewPreferences(), store1.overviewPreferencesFlow.value)

        // Fresh store instance reading the same local SharedPreferences restores identical choices
        val store2 = WidgetSnapshotStore(prefs, crypto)
        assertEquals(listOf("group:rg-rent", "group:rg-gym"), store2.readOverviewPreferences().pickedBillKeys)
        assertEquals("d2", store2.readOverviewPreferences().pickedDebtId)
        assertEquals("g3", store2.readOverviewPreferences().pickedGoalId)

        // Settings summary labels default to Automatic when missing/empty and show names when matched
        val snap = sampleFinTrackSnapshot().copy(
            debts = listOf(
                Debt(id = "d1", name = "Student Loan", totalAmount = 5000.0, totalRemaining = 2000.0, monthlyPayment = 150.0, isActive = true),
                Debt(id = "d2", name = "Car Loan", totalAmount = 10000.0, totalRemaining = 4000.0, monthlyPayment = 250.0, isActive = true)
            ),
            savingsGoals = listOf(
                SavingsGoal(id = "g3", name = "Vacation", targetAmount = 3000.0, currentAmount = 900.0)
            )
        )
        val billOpts = WidgetSelectionEngine.availableBillOptions(
            snapshot = snap,
            today = LocalDate.of(2026, 12, 20),
            pickedBillKeys = listOf("group:rg-internet")
        )
        assertEquals("Automatic", WidgetSelectionEngine.billsSummaryLabel(WidgetOverviewPreferences(), billOpts))
        assertEquals("Internet", WidgetSelectionEngine.billsSummaryLabel(WidgetOverviewPreferences(pickedBillKeys = listOf("group:rg-internet")), billOpts))
        assertEquals("Car Loan", WidgetSelectionEngine.debtSummaryLabel(store2.readOverviewPreferences(), WidgetSelectionEngine.availableDebtOptions(snap)))
        assertEquals("Vacation", WidgetSelectionEngine.goalSummaryLabel(store2.readOverviewPreferences(), WidgetSelectionEngine.availableGoalOptions(snap)))
        assertEquals("Automatic", WidgetSelectionEngine.debtSummaryLabel(WidgetOverviewPreferences(pickedDebtId = "deleted"), WidgetSelectionEngine.availableDebtOptions(snap)))
    }

    // -------------------------------------------------------------------------
    // Version 32 tests: Dark tile style, "left" debt label, paid/saved captions,
    // split currency parts, hidden amounts, and zero bottom gap across all tiers
    // -------------------------------------------------------------------------

    @Test
    fun v32_debtLeftLabelAndPaidSavedPercentCaptions_andHideAmountsHidesBarAndCaption() {
        val snapshot = WidgetSnapshot(
            status = WidgetStatus.READY,
            safeToSpend = 1842.50,
            nextPayday = "2026-12-24",
            netBalance = -215.60,
            checkingBalance = 3410.25,
            monthIncome = 4200.00,
            monthExpenses = 1990.11,
            monthSummaryMonth = "2026-12",
            featuredDebt = WidgetDebtItem(
                id = "d-auto",
                name = "Auto Loan",
                balanceLeft = 1699.35,
                totalAmount = 3468.06,
                progressFraction = 0.51f
            ),
            featuredGoal = WidgetGoalItem(
                id = "g-trip",
                name = "Japan Trip",
                currentAmount = 0.0,
                targetAmount = 5000.0,
                progressFraction = 0f
            ),
            updatedAtEpochMillis = Instant.parse("2026-12-20T14:30:00Z").toEpochMilli()
        )

        val visible = WidgetPresentationMapper.buildOverview(
            snapshot = snapshot,
            hideAmounts = false,
            currentMonth = YearMonth.of(2026, 12)
        )
        val debt = visible.debt!!
        assertEquals("$1,699.35 left", debt.amountText)
        assertEquals("51% PAID", debt.progressPercentText)
        assertTrue(debt.showProgressBar)
        assertTrue(debt.contentDescription.contains("$1,699.35 left"))
        assertTrue(debt.contentDescription.contains("51 percent paid off"))

        val goal = visible.goal!!
        assertEquals("$0 / $5,000", goal.amountText)
        assertEquals("0% SAVED", goal.progressPercentText)
        assertTrue(goal.showProgressBar)
        assertTrue(goal.contentDescription.contains("0 percent saved"))

        // Non-zero goal progress rounds cleanly (e.g. 0.42f -> "42% SAVED")
        val partialGoalVisible = WidgetPresentationMapper.buildOverview(
            snapshot = snapshot.copy(
                featuredGoal = WidgetGoalItem(
                    id = "g-emerg",
                    name = "Emergency",
                    currentAmount = 420.0,
                    targetAmount = 1000.0,
                    progressFraction = 0.42f
                )
            ),
            hideAmounts = false,
            currentMonth = YearMonth.of(2026, 12)
        )
        assertEquals("42% SAVED", partialGoalVisible.goal!!.progressPercentText)

        // Hide amounts masks debt & goal text and hides BOTH progress bar AND percentage caption
        val hidden = WidgetPresentationMapper.buildOverview(
            snapshot = snapshot,
            hideAmounts = true,
            currentMonth = YearMonth.of(2026, 12)
        )
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hidden.debt!!.amountText)
        assertFalse(hidden.debt!!.showProgressBar)
        assertNull(hidden.debt!!.progressPercentText)
        assertFalse(hidden.debt!!.contentDescription.contains("1,699"))
        assertFalse(hidden.debt!!.contentDescription.contains("51"))

        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hidden.goal!!.amountText)
        assertFalse(hidden.goal!!.showProgressBar)
        assertNull(hidden.goal!!.progressPercentText)
        assertFalse(hidden.goal!!.contentDescription.contains("5,000"))
    }

    @Test
    fun v32_splitCurrency_splitsDollarsAndDimmedCentsOrSuffixesCleanly() {
        assertEquals(SplitCurrencyParts("$1,699", ".35"), WidgetPresentationMapper.splitCurrency("$1,699.35"))
        assertEquals(SplitCurrencyParts("-$215", ".60"), WidgetPresentationMapper.splitCurrency("-$215.60"))
        assertEquals(SplitCurrencyParts("+$4,200", ".00"), WidgetPresentationMapper.splitCurrency("+$4,200.00"))
        assertEquals(SplitCurrencyParts("$1,699", ".35 left"), WidgetPresentationMapper.splitCurrency("$1,699.35 left"))
        assertEquals(SplitCurrencyParts("$420", " / $1,000"), WidgetPresentationMapper.splitCurrency("$420 / $1,000"))
        assertEquals(SplitCurrencyParts("$1,250", ".50 / $5,000"), WidgetPresentationMapper.splitCurrency("$1,250.50 / $5,000"))
        assertEquals(SplitCurrencyParts("••••", ""), WidgetPresentationMapper.splitCurrency("••••"))
        assertEquals(SplitCurrencyParts("—", ""), WidgetPresentationMapper.splitCurrency("—"))
    }

    @Test
    fun v32_overviewDistributesSpareHeightAcrossAllTiersWithZeroEmptyBottomGap() {
        val sizes = listOf(
            // (widthDp, heightDp, fontScale, expectedTier)
            Triple(430f, 540f, 1.0f) to OverviewWidgetTier.FULL,
            Triple(430f, 495f, 1.0f) to OverviewWidgetTier.FULL,
            Triple(430f, 395f, 1.0f) to OverviewWidgetTier.FULL,
            Triple(300f, 340f, 1.0f) to OverviewWidgetTier.FULL,
            Triple(300f, 225f, 1.0f) to OverviewWidgetTier.NO_BILLS,
            Triple(300f, 170f, 1.0f) to OverviewWidgetTier.NO_IN_OUT,
            Triple(300f, 132f, 1.0f) to OverviewWidgetTier.NET_BALANCE_ONLY,
            Triple(300f, 110f, 1.0f) to OverviewWidgetTier.NET_BALANCE_ONLY
        )
        for ((dims, expectedTier) in sizes) {
            val (w, h, fs) = dims
            val layout = OverviewWidgetLayoutSpec.resolveLayout(
                widthDp = w,
                heightDp = h,
                fontScale = fs,
                availableBills = 2,
                hasDebt = true,
                hasGoal = true
            )
            assertEquals("Expected $expectedTier for ${w}x${h}@${fs}x", expectedTier, layout.tier)
            assertTrue(
                "Estimated height ${layout.estimatedContentHeightDp}dp must not exceed ${h}dp",
                layout.estimatedContentHeightDp <= h + 0.5f
            )
            val gap = h - layout.estimatedContentHeightDp
            assertTrue(
                "Empty bottom gap ${gap}dp at ${w}x${h}@${fs}x ($expectedTier) must be <= 6dp",
                gap <= 6f
            )
        }

        // Wide widget shows Debt & Goal side-by-side; narrow widget stacks them
        val wideLayout = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 430f,
            heightDp = 495f,
            fontScale = 1.0f,
            availableBills = 2,
            hasDebt = true,
            hasGoal = true
        )
        assertTrue(wideLayout.showDebt && wideLayout.showGoal)
        assertTrue(wideLayout.trackersSideBySide)
        assertEquals(OverviewWidgetLayoutSpec.TILE_CORNER_RADIUS_DP, wideLayout.tileCornerRadiusDp, 0.01f)
        assertTrue(wideLayout.trackerBarHeightDp >= 6f)

        val narrowLayout = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 300f,
            heightDp = 495f,
            fontScale = 1.0f,
            availableBills = 2,
            hasDebt = true,
            hasGoal = true
        )
        assertTrue(narrowLayout.showDebt && narrowLayout.showGoal)
        assertFalse(narrowLayout.trackersSideBySide)

        // Long debt "left" amount never clips at 360dp phone width (~300dp widget) and 1.3x font scale
        val longDebtText = "$12,345.67 left"
        val debtParts = WidgetPresentationMapper.splitCurrency(longDebtText)
        val tileInnerWidth = 300f - 2f * narrowLayout.outerHorizontalPadDp - 2f * narrowLayout.tileHPadDp
        val debtAvail = (tileInnerWidth * 0.56f).coerceAtLeast(80f)
        val fittedDebtSp = WidgetTextSizing.fitSplitCurrencySp(
            parts = debtParts,
            availableWidthDp = debtAvail,
            maxSp = narrowLayout.trackerValueMaxSp,
            minSp = OverviewWidgetLayoutSpec.TRACKER_VALUE_MIN_SP,
            fontScale = 1.3f
        )
        val estDebtWidth = (debtParts.major.length + debtParts.minor.length * 0.68f) *
            fittedDebtSp * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * 1.3f
        assertTrue(estDebtWidth <= debtAvail + 0.5f)
    }

    // -------------------------------------------------------------------------
    // Version 33 tests: Enlarged Overview hero Safe to Spend sizing, no-clipping
    // across 360dp+ widths and 1.3x font scale, and single-card Safe to Spend
    // -------------------------------------------------------------------------

    @Test
    fun v33_overviewHeroAmountIsLargestAcrossSizesAndNeverClipsAt360dpOr1_3x() {
        // 1) Compact 4x4 (300x315dp @ 1.0x): Hero Safe to Spend is >= 2x larger than every other amount
        val compact4x4 = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 300f,
            heightDp = 315f,
            fontScale = 1.0f,
            availableBills = 2,
            hasDebt = true,
            hasGoal = true
        )
        assertEquals(OverviewWidgetTier.FULL, compact4x4.tier)
        assertTrue("Hero (${compact4x4.heroAmountMaxSp}sp) must be >= 24sp at 4x4", compact4x4.heroAmountMaxSp >= 24f)
        assertTrue(compact4x4.heroAmountMaxSp >= compact4x4.metricValueMaxSp * 2.0f)
        assertTrue(compact4x4.heroAmountMaxSp >= compact4x4.inOutValueMaxSp * 2.0f)
        assertTrue(compact4x4.heroAmountMaxSp >= compact4x4.billAmountMaxSp * 2.0f)
        assertTrue(compact4x4.heroAmountMaxSp >= compact4x4.trackerValueMaxSp * 2.0f)
        assertTrue(compact4x4.estimatedContentHeightDp <= 315f)

        // 2) Tall 430x495dp @ 1.0x: Hero grows to ~40sp+ (~2.8x+ larger than metric tiles)
        val tall495 = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 430f,
            heightDp = 495f,
            fontScale = 1.0f,
            availableBills = 2,
            hasDebt = true,
            hasGoal = true
        )
        assertEquals(OverviewWidgetTier.FULL, tall495.tier)
        assertTrue("Hero (${tall495.heroAmountMaxSp}sp) should reach >= 38sp at 430x495", tall495.heroAmountMaxSp >= 38f)
        assertTrue(tall495.heroAmountMaxSp >= tall495.metricValueMaxSp * 2.5f)
        assertTrue(tall495.heroAmountMaxSp >= tall495.inOutValueMaxSp * 2.5f)
        assertTrue(tall495.heroAmountMaxSp >= tall495.billAmountMaxSp * 2.5f)
        assertTrue(tall495.estimatedContentHeightDp <= 495f)
        assertTrue(495f - tall495.estimatedContentHeightDp <= 6f)

        // 3) Non-FULL sizes with spare height (e.g. 300x140dp NET_BALANCE_ONLY, 300x230dp NO_BILLS) grow Hero too
        val netOnlyWithSlack = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 300f,
            heightDp = 140f,
            fontScale = 1.0f,
            availableBills = 2
        )
        assertEquals(OverviewWidgetTier.NET_BALANCE_ONLY, netOnlyWithSlack.tier)
        assertTrue(
            "Hero (${netOnlyWithSlack.heroAmountMaxSp}sp) should grow into spare height at 300x140",
            netOnlyWithSlack.heroAmountMaxSp > OverviewWidgetLayoutSpec.HERO_AMOUNT_COMPACT_MAX_SP + 8f
        )
        assertTrue(netOnlyWithSlack.estimatedContentHeightDp <= 140f)

        val noBillsWithSlack = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 300f,
            heightDp = 230f,
            fontScale = 1.0f,
            availableBills = 2
        )
        assertEquals(OverviewWidgetTier.NO_BILLS, noBillsWithSlack.tier)
        assertTrue(
            "Hero (${noBillsWithSlack.heroAmountMaxSp}sp) should grow into spare height at 300x230",
            noBillsWithSlack.heroAmountMaxSp > OverviewWidgetLayoutSpec.HERO_AMOUNT_MAX_SP + 6f
        )
        assertTrue(noBillsWithSlack.estimatedContentHeightDp <= 230f)

        // 4) No horizontal or vertical clipping across 360dp+ phone widths, 1.0x/1.3x font scales, and long amounts
        val testConfigs = listOf(
            Triple(300f, 110f, 1.0f),
            Triple(300f, 132f, 1.3f),
            Triple(300f, 315f, 1.0f),
            Triple(300f, 495f, 1.3f),
            Triple(360f, 495f, 1.3f),
            Triple(430f, 395f, 1.0f),
            Triple(430f, 495f, 1.0f),
            Triple(430f, 495f, 1.3f),
            Triple(430f, 600f, 1.0f)
        )
        val longAmounts = listOf("$1,842.50", "-$12,345.67", "-$123,456.78")
        for ((w, h, fs) in testConfigs) {
            val layout = OverviewWidgetLayoutSpec.resolveLayout(
                widthDp = w,
                heightDp = h,
                fontScale = fs,
                availableBills = 2,
                hasDebt = true,
                hasGoal = true
            )
            assertTrue("Height ${layout.estimatedContentHeightDp}dp must fit ${h}dp for ${w}x${h}@${fs}x",
                layout.estimatedContentHeightDp <= h + 0.5f)
            val innerW = (w - 2f * layout.outerHorizontalPadDp).coerceAtLeast(180f)
            val heroTextW = (innerW - 2f * layout.tileHPadDp).coerceAtLeast(120f)
            for (amt in longAmounts) {
                val parts = WidgetPresentationMapper.splitCurrency(amt)
                val fittedSp = WidgetTextSizing.fitSplitCurrencySp(
                    parts = parts,
                    availableWidthDp = heroTextW,
                    maxSp = layout.heroAmountMaxSp,
                    minSp = OverviewWidgetLayoutSpec.HERO_AMOUNT_MIN_SP,
                    fontScale = fs,
                    minorScale = OverviewWidgetLayoutSpec.HERO_MINOR_SCALE
                )
                assertTrue(fittedSp <= layout.heroAmountMaxSp + 0.01f)
                val estWidth = (parts.major.length + parts.minor.length * OverviewWidgetLayoutSpec.HERO_MINOR_SCALE) *
                    fittedSp * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * fs
                assertTrue(
                    "Amount '$amt' width ${estWidth}dp exceeded ${heroTextW}dp at ${w}x${h}@${fs}x",
                    estWidth <= heroTextW + 0.5f
                )
            }
        }
    }

    @Test
    fun v33_safeToSpendSingleCard_hasNoInnerTilePaddingAndFitsEverySizeWithoutClipping() {
        val sizes = listOf(
            Triple(110f, 110f, 1.0f),
            Triple(148f, 135f, 1.3f),
            Triple(148f, 233f, 1.3f),
            Triple(200f, 233f, 1.0f),
            Triple(200f, 233f, 1.3f)
        )
        for ((w, h, fs) in sizes) {
            val metrics = SafeToSpendWidgetLayoutSpec.resolve(
                widthDp = w,
                heightDp = h,
                fontScale = fs,
                amountLength = "-$12,345.67".length,
                netBalanceLength = "-$12,345.67".length
            )
            // Single card: no nested inner tile padding
            assertEquals(0f, metrics.tileHorizontalPaddingDp, 0.001f)
            assertEquals(0f, metrics.tileVerticalPaddingDp, 0.001f)
            assertTrue(metrics.horizontalPaddingDp >= SafeToSpendWidgetLayoutSpec.HORIZONTAL_PAD_MIN_DP)
            assertTrue(metrics.addButtonHeightDp >= 48f)
            assertTrue(metrics.estimatedContentHeightDp <= h + 0.5f)
            assertTrue(metrics.estimatedAmountWidthDp <= metrics.availableTextWidthDp + 0.5f)
            if (metrics.showNetBalance) {
                assertTrue(metrics.estimatedNetBalanceRowWidthDp <= metrics.availableTextWidthDp + 0.5f)
            }
        }
    }

    @Test
    fun v34_paydayPillFormatting_handlesTodayTomorrowNDaysMissingAndDrawTimeAdvancement() {
        val dec21 = LocalDate.of(2025, 12, 21)
        val dec23 = LocalDate.of(2025, 12, 23)
        val dec24 = LocalDate.of(2025, 12, 24)
        val dec25 = LocalDate.of(2025, 12, 25)

        // Today, tomorrow, N days, and missing/invalid/past
        assertEquals("Payday today", WidgetPresentationMapper.formatPaydayPill("2025-12-24", dec24))
        assertEquals("Dec 24", WidgetPresentationMapper.formatPaydayShortDate("2025-12-24", dec24))

        assertEquals("Tomorrow", WidgetPresentationMapper.formatPaydayPill("2025-12-24", dec23))
        assertEquals("Dec 24", WidgetPresentationMapper.formatPaydayShortDate("2025-12-24", dec23))

        assertEquals("3 days to payday", WidgetPresentationMapper.formatPaydayPill("2025-12-24", dec21))
        assertEquals("Dec 24", WidgetPresentationMapper.formatPaydayShortDate("2025-12-24", dec21))

        assertEquals(
            "14 days to payday",
            WidgetPresentationMapper.formatPaydayPill("2026-01-04", dec21)
        )
        assertEquals(
            "Jan 4",
            WidgetPresentationMapper.formatPaydayShortDate("2026-01-04", dec21)
        )

        // Missing, blank, invalid, and already-passed payday omit the pill cleanly
        assertNull(WidgetPresentationMapper.formatPaydayPill(null, dec21))
        assertNull(WidgetPresentationMapper.formatPaydayShortDate(null, dec21))
        assertNull(WidgetPresentationMapper.formatPaydayPill("   ", dec21))
        assertNull(WidgetPresentationMapper.formatPaydayShortDate("   ", dec21))
        assertNull(WidgetPresentationMapper.formatPaydayPill("not-a-date", dec21))
        assertNull(WidgetPresentationMapper.formatPaydayShortDate("not-a-date", dec21))
        assertNull(WidgetPresentationMapper.formatPaydayPill("2025-12-24", dec25))
        assertNull(WidgetPresentationMapper.formatPaydayShortDate("2025-12-24", dec25))

        // Draw-time advancement: same snapshot produces updated countdown as Toronto today moves
        val snapshot = WidgetSnapshot(
            status = WidgetStatus.READY,
            safeToSpend = 842.50,
            nextPayday = "2025-12-24",
            netBalance = 3200.00,
            checkingBalance = 1800.00,
            updatedAtEpochMillis = 1_766_300_000_000L
        )
        val onDec21 = WidgetPresentationMapper.buildOverview(
            snapshot = snapshot,
            hideAmounts = false,
            today = dec21
        )
        assertEquals("3 days to payday", onDec21.paydayPillText)
        assertEquals("Dec 24", onDec21.paydayShortDateText)

        val onDec23 = WidgetPresentationMapper.buildOverview(
            snapshot = snapshot,
            hideAmounts = false,
            today = dec23
        )
        assertEquals("Tomorrow", onDec23.paydayPillText)
        assertEquals("Dec 24", onDec23.paydayShortDateText)

        val onDec24 = WidgetPresentationMapper.buildOverview(
            snapshot = snapshot,
            hideAmounts = false,
            today = dec24
        )
        assertEquals("Payday today", onDec24.paydayPillText)
        assertEquals("Dec 24", onDec24.paydayShortDateText)

        // Pill remains visible when Hide amounts is enabled
        val hiddenOnDec21 = WidgetPresentationMapper.buildOverview(
            snapshot = snapshot,
            hideAmounts = true,
            today = dec21
        )
        assertEquals("3 days to payday", hiddenOnDec21.paydayPillText)
        assertEquals("Dec 24", hiddenOnDec21.paydayShortDateText)
    }

    @Test
    fun v34_heroPaydayPillLayout_fitsStandardWidthsAndDropsBeforeClippingNarrowHero() {
        // 1) Normal/wide widths show the pill cleanly alongside Safe to Spend with zero clipping
        val wideConfigs = listOf(
            Triple(300f, 315f, 1.0f),
            Triple(360f, 495f, 1.0f),
            Triple(430f, 495f, 1.0f),
            Triple(430f, 495f, 1.3f)
        )
        for ((w, h, fs) in wideConfigs) {
            val layout = OverviewWidgetLayoutSpec.resolveLayout(
                widthDp = w,
                heightDp = h,
                fontScale = fs,
                availableBills = 2,
                hasDebt = true,
                hasGoal = true
            )
            val innerW = (w - 2f * layout.outerHorizontalPadDp).coerceAtLeast(180f)
            val heroTextW = (innerW - 2f * layout.tileHPadDp).coerceAtLeast(120f)
            val result = OverviewWidgetLayoutSpec.resolveHeroPaydayAndAmount(
                safeToSpendText = "$1,842.50",
                paydayPillText = "3 days to payday",
                heroTextWidthDp = heroTextW,
                layout = layout,
                fontScale = fs
            )
            assertTrue("Payday pill should show at ${w}x${h}@${fs}x", result.showPaydayPill)
            assertTrue(result.heroAmountSp >= OverviewWidgetLayoutSpec.HERO_AMOUNT_MIN_SP)
            assertTrue(
                "Hero width ${result.estimatedHeroWidthDp}dp must fit ${result.availableHeroWidthDp}dp at ${w}x${h}@${fs}x",
                result.estimatedHeroWidthDp <= result.availableHeroWidthDp + 0.5f
            )
        }

        // 2) Ultra-narrow width with long negative amount & 1.3x font scale drops pill before shrinking below min
        val narrowLayout = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 220f,
            heightDp = 315f,
            fontScale = 1.3f,
            availableBills = 2
        )
        val narrowResult = OverviewWidgetLayoutSpec.resolveHeroPaydayAndAmount(
            safeToSpendText = "-$123,456.78",
            paydayPillText = "14 days to payday",
            heroTextWidthDp = 176f,
            layout = narrowLayout,
            fontScale = 1.3f
        )
        assertFalse(
            "Pill must drop when tile is too narrow for both pill and min-size long amount",
            narrowResult.showPaydayPill
        )
        assertTrue(narrowResult.heroAmountSp >= OverviewWidgetLayoutSpec.HERO_AMOUNT_MIN_SP)
        assertTrue(narrowResult.estimatedHeroWidthDp <= narrowResult.availableHeroWidthDp + 0.5f)

        // 3) Null payday pill never shows pill and gives hero full width
        val missingPill = OverviewWidgetLayoutSpec.resolveHeroPaydayAndAmount(
            safeToSpendText = "$1,842.50",
            paydayPillText = null,
            heroTextWidthDp = 260f,
            layout = narrowLayout,
            fontScale = 1.0f
        )
        assertFalse(missingPill.showPaydayPill)
        assertEquals(260f, missingPill.availableHeroWidthDp, 0.01f)
    }

    @Test
    fun v34_billBadgeLetterAndColor_areDeterministicAndHandleDigitsSymbolsAndBlankNames() {
        // Letter extraction rules
        assertEquals("G", WidgetPresentationMapper.billBadgeLetter("Gym"))
        assertEquals("R", WidgetPresentationMapper.billBadgeLetter("rogers"))
        assertEquals("4", WidgetPresentationMapper.billBadgeLetter("407 ETR"))
        assertEquals("H", WidgetPresentationMapper.billBadgeLetter("@Home Internet"))
        assertEquals("1", WidgetPresentationMapper.billBadgeLetter("#1 Fitness"))
        assertEquals("$", WidgetPresentationMapper.billBadgeLetter("!!!"))
        assertEquals("$", WidgetPresentationMapper.billBadgeLetter("---"))
        assertEquals("$", WidgetPresentationMapper.billBadgeLetter(""))
        assertEquals("$", WidgetPresentationMapper.billBadgeLetter("   "))

        // Deterministic color mapping across repeated calls and case/whitespace variants
        val sampleNames = listOf(
            "Gym",
            "Rogers",
            "407 ETR",
            "@Home Internet",
            "Prime Video",
            "!!!",
            ""
        )
        val allowedTones = setOf(
            WidgetBadgeTone.EMERALD,
            WidgetBadgeTone.SKY,
            WidgetBadgeTone.AMBER,
            WidgetBadgeTone.ROSE
        )
        for (name in sampleNames) {
            val first = WidgetPresentationMapper.billBadgeTone(name)
            val second = WidgetPresentationMapper.billBadgeTone(name)
            val normalizedVariant = WidgetPresentationMapper.billBadgeTone("  ${name.uppercase()}  ")
            assertTrue(first in allowedTones)
            assertEquals("Tone must be deterministic for '$name'", first, second)
            assertEquals(
                "Tone must be case- and whitespace-insensitive for '$name'",
                first,
                normalizedVariant
            )
        }

        // Badge letter & tone stay populated on WidgetBillPresentation even when Hide amounts is on
        val billSnapshot = WidgetSnapshot(
            status = WidgetStatus.READY,
            safeToSpend = 500.0,
            netBalance = 1200.0,
            upcomingBills = listOf(
                WidgetBillItem(
                    id = "b1",
                    name = "407 ETR",
                    amount = 68.40,
                    date = "2025-12-22",
                    isSubscription = false,
                    accountName = "Primary Checking"
                ),
                WidgetBillItem(
                    id = "b2",
                    name = "!!!",
                    amount = 19.99,
                    date = "2025-12-23",
                    isSubscription = true,
                    accountName = "Visa"
                )
            ),
            updatedAtEpochMillis = 1_766_300_000_000L
        )
        val hiddenPresentation = WidgetPresentationMapper.buildOverview(
            snapshot = billSnapshot,
            hideAmounts = true,
            today = LocalDate.of(2025, 12, 21)
        )
        assertEquals(2, hiddenPresentation.bills.size)
        assertEquals("4", hiddenPresentation.bills[0].badgeLetter)
        assertEquals(WidgetPresentationMapper.billBadgeTone("407 ETR"), hiddenPresentation.bills[0].badgeTone)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hiddenPresentation.bills[0].amountText)
        assertEquals("$", hiddenPresentation.bills[1].badgeLetter)
        assertEquals(WidgetPresentationMapper.billBadgeTone("!!!"), hiddenPresentation.bills[1].badgeTone)
        assertEquals(WidgetPresentationMapper.MASKED_AMOUNT, hiddenPresentation.bills[1].amountText)
    }

    @Test
    fun v34_softTileGapsAndBillRowsWithBadges_fitAt360dpWidthAnd1_3xFontScale() {
        // Tightened tile gaps (~4dp)
        assertEquals(4f, OverviewWidgetLayoutSpec.SECTION_GAP_DP, 0.01f)
        assertTrue(OverviewWidgetLayoutSpec.SECTION_GAP_MAX_DP <= 4.51f)

        // 360dp phone (~300dp widget width) at 1.3x font scale: bill row with 26-28dp badge never clips amount
        val layout300At13 = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 300f,
            heightDp = 420f,
            fontScale = 1.3f,
            availableBills = 2,
            hasDebt = true,
            hasGoal = true
        )
        assertEquals(OverviewWidgetTier.FULL, layout300At13.tier)
        assertEquals(2, layout300At13.visibleBillCount)
        assertTrue(layout300At13.billBadgeSizeDp in 26f..28f)
        assertTrue(layout300At13.estimatedContentHeightDp <= 420f + 0.5f)

        val innerW = (300f - 2f * layout300At13.outerHorizontalPadDp).coerceAtLeast(180f)
        val billRowInnerW = (innerW - 2f * layout300At13.billRowHPadDp).coerceAtLeast(120f)
        val badgeBlockDp = layout300At13.billBadgeSizeDp + 8f
        val billAmountAvailW = ((billRowInnerW - badgeBlockDp) * 0.44f).coerceAtLeast(76f)
        val longBillAmount = "$1,234.56"
        val billParts = WidgetPresentationMapper.splitCurrency(longBillAmount)
        val minorScale = 0.72f
        val fittedSp = WidgetTextSizing.fitSplitCurrencySp(
            parts = billParts,
            availableWidthDp = billAmountAvailW,
            maxSp = layout300At13.billAmountMaxSp,
            minSp = OverviewWidgetLayoutSpec.BILL_AMOUNT_MIN_SP,
            fontScale = 1.3f,
            minorScale = minorScale
        )
        val estWidth = (billParts.major.length + billParts.minor.length * minorScale) *
            fittedSp * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * 1.3f
        assertTrue(
            "Bill amount width ${estWidth}dp exceeded available ${billAmountAvailW}dp at 300dp@1.3x",
            estWidth <= billAmountAvailW + 0.5f
        )
    }

    @Test
    fun v35_netBalanceAndCheckingIcons_accountForHeightAndFitAt360dpAnd1_3xWithoutClipping() {
        // 1) metricGridSectionHeightDp accounts for LABEL_ICON_CIRCLE_MIN_DP (14dp) on top of 8.5sp label
        val expectedMetricRow1x = OverviewWidgetLayoutSpec.SECTION_GAP_DP +
            (2f * OverviewWidgetLayoutSpec.METRIC_TILE_VPAD_DP) +
            OverviewWidgetLayoutSpec.LABEL_ICON_CIRCLE_MIN_DP +
            WidgetTextSizing.lineHeightDp(OverviewWidgetLayoutSpec.METRIC_VALUE_MAX_SP, 1.0f)
        assertEquals(
            expectedMetricRow1x,
            OverviewWidgetLayoutSpec.metricGridSectionHeightDp(1.0f),
            0.01f
        )

        // 2) Full 4x4 (300x310 @ 1.0x) and 4x2 (300x110 @ 1.0x) still fit cleanly with the new icons
        val full310 = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 300f,
            heightDp = 310f,
            fontScale = 1.0f,
            availableBills = 2
        )
        assertEquals(OverviewWidgetTier.FULL, full310.tier)
        assertEquals(2, full310.visibleBillCount)
        assertTrue(full310.estimatedContentHeightDp <= 310f)

        val compact110 = OverviewWidgetLayoutSpec.resolveLayout(
            widthDp = 300f,
            heightDp = 110f,
            fontScale = 1.0f,
            availableBills = 2
        )
        assertEquals(OverviewWidgetTier.NET_BALANCE_ONLY, compact110.tier)
        assertTrue(compact110.estimatedContentHeightDp <= 110f)

        // 3) No vertical or horizontal label/amount clipping across 360dp+ phone widths & 1.3x font scale
        val configs = listOf(
            Triple(300f, 110f, 1.0f),
            Triple(300f, 132f, 1.3f),
            Triple(300f, 315f, 1.0f),
            Triple(300f, 420f, 1.3f),
            Triple(300f, 495f, 1.3f),
            Triple(360f, 495f, 1.3f),
            Triple(430f, 495f, 1.0f),
            Triple(430f, 495f, 1.3f)
        )
        for ((w, h, fs) in configs) {
            val layout = OverviewWidgetLayoutSpec.resolveLayout(
                widthDp = w,
                heightDp = h,
                fontScale = fs,
                availableBills = 2,
                hasDebt = true,
                hasGoal = true
            )
            assertTrue(
                "Content height ${layout.estimatedContentHeightDp}dp exceeded ${h}dp at ${w}x${h}@${fs}x",
                layout.estimatedContentHeightDp <= h + 0.5f
            )
            if (layout.tier.showAccountFigures) {
                val innerW = (w - 2f * layout.outerHorizontalPadDp).coerceAtLeast(180f)
                val tileTextW = ((innerW - layout.tileRowGapDp) / 2f) - (2f * layout.tileHPadDp)
                val labelAvailW = (tileTextW - layout.labelIconCircleDp - 4f).coerceAtLeast(56f)
                val fittedLabelSp = (labelAvailW / ("NET BALANCE".length * 0.58f * fs))
                    .coerceIn(OverviewWidgetLayoutSpec.METRIC_LABEL_SP, layout.metricLabelSp)
                val estLabelRowW = layout.labelIconCircleDp + 4f + ("NET BALANCE".length * fittedLabelSp * 0.56f * fs)
                assertTrue(
                    "NET BALANCE label+icon (${estLabelRowW}dp) exceeded tile text width (${tileTextW}dp) at ${w}x${h}@${fs}x",
                    estLabelRowW <= tileTextW + 1.0f
                )
            }
        }

        // 4) Compact Net balance tile shows icon when it fits without shrinking amount, omits it when it would shrink
        val (showNormal, spNormal) = OverviewWidgetLayoutSpec.resolveCompactNetBalanceIconAndAmountSp(
            netBalanceText = "$3,200.00",
            innerWidthDp = 280f,
            fontScale = 1.0f
        )
        assertTrue("Compact Net balance icon should show on standard 4x2 width", showNormal)
        assertEquals(OverviewWidgetLayoutSpec.COMPACT_NET_BAR_SP, spNormal, 0.01f)

        val (showTight, spTight) = OverviewWidgetLayoutSpec.resolveCompactNetBalanceIconAndAmountSp(
            netBalanceText = "-$123,456.78",
            innerWidthDp = 190f,
            fontScale = 1.3f
        )
        assertFalse(
            "Compact Net balance icon must be omitted when adding it would shrink the amount",
            showTight
        )
        assertEquals(OverviewWidgetLayoutSpec.COMPACT_NET_BAR_SP, spTight, 0.01f)
    }
}


