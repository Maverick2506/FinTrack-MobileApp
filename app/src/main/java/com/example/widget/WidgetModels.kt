package com.example.widget

import com.example.data.model.FinTrackSnapshot
import com.example.data.model.Recurrence
import com.example.data.model.TransactionType
import com.example.data.model.isAdjustment
import com.example.domain.CashForecast
import com.example.domain.ForecastEngine
import com.example.domain.FormatUtils
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

@Serializable
enum class WidgetStatus {
    NO_DATA,
    READY,
    SESSION_EXPIRED
}

@Serializable
data class WidgetBillItem(
    val id: String,
    val name: String,
    val date: String,
    val amount: Double? = null,
    val isSubscription: Boolean = false
)

@Serializable
data class WidgetSnapshot(
    val status: WidgetStatus = WidgetStatus.NO_DATA,
    val safeToSpend: Double? = null,
    val safeToSpendIsLow: Boolean = false,
    val nextPayday: String? = null,
    val netBalance: Double? = null,
    val checkingBalance: Double? = null,
    val cardsOwed: Double? = null,
    val debtsOwed: Double? = null,
    val monthIncome: Double? = null,
    val monthExpenses: Double? = null,
    val upcomingBills: List<WidgetBillItem> = emptyList(),
    val updatedAtEpochMillis: Long? = null
)

/**
 * Shared text-sizing math used by both home screen widgets so amounts never truncate
 * or clip at 360dp phone widths or 1.3x font scale.
 */
object WidgetTextSizing {
    // Conservative line-height factor covering Android TextView includeFontPadding.
    const val LINE_HEIGHT_FACTOR = 1.38f
    // Conservative monospace glyph width ratio (Android monospace is ~0.60em).
    const val MONO_CHAR_WIDTH_FACTOR = 0.64f

    fun lineHeightDp(sp: Float, fontScale: Float): Float =
        sp * LINE_HEIGHT_FACTOR * fontScale.coerceAtLeast(1.0f)

    fun fitMonospaceSp(
        textLength: Int,
        availableWidthDp: Float,
        maxSp: Float,
        minSp: Float,
        fontScale: Float
    ): Float {
        val len = textLength.coerceAtLeast(1)
        val scale = fontScale.coerceAtLeast(1.0f)
        val width = availableWidthDp.coerceAtLeast(32f)
        val maxFitSp = width / (len * MONO_CHAR_WIDTH_FACTOR * scale)
        return maxFitSp.coerceIn(minSp, maxSp)
    }

    fun estimatedMonospaceWidthDp(textLength: Int, sp: Float, fontScale: Float): Float =
        textLength.coerceAtLeast(0) * sp * MONO_CHAR_WIDTH_FACTOR * fontScale.coerceAtLeast(1.0f)
}

/**
 * Single source of truth for the FinTrack Overview widget's dimensions so tier
 * breakpoints match the real rendered heights (including header, padding, 48dp touch
 * targets, and font scale).
 */
object OverviewWidgetLayoutSpec {
    const val OUTER_HORIZONTAL_PAD_DP = 10f
    const val OUTER_TOP_PAD_DP = 2f
    const val OUTER_BOTTOM_PAD_FULL_DP = 6f
    const val OUTER_BOTTOM_PAD_COMPACT_DP = 4f

    const val HEADER_TOUCH_TARGET_DP = 48f
    const val HEADER_BUTTON_COUNT = 3 // Add, Hide amounts, Refresh
    const val HEADER_TITLE_SP = 11f
    const val HEADER_UPDATED_SP = 9f

    const val HERO_LABEL_SP = 9f
    const val HERO_AMOUNT_MAX_SP = 18f
    const val HERO_AMOUNT_COMPACT_MAX_SP = 15.5f
    const val HERO_AMOUNT_MIN_SP = 11f

    const val SECTION_GAP_DP = 3f
    const val COMPACT_GAP_DP = 2f

    const val COMPACT_NET_BAR_VPAD_DP = 2f
    const val COMPACT_NET_BAR_HPAD_DP = 8f
    const val COMPACT_NET_BAR_SP = 10.5f

    const val METRIC_TILE_VPAD_DP = 3f
    const val METRIC_TILE_HPAD_DP = 7f
    const val METRIC_TILE_GAP_DP = 6f
    const val METRIC_LABEL_SP = 9f
    const val METRIC_VALUE_MAX_SP = 11f
    const val METRIC_VALUE_MIN_SP = 8.5f

    const val IN_OUT_VPAD_DP = 3f
    const val IN_OUT_HPAD_DP = 7f
    const val IN_OUT_LABEL_SP = 9f
    const val IN_OUT_VALUE_MAX_SP = 10.5f
    const val IN_OUT_VALUE_MIN_SP = 8.5f

    const val BILL_ROW_TOUCH_TARGET_DP = 48f
    const val BILL_ROW_VPAD_DP = 3f
    const val BILL_ROW_HPAD_DP = 8f
    const val BILL_NAME_SP = 10.5f
    const val BILL_DATE_SP = 9f
    const val BILL_AMOUNT_MAX_SP = 10.5f
    const val BILL_AMOUNT_MIN_SP = 8.5f

    const val COMPACT_SAFETY_BUFFER_DP = 1.5f
    const val STANDARD_SAFETY_BUFFER_DP = 4f

    fun headerHeightDp(fontScale: Float): Float {
        val textHeight = WidgetTextSizing.lineHeightDp(HEADER_TITLE_SP, fontScale) +
            WidgetTextSizing.lineHeightDp(HEADER_UPDATED_SP, fontScale)
        return max(HEADER_TOUCH_TARGET_DP, textHeight)
    }

    fun heroHeightDp(fontScale: Float, compact: Boolean): Float {
        val amountSp = if (compact) HERO_AMOUNT_COMPACT_MAX_SP else HERO_AMOUNT_MAX_SP
        return WidgetTextSizing.lineHeightDp(HERO_LABEL_SP, fontScale) +
            WidgetTextSizing.lineHeightDp(amountSp, fontScale)
    }

    fun compactNetBalanceSectionHeightDp(fontScale: Float): Float =
        COMPACT_GAP_DP +
            (2f * COMPACT_NET_BAR_VPAD_DP) +
            WidgetTextSizing.lineHeightDp(COMPACT_NET_BAR_SP, fontScale)

    fun metricGridSectionHeightDp(fontScale: Float): Float {
        val singleRow = (2f * METRIC_TILE_VPAD_DP) +
            WidgetTextSizing.lineHeightDp(METRIC_LABEL_SP, fontScale) +
            WidgetTextSizing.lineHeightDp(METRIC_VALUE_MAX_SP, fontScale)
        return SECTION_GAP_DP + singleRow + SECTION_GAP_DP + singleRow
    }

    fun inOutSectionHeightDp(fontScale: Float): Float =
        SECTION_GAP_DP +
            (2f * IN_OUT_VPAD_DP) +
            WidgetTextSizing.lineHeightDp(IN_OUT_VALUE_MAX_SP, fontScale)

    fun billRowHeightDp(fontScale: Float): Float {
        val textHeight = (2f * BILL_ROW_VPAD_DP) +
            WidgetTextSizing.lineHeightDp(BILL_NAME_SP, fontScale) +
            WidgetTextSizing.lineHeightDp(BILL_DATE_SP, fontScale)
        return max(BILL_ROW_TOUCH_TARGET_DP, textHeight)
    }

    fun billsSectionHeightDp(fontScale: Float, billCount: Int = 2): Float {
        val count = billCount.coerceIn(0, 2)
        if (count == 0) {
            return SECTION_GAP_DP + 10f + WidgetTextSizing.lineHeightDp(BILL_NAME_SP, fontScale)
        }
        val row = billRowHeightDp(fontScale)
        return SECTION_GAP_DP + (count * row) + ((count - 1) * SECTION_GAP_DP)
    }

    fun estimatedContentHeightDp(
        tier: OverviewWidgetTier,
        fontScale: Float = 1.0f,
        billCount: Int = 2
    ): Float {
        val fs = fontScale.coerceAtLeast(1.0f)
        val compact = !tier.showAccountFigures
        val outerVerticalPad = OUTER_TOP_PAD_DP + if (compact) {
            OUTER_BOTTOM_PAD_COMPACT_DP
        } else {
            OUTER_BOTTOM_PAD_FULL_DP
        }
        var total = outerVerticalPad + headerHeightDp(fs) + heroHeightDp(fs, compact)
        if (tier.showNetBalance) {
            total += if (tier.showAccountFigures) {
                metricGridSectionHeightDp(fs)
            } else {
                compactNetBalanceSectionHeightDp(fs)
            }
        }
        if (tier.showInOut) {
            total += inOutSectionHeightDp(fs)
        }
        if (tier.showBills) {
            total += billsSectionHeightDp(fs, billCount)
        }
        return total
    }

    fun requiredHeightDp(
        tier: OverviewWidgetTier,
        fontScale: Float = 1.0f,
        billCount: Int = 2
    ): Float {
        if (tier == OverviewWidgetTier.HERO_ONLY) return 0f
        val buffer = if (tier == OverviewWidgetTier.NET_BALANCE_ONLY) {
            COMPACT_SAFETY_BUFFER_DP
        } else {
            STANDARD_SAFETY_BUFFER_DP
        }
        return estimatedContentHeightDp(tier, fontScale, billCount) + buffer
    }
}

/**
 * Responsive layout tiers for the 4x4 -> 4x2 FinTrack Overview widget.
 * Drop order as height shrinks:
 * 1. Drop bills first (NO_BILLS)
 * 2. Drop this month's in/out row (NO_IN_OUT)
 * 3. Drop Checking/Cards/Debts small figures while keeping Net balance (NET_BALANCE_ONLY)
 * 4. Drop Net balance last (HERO_ONLY)
 */
enum class OverviewWidgetTier(
    val showBills: Boolean,
    val showInOut: Boolean,
    val showAccountFigures: Boolean,
    val showNetBalance: Boolean
) {
    FULL(showBills = true, showInOut = true, showAccountFigures = true, showNetBalance = true),
    NO_BILLS(showBills = false, showInOut = true, showAccountFigures = true, showNetBalance = true),
    NO_IN_OUT(showBills = false, showInOut = false, showAccountFigures = true, showNetBalance = true),
    NET_BALANCE_ONLY(showBills = false, showInOut = false, showAccountFigures = false, showNetBalance = true),
    HERO_ONLY(showBills = false, showInOut = false, showAccountFigures = false, showNetBalance = false);

    companion object {
        fun resolve(
            heightDp: Float,
            fontScale: Float = 1.0f,
            billCount: Int = 2
        ): OverviewWidgetTier {
            val fs = fontScale.coerceAtLeast(1.0f)
            return when {
                heightDp >= OverviewWidgetLayoutSpec.requiredHeightDp(FULL, fs, billCount) -> FULL
                heightDp >= OverviewWidgetLayoutSpec.requiredHeightDp(NO_BILLS, fs, billCount) -> NO_BILLS
                heightDp >= OverviewWidgetLayoutSpec.requiredHeightDp(NO_IN_OUT, fs, billCount) -> NO_IN_OUT
                heightDp >= OverviewWidgetLayoutSpec.requiredHeightDp(NET_BALANCE_ONLY, fs, billCount) -> NET_BALANCE_ONLY
                else -> HERO_ONLY
            }
        }
    }
}

data class SafeToSpendLayoutMetrics(
    val horizontalPaddingDp: Float,
    val verticalPaddingDp: Float,
    val labelSp: Float,
    val amountSp: Float,
    val untilSp: Float,
    val topBottomGapDp: Float,
    val addButtonHeightDp: Float,
    val estimatedContentHeightDp: Float,
    val estimatedAmountWidthDp: Float,
    val availableTextWidthDp: Float
)

/**
 * Single source of truth for the 2x2 Safe to Spend widget so Safe to Spend,
 * "Until <date>", and the 48dp Add button all fit cleanly at 2x2, 360dp phone width,
 * and 1.3x font scale.
 */
object SafeToSpendWidgetLayoutSpec {
    const val HORIZONTAL_PAD_DP = 10f
    const val VERTICAL_PAD_NORMAL_DP = 8f
    const val VERTICAL_PAD_COMPACT_DP = 6f
    const val ADD_BUTTON_HEIGHT_DP = 48f
    const val BUTTON_GAP_NORMAL_DP = 4f
    const val BUTTON_GAP_COMPACT_DP = 2f
    const val AMOUNT_MAX_SP = 18f
    const val AMOUNT_MIN_SP = 10.5f

    fun resolve(
        widthDp: Float,
        heightDp: Float,
        fontScale: Float,
        amountLength: Int
    ): SafeToSpendLayoutMetrics {
        val fs = fontScale.coerceAtLeast(1.0f)
        val availWidth = (widthDp - 2f * HORIZONTAL_PAD_DP).coerceAtLeast(60f)
        val isCompactHeight = heightDp < 130f || (heightDp < 146f && fs > 1.15f)
        val vPad = if (isCompactHeight) VERTICAL_PAD_COMPACT_DP else VERTICAL_PAD_NORMAL_DP
        val gap = if (isCompactHeight) BUTTON_GAP_COMPACT_DP else BUTTON_GAP_NORMAL_DP
        val labelSp = if (isCompactHeight) 9f else 10f
        val untilSp = if (isCompactHeight) 9f else 10f

        val fixedHeight = 2f * vPad + gap + ADD_BUTTON_HEIGHT_DP
        val labelAndUntilHeight = WidgetTextSizing.lineHeightDp(labelSp, fs) +
            WidgetTextSizing.lineHeightDp(untilSp, fs)
        val remainingForAmount = (heightDp - fixedHeight - labelAndUntilHeight).coerceAtLeast(14f)
        val maxHeightSafeSp = (remainingForAmount / (WidgetTextSizing.LINE_HEIGHT_FACTOR * fs))
            .coerceIn(AMOUNT_MIN_SP, AMOUNT_MAX_SP)

        val amountSp = WidgetTextSizing.fitMonospaceSp(
            textLength = amountLength,
            availableWidthDp = availWidth,
            maxSp = maxHeightSafeSp,
            minSp = AMOUNT_MIN_SP,
            fontScale = fs
        )

        val totalHeight = fixedHeight + labelAndUntilHeight + WidgetTextSizing.lineHeightDp(amountSp, fs)
        val amountWidth = WidgetTextSizing.estimatedMonospaceWidthDp(amountLength, amountSp, fs)

        return SafeToSpendLayoutMetrics(
            horizontalPaddingDp = HORIZONTAL_PAD_DP,
            verticalPaddingDp = vPad,
            labelSp = labelSp,
            amountSp = amountSp,
            untilSp = untilSp,
            topBottomGapDp = gap,
            addButtonHeightDp = ADD_BUTTON_HEIGHT_DP,
            estimatedContentHeightDp = totalHeight,
            estimatedAmountWidthDp = amountWidth,
            availableTextWidthDp = availWidth
        )
    }
}

data class WidgetBillPresentation(
    val id: String,
    val name: String,
    val dateLabel: String,
    val amountText: String,
    val isSubscription: Boolean,
    val contentDescription: String
)

data class OverviewWidgetPresentation(
    val status: WidgetStatus,
    val statusMessage: String?,
    val hideAmounts: Boolean,
    val safeToSpendText: String,
    val safeToSpendIsLow: Boolean,
    val safeToSpendContentDescription: String,
    val nextPaydayText: String,
    val netBalanceText: String,
    val netBalanceIsNegative: Boolean,
    val netBalanceContentDescription: String,
    val checkingText: String,
    val checkingContentDescription: String,
    val cardsOwedText: String,
    val cardsOwedContentDescription: String,
    val debtsOwedText: String,
    val debtsOwedContentDescription: String,
    val monthInText: String,
    val monthInContentDescription: String,
    val monthOutText: String,
    val monthOutContentDescription: String,
    val bills: List<WidgetBillPresentation>,
    val updatedText: String,
    val addButtonContentDescription: String,
    val hideToggleContentDescription: String,
    val refreshContentDescription: String
)

data class SafeToSpendWidgetPresentation(
    val status: WidgetStatus,
    val statusMessage: String?,
    val safeToSpendText: String,
    val safeToSpendIsLow: Boolean,
    val untilDateText: String,
    val widgetContentDescription: String,
    val addButtonContentDescription: String
)

object WidgetSnapshotMapper {

    /**
     * Maps the repository's [FinTrackSnapshot] and optional server [CashForecast] to a compact
     * [WidgetSnapshot] using the exact same calculations as the Home (Overview) screen.
     * Upcoming bills scan across month boundaries (today onward) so bills in next month appear
     * even on the last day of the current month.
     */
    fun fromSnapshot(
        snapshot: FinTrackSnapshot,
        serverForecast: CashForecast?,
        updatedAtEpochMillis: Long,
        today: LocalDate = FormatUtils.torontoToday(),
        currentMonth: YearMonth = YearMonth.from(today),
        checkingAvailable: Boolean = snapshot.hasDashboardChecking
    ): WidgetSnapshot {
        val activeTx = snapshot.transactions.filter { it.deletedAt == null }
        val ymPrefix = currentMonth.toString()
        val monthTx = activeTx.filter { it.date.startsWith(ymPrefix) }

        val monthIncome = monthTx
            .filter { it.type == TransactionType.INCOME && !it.isAdjustment() }
            .sumOf { it.amount }
        val monthExpenses = monthTx
            .filter { it.type == TransactionType.EXPENSE && !it.isAdjustment() }
            .sumOf { it.amount }

        val upcomingBills = activeTx
            .asSequence()
            .filter { !it.isPaid && it.type == TransactionType.EXPENSE && !it.isAdjustment() }
            .mapNotNull { tx ->
                val dueDate = FormatUtils.parseDateOrNull(tx.date) ?: return@mapNotNull null
                if (dueDate.isBefore(today)) return@mapNotNull null
                dueDate to tx
            }
            .sortedWith(compareBy<Pair<LocalDate, com.example.data.model.Transaction>> { it.first }.thenBy { it.second.name.lowercase(Locale.US) })
            .take(2)
            .map { (_, tx) ->
                WidgetBillItem(
                    id = tx.id,
                    name = tx.name,
                    date = tx.date,
                    amount = tx.amount,
                    isSubscription = tx.recurrence != Recurrence.NONE || !tx.recurringGroupId.isNullOrBlank()
                )
            }
            .toList()

        val checking = if (checkingAvailable) snapshot.settings.checkingBalance else null
        val cardsOwed = snapshot.creditCards.sumOf { max(0.0, it.currentBalance) }
        val debtsOwed = snapshot.debts
            .filter { it.isActive && it.totalRemaining > 0.0 }
            .sumOf { it.totalRemaining }

        val forecast = serverForecast ?: ForecastEngine.compute(snapshot.settings, activeTx, today = today)

        return WidgetSnapshot(
            status = WidgetStatus.READY,
            safeToSpend = forecast.safeToSpend,
            safeToSpendIsLow = forecast.isLow,
            nextPayday = forecast.nextPayday,
            netBalance = snapshot.dashboardNetBalance,
            checkingBalance = checking,
            cardsOwed = cardsOwed,
            debtsOwed = debtsOwed,
            monthIncome = monthIncome,
            monthExpenses = monthExpenses,
            upcomingBills = upcomingBills,
            updatedAtEpochMillis = updatedAtEpochMillis
        )
    }
}

object WidgetPresentationMapper {

    const val MISSING_VALUE = "—"
    const val MASKED_AMOUNT = "••••"
    const val OPEN_FINTRACK_MESSAGE = "Open FinTrack to load"
    const val SIGN_IN_MESSAGE = "Sign in to update"

    private val UPDATED_TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun formatVisibleAmount(amount: Double?, showCents: Boolean = true): String {
        if (amount == null || !amount.isFinite()) return MISSING_VALUE
        return FormatUtils.formatCurrency(amount, showCents)
    }

    fun formatHideableAmount(
        amount: Double?,
        hideAmounts: Boolean,
        prefix: String = "",
        showCents: Boolean = true
    ): String {
        if (hideAmounts) return MASKED_AMOUNT
        if (amount == null || !amount.isFinite()) return MISSING_VALUE
        return if (prefix.isNotEmpty()) {
            "$prefix${FormatUtils.formatCurrency(abs(amount), showCents)}"
        } else {
            FormatUtils.formatCurrency(amount, showCents)
        }
    }

    fun formatUpdatedLabel(
        updatedAtEpochMillis: Long?,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        if (updatedAtEpochMillis == null || updatedAtEpochMillis <= 0L) return ""
        val formattedTime = Instant.ofEpochMilli(updatedAtEpochMillis)
            .atZone(zoneId)
            .format(UPDATED_TIME_FORMATTER)
        return "Updated $formattedTime"
    }

    fun buildOverview(
        snapshot: WidgetSnapshot,
        hideAmounts: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): OverviewWidgetPresentation {
        val statusMsg = when (snapshot.status) {
            WidgetStatus.NO_DATA -> OPEN_FINTRACK_MESSAGE
            WidgetStatus.SESSION_EXPIRED -> SIGN_IN_MESSAGE
            WidgetStatus.READY -> null
        }

        val safeText = formatVisibleAmount(snapshot.safeToSpend)
        val safeDesc = if (safeText == MISSING_VALUE) {
            "Safe to spend unavailable"
        } else {
            "Safe to spend $safeText"
        }

        val nextPaydayText = snapshot.nextPayday
            ?.takeIf { it.isNotBlank() }
            ?.let { "Next payday ${FormatUtils.formatShortDate(it)}" }
            ?: "Next 60 days"

        val netBalanceText = formatVisibleAmount(snapshot.netBalance)
        val netBalanceIsNegative = snapshot.netBalance != null &&
            snapshot.netBalance.isFinite() &&
            snapshot.netBalance < -0.004
        val netBalanceDesc = if (netBalanceText == MISSING_VALUE) {
            "Net balance unavailable"
        } else {
            "Net balance $netBalanceText"
        }

        val checkingText = formatHideableAmount(snapshot.checkingBalance, hideAmounts)
        val checkingDesc = buildHideableContentDescription("Checking", checkingText, hideAmounts)

        val cardsText = formatHideableAmount(snapshot.cardsOwed, hideAmounts)
        val cardsDesc = buildHideableContentDescription("Cards owed", cardsText, hideAmounts)

        val debtsText = formatHideableAmount(snapshot.debtsOwed, hideAmounts)
        val debtsDesc = buildHideableContentDescription("Debts owed", debtsText, hideAmounts)

        val inText = formatHideableAmount(snapshot.monthIncome, hideAmounts, prefix = "+")
        val inDesc = buildHideableContentDescription("This month money in", inText, hideAmounts)

        val outText = formatHideableAmount(snapshot.monthExpenses, hideAmounts, prefix = "-")
        val outDesc = buildHideableContentDescription("This month money out", outText, hideAmounts)

        val bills = snapshot.upcomingBills.take(2).map { bill ->
            val dateLabel = FormatUtils.formatShortDate(bill.date)
            val amtText = formatHideableAmount(bill.amount, hideAmounts)
            val billDesc = when {
                hideAmounts -> "${bill.name}, due $dateLabel, amount hidden"
                amtText == MISSING_VALUE -> "${bill.name}, due $dateLabel, amount unavailable"
                else -> "${bill.name}, due $dateLabel, $amtText"
            }
            WidgetBillPresentation(
                id = bill.id,
                name = bill.name,
                dateLabel = dateLabel,
                amountText = amtText,
                isSubscription = bill.isSubscription,
                contentDescription = billDesc
            )
        }

        return OverviewWidgetPresentation(
            status = snapshot.status,
            statusMessage = statusMsg,
            hideAmounts = hideAmounts,
            safeToSpendText = safeText,
            safeToSpendIsLow = snapshot.safeToSpendIsLow,
            safeToSpendContentDescription = safeDesc,
            nextPaydayText = nextPaydayText,
            netBalanceText = netBalanceText,
            netBalanceIsNegative = netBalanceIsNegative,
            netBalanceContentDescription = netBalanceDesc,
            checkingText = checkingText,
            checkingContentDescription = checkingDesc,
            cardsOwedText = cardsText,
            cardsOwedContentDescription = cardsDesc,
            debtsOwedText = debtsText,
            debtsOwedContentDescription = debtsDesc,
            monthInText = inText,
            monthInContentDescription = inDesc,
            monthOutText = outText,
            monthOutContentDescription = outDesc,
            bills = bills,
            updatedText = formatUpdatedLabel(snapshot.updatedAtEpochMillis, zoneId),
            addButtonContentDescription = "Open Quick Add in FinTrack",
            hideToggleContentDescription = if (hideAmounts) {
                "Show amounts on widgets"
            } else {
                "Hide amounts on widgets"
            },
            refreshContentDescription = "Refresh FinTrack Overview widget"
        )
    }

    fun buildSafeToSpend(snapshot: WidgetSnapshot): SafeToSpendWidgetPresentation {
        val statusMsg = when (snapshot.status) {
            WidgetStatus.NO_DATA -> OPEN_FINTRACK_MESSAGE
            WidgetStatus.SESSION_EXPIRED -> SIGN_IN_MESSAGE
            WidgetStatus.READY -> null
        }

        val safeText = formatVisibleAmount(snapshot.safeToSpend)
        val untilDateText = snapshot.nextPayday
            ?.takeIf { it.isNotBlank() }
            ?.let { "Until ${FormatUtils.formatShortDate(it)}" }
            ?: "Next 60 days"

        val widgetDesc = when (snapshot.status) {
            WidgetStatus.NO_DATA -> OPEN_FINTRACK_MESSAGE
            WidgetStatus.SESSION_EXPIRED -> SIGN_IN_MESSAGE
            WidgetStatus.READY -> {
                if (safeText == MISSING_VALUE) {
                    "Safe to spend unavailable, $untilDateText. Tap to open FinTrack."
                } else {
                    "Safe to spend $safeText, $untilDateText. Tap to open FinTrack."
                }
            }
        }

        return SafeToSpendWidgetPresentation(
            status = snapshot.status,
            statusMessage = statusMsg,
            safeToSpendText = safeText,
            safeToSpendIsLow = snapshot.safeToSpendIsLow,
            untilDateText = untilDateText,
            widgetContentDescription = widgetDesc,
            addButtonContentDescription = "Open Quick Add in FinTrack"
        )
    }

    private fun buildHideableContentDescription(
        label: String,
        formattedValue: String,
        hideAmounts: Boolean
    ): String = when {
        hideAmounts -> "$label amount hidden"
        formattedValue == MISSING_VALUE -> "$label unavailable"
        else -> "$label $formattedValue"
    }
}
