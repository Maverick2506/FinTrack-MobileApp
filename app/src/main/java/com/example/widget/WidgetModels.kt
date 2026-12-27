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
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

@Serializable
enum class WidgetStatus {
    NO_DATA,
    READY,
    SESSION_EXPIRED
}

enum class SafeToSpendTone {
    NEGATIVE,
    ZERO,
    POSITIVE,
    UNAVAILABLE
}

@Serializable
data class WidgetBillItem(
    val id: String,
    val name: String,
    val date: String,
    val amount: Double? = null,
    val isSubscription: Boolean = false,
    val accountName: String? = null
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
    val monthSummaryMonth: String? = null,
    val upcomingBills: List<WidgetBillItem> = emptyList(),
    val featuredDebt: WidgetDebtItem? = null,
    val featuredGoal: WidgetGoalItem? = null,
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

    fun fitSplitCurrencySp(
        parts: SplitCurrencyParts,
        availableWidthDp: Float,
        maxSp: Float,
        minSp: Float,
        fontScale: Float,
        minorScale: Float = 0.68f
    ): Float {
        val effectiveLen = (parts.major.length + parts.minor.length * minorScale).coerceAtLeast(1f)
        val scale = fontScale.coerceAtLeast(1.0f)
        val width = availableWidthDp.coerceAtLeast(32f)
        val maxFitSp = width / (effectiveLen * MONO_CHAR_WIDTH_FACTOR * scale)
        return maxFitSp.coerceIn(minSp, maxSp)
    }
}

/**
 * Splits a formatted currency string into large bold major dollars and smaller dimmer cents/suffix
 * so Glance widgets can render them with two Text elements inside a Row.
 */
data class SplitCurrencyParts(
    val major: String,
    val minor: String
)

enum class WidgetBadgeTone {
    EMERALD,
    SKY,
    AMBER,
    ROSE
}

data class HeroPaydayLayoutResult(
    val showPaydayPill: Boolean,
    val heroAmountSp: Float,
    val paydayPillSp: Float,
    val availableHeroWidthDp: Float,
    val estimatedHeroWidthDp: Float
)

/**
 * Fully resolved dimensions for rendering [FinTrackOverviewWidget] at any size and font scale.
 * Compact tiers keep the tight 1.0x spec; tall FULL widgets scale up text, padding, and gaps
 * (up to ~1.5x, enlarging Safe to Spend the most and bringing labels to >= 12sp when there is
 * room), and distribute any remaining vertical slack evenly. At smaller sizes rows drop in order:
 * savings goal first, then debt, then the second bill, then the first bill, in/out, checking,
 * and Net balance last.
 */
data class OverviewWidgetResolvedLayout(
    val tier: OverviewWidgetTier,
    val scale: Float,
    val visibleBillCount: Int,
    val showDebt: Boolean,
    val showGoal: Boolean,
    val trackersSideBySide: Boolean,
    val outerHorizontalPadDp: Float,
    val outerTopPadDp: Float,
    val outerBottomPadDp: Float,
    val headerButtonVisualSizeDp: Float,
    val headerIconSizeDp: Float,
    val headerTitleSp: Float,
    val headerUpdatedSp: Float,
    val heroTopGapDp: Float,
    val heroTileVPadDp: Float,
    val heroLabelSp: Float,
    val heroAmountMaxSp: Float,
    val sectionGapDp: Float,
    val tileRowGapDp: Float,
    val tileVPadDp: Float,
    val tileHPadDp: Float,
    val tileCornerRadiusDp: Float,
    val labelIconCircleDp: Float,
    val labelIconSizeDp: Float,
    val billBadgeSizeDp: Float,
    val metricLabelSp: Float,
    val metricValueMaxSp: Float,
    val inOutVPadDp: Float,
    val inOutHPadDp: Float,
    val inOutLabelSp: Float,
    val inOutValueMaxSp: Float,
    val billGapDp: Float,
    val billRowVPadDp: Float,
    val billRowHPadDp: Float,
    val billRowHeightDp: Float,
    val billNameSp: Float,
    val billDateSp: Float,
    val billAmountMaxSp: Float,
    val trackerGapDp: Float,
    val trackerRowVPadDp: Float,
    val trackerLabelSp: Float,
    val trackerNameSp: Float,
    val trackerValueMaxSp: Float,
    val trackerBarGapDp: Float,
    val trackerBarHeightDp: Float,
    val trackerPercentGapDp: Float,
    val trackerPercentSp: Float,
    val estimatedContentHeightDp: Float
)

/**
 * Single source of truth for the FinTrack Overview widget's dimensions so tier
 * breakpoints, dark rounded tiles, side-by-side vs stacked trackers, and spare-height
 * distribution match the real rendered heights across every widget size and font scale.
 */
object OverviewWidgetLayoutSpec {
    const val MAX_STORED_BILLS = WidgetSelectionEngine.MAX_BILLS
    const val DEFAULT_FULL_BILLS = 2
    const val MAX_SCALE = 1.5f
    const val TILE_CORNER_RADIUS_DP = 16f
    const val TRACKERS_SIDE_BY_SIDE_MIN_WIDTH_DP = 340f

    const val OUTER_HORIZONTAL_PAD_DP = 10f
    const val OUTER_HORIZONTAL_PAD_MAX_DP = 12f
    const val OUTER_TOP_PAD_DP = 2f
    const val OUTER_TOP_PAD_MAX_DP = 8f
    const val OUTER_BOTTOM_PAD_FULL_DP = 4f
    const val OUTER_BOTTOM_PAD_MAX_DP = 10f
    const val OUTER_BOTTOM_PAD_COMPACT_DP = 3f

    const val HEADER_TOUCH_TARGET_DP = 48f
    const val HEADER_BUTTON_COUNT = 3 // Add, Hide amounts, Refresh
    const val HEADER_BUTTON_VISUAL_MIN_DP = 24f
    const val HEADER_BUTTON_VISUAL_MAX_DP = 28f
    const val HEADER_ICON_MIN_DP = 12f
    const val HEADER_ICON_MAX_DP = 14f
    const val HEADER_TITLE_SP = 11f
    const val HEADER_TITLE_MAX_SP = 15.5f
    const val HEADER_UPDATED_SP = 9f
    const val HEADER_UPDATED_MAX_SP = 12f

    const val HERO_TOP_GAP_COMPACT_DP = 2f
    const val HERO_TOP_GAP_MAX_DP = 4f
    const val HERO_LABEL_SP = 8.5f
    const val HERO_LABEL_MAX_SP = 12f
    const val HERO_AMOUNT_MAX_SP = 24f
    const val HERO_AMOUNT_TALL_MAX_SP = 44f
    const val HERO_AMOUNT_COMPACT_MAX_SP = 14.5f
    const val HERO_AMOUNT_COMPACT_TALL_MAX_SP = 34f
    const val HERO_AMOUNT_MIN_SP = 11f
    const val HERO_MINOR_SCALE = 0.62f

    const val LABEL_ICON_CIRCLE_COMPACT_DP = 11.5f
    const val LABEL_ICON_CIRCLE_MIN_DP = 13f
    const val LABEL_ICON_CIRCLE_MAX_DP = 18f
    const val LABEL_ICON_SIZE_COMPACT_DP = 8.5f
    const val LABEL_ICON_SIZE_MIN_DP = 9.5f
    const val LABEL_ICON_SIZE_MAX_DP = 13.5f
    const val BILL_BADGE_SIZE_MIN_DP = 26f
    const val BILL_BADGE_SIZE_MAX_DP = 28f

    const val SECTION_GAP_DP = 4f
    const val SECTION_GAP_MAX_DP = 4.5f
    const val TILE_ROW_GAP_MAX_DP = 4.5f
    const val COMPACT_GAP_DP = 2f

    const val COMPACT_TILE_VPAD_DP = 2f
    const val COMPACT_NET_BAR_VPAD_DP = 2f
    const val COMPACT_NET_BAR_HPAD_DP = 8f
    const val COMPACT_NET_BAR_SP = 10f

    const val METRIC_TILE_VPAD_DP = 3f
    const val METRIC_TILE_VPAD_MAX_DP = 9.5f
    const val METRIC_TILE_HPAD_DP = 10f
    const val METRIC_TILE_HPAD_MAX_DP = 12f
    const val METRIC_TILE_GAP_DP = 4f
    const val METRIC_TILE_GAP_MAX_DP = 4.5f
    const val METRIC_LABEL_SP = 8.5f
    const val METRIC_LABEL_MAX_SP = 12f
    const val METRIC_VALUE_MAX_SP = 11f
    const val METRIC_VALUE_TALL_MAX_SP = 16f
    const val METRIC_VALUE_MIN_SP = 8.5f

    const val IN_OUT_VPAD_DP = 3f
    const val IN_OUT_VPAD_MAX_DP = 9.5f
    const val IN_OUT_HPAD_DP = 10f
    const val IN_OUT_HPAD_MAX_DP = 12f
    const val IN_OUT_LABEL_SP = 8.5f
    const val IN_OUT_LABEL_MAX_SP = 12f
    const val IN_OUT_VALUE_MAX_SP = 10.5f
    const val IN_OUT_VALUE_TALL_MAX_SP = 15f
    const val IN_OUT_VALUE_MIN_SP = 8.5f

    const val BILL_ROW_TOUCH_TARGET_DP = 48f
    const val BILL_ROW_VPAD_DP = 3f
    const val BILL_ROW_VPAD_MAX_DP = 9.5f
    const val BILL_ROW_HPAD_DP = 10f
    const val BILL_ROW_HPAD_MAX_DP = 12f
    const val BILL_DIVIDER_HEIGHT_DP = 1f
    const val BILL_GAP_COMPACT_DP = 1f
    const val BILL_GAP_MAX_DP = 3f
    const val BILL_NAME_SP = 10.5f
    const val BILL_NAME_MAX_SP = 14.5f
    const val BILL_DATE_SP = 9f
    const val BILL_DATE_MAX_SP = 12f
    const val BILL_AMOUNT_MAX_SP = 10.5f
    const val BILL_AMOUNT_TALL_MAX_SP = 14.5f
    const val BILL_AMOUNT_MIN_SP = 8.5f

    const val TRACKER_ROW_VPAD_DP = 3f
    const val TRACKER_ROW_VPAD_MAX_DP = 9.5f
    const val TRACKER_GAP_DP = 4f
    const val TRACKER_GAP_MAX_DP = 4.5f
    const val TRACKER_LABEL_SP = 8.5f
    const val TRACKER_LABEL_MAX_SP = 12f
    const val TRACKER_NAME_SP = 10.5f
    const val TRACKER_NAME_MAX_SP = 14f
    const val TRACKER_VALUE_MAX_SP = 10.5f
    const val TRACKER_VALUE_TALL_MAX_SP = 14.5f
    const val TRACKER_VALUE_MIN_SP = 8.0f
    const val TRACKER_BAR_GAP_DP = 3f
    const val TRACKER_BAR_GAP_MAX_DP = 6f
    const val TRACKER_BAR_HEIGHT_DP = 6f
    const val TRACKER_BAR_HEIGHT_MAX_DP = 7f
    const val TRACKER_PERCENT_GAP_DP = 2f
    const val TRACKER_PERCENT_GAP_MAX_DP = 4f
    const val TRACKER_PERCENT_SP = 8.5f
    const val TRACKER_PERCENT_MAX_SP = 12f

    const val COMPACT_SAFETY_BUFFER_DP = 1.4f
    const val STANDARD_SAFETY_BUFFER_DP = 3f

    private fun lerp(start: Float, end: Float, fraction: Float): Float =
        start + (end - start) * fraction.coerceIn(0f, 1f)

    fun canShowTrackersSideBySide(
        widthDp: Float,
        showDebt: Boolean,
        showGoal: Boolean
    ): Boolean = showDebt && showGoal && widthDp >= TRACKERS_SIDE_BY_SIDE_MIN_WIDTH_DP

    fun headerHeightDp(
        fontScale: Float,
        titleSp: Float = HEADER_TITLE_SP,
        updatedSp: Float = HEADER_UPDATED_SP
    ): Float {
        val textHeight = WidgetTextSizing.lineHeightDp(titleSp, fontScale) +
            WidgetTextSizing.lineHeightDp(updatedSp, fontScale)
        return max(HEADER_TOUCH_TARGET_DP, textHeight)
    }

    fun heroHeightDp(fontScale: Float, compact: Boolean): Float {
        val amountSp = if (compact) HERO_AMOUNT_COMPACT_MAX_SP else HERO_AMOUNT_MAX_SP
        val vPad = if (compact) COMPACT_TILE_VPAD_DP else METRIC_TILE_VPAD_DP
        val topGap = if (compact) 0f else HERO_TOP_GAP_COMPACT_DP
        val iconCircle = if (compact) LABEL_ICON_CIRCLE_COMPACT_DP else LABEL_ICON_CIRCLE_MIN_DP
        val labelRowH = max(WidgetTextSizing.lineHeightDp(HERO_LABEL_SP, fontScale), iconCircle)
        return topGap +
            (2f * vPad) +
            labelRowH +
            WidgetTextSizing.lineHeightDp(amountSp, fontScale)
    }

    fun compactNetBalanceSectionHeightDp(fontScale: Float): Float =
        COMPACT_GAP_DP +
            (2f * COMPACT_NET_BAR_VPAD_DP) +
            max(WidgetTextSizing.lineHeightDp(COMPACT_NET_BAR_SP, fontScale), LABEL_ICON_CIRCLE_COMPACT_DP)

    /** Side-by-side rounded tiles for Net balance and Checking (with tinted icon circles). */
    fun metricGridSectionHeightDp(fontScale: Float): Float {
        val singleRow = (2f * METRIC_TILE_VPAD_DP) +
            max(WidgetTextSizing.lineHeightDp(METRIC_LABEL_SP, fontScale), LABEL_ICON_CIRCLE_MIN_DP) +
            WidgetTextSizing.lineHeightDp(METRIC_VALUE_MAX_SP, fontScale)
        return SECTION_GAP_DP + singleRow
    }

    /** Single rounded tile with uppercase IN / OUT labels + tinted icon circles above values. */
    fun inOutSectionHeightDp(fontScale: Float): Float =
        SECTION_GAP_DP +
            (2f * IN_OUT_VPAD_DP) +
            max(WidgetTextSizing.lineHeightDp(IN_OUT_LABEL_SP, fontScale), LABEL_ICON_CIRCLE_MIN_DP) +
            WidgetTextSizing.lineHeightDp(IN_OUT_VALUE_MAX_SP, fontScale)

    fun billRowHeightDp(
        fontScale: Float,
        nameSp: Float = BILL_NAME_SP,
        dateSp: Float = BILL_DATE_SP
    ): Float {
        val textHeight = 4f +
            WidgetTextSizing.lineHeightDp(nameSp, fontScale) +
            WidgetTextSizing.lineHeightDp(dateSp, fontScale)
        return max(BILL_ROW_TOUCH_TARGET_DP, textHeight)
    }

    /** Single rounded tile with BILLS uppercase header + icon circle + up to 2 compact rows. */
    fun billsSectionHeightDp(fontScale: Float, billCount: Int = DEFAULT_FULL_BILLS): Float {
        val count = billCount.coerceIn(0, MAX_STORED_BILLS)
        val headerLabel = max(
            WidgetTextSizing.lineHeightDp(METRIC_LABEL_SP, fontScale),
            LABEL_ICON_CIRCLE_MIN_DP
        )
        val body = if (count == 0) {
            WidgetTextSizing.lineHeightDp(BILL_NAME_SP, fontScale)
        } else {
            val row = billRowHeightDp(fontScale)
            (count * row) + ((count - 1) * BILL_GAP_COMPACT_DP)
        }
        return SECTION_GAP_DP + (2f * BILL_ROW_VPAD_DP) + headerLabel + body
    }

    fun trackerTileHeightDp(
        fontScale: Float,
        sideBySide: Boolean = false,
        vPadDp: Float = TRACKER_ROW_VPAD_DP,
        labelSp: Float = TRACKER_LABEL_SP,
        labelIconCircleDp: Float = LABEL_ICON_CIRCLE_MIN_DP,
        nameSp: Float = TRACKER_NAME_SP,
        valueSp: Float = TRACKER_VALUE_MAX_SP,
        barGapDp: Float = TRACKER_BAR_GAP_DP,
        barHeightDp: Float = TRACKER_BAR_HEIGHT_DP,
        percentGapDp: Float = TRACKER_PERCENT_GAP_DP,
        percentSp: Float = TRACKER_PERCENT_SP
    ): Float {
        val labelH = max(WidgetTextSizing.lineHeightDp(labelSp, fontScale), labelIconCircleDp)
        val nameValueH = if (sideBySide) {
            WidgetTextSizing.lineHeightDp(nameSp, fontScale) +
                WidgetTextSizing.lineHeightDp(valueSp, fontScale)
        } else {
            max(
                WidgetTextSizing.lineHeightDp(nameSp, fontScale),
                WidgetTextSizing.lineHeightDp(valueSp, fontScale)
            )
        }
        val percentH = WidgetTextSizing.lineHeightDp(percentSp, fontScale)
        return (2f * vPadDp) + labelH + nameValueH + barGapDp + barHeightDp + percentGapDp + percentH
    }

    fun trackerSectionHeightDp(
        fontScale: Float,
        showDebt: Boolean,
        showGoal: Boolean,
        sideBySide: Boolean = false
    ): Float {
        val count = (if (showDebt) 1 else 0) + (if (showGoal) 1 else 0)
        if (count == 0) return 0f
        if (sideBySide && showDebt && showGoal) {
            return SECTION_GAP_DP + trackerTileHeightDp(fontScale, sideBySide = true)
        }
        val row = trackerTileHeightDp(fontScale, sideBySide = false)
        return SECTION_GAP_DP + (count * row) + ((count - 1) * TRACKER_GAP_DP)
    }

    fun estimatedContentHeightDp(
        tier: OverviewWidgetTier,
        fontScale: Float = 1.0f,
        billCount: Int = DEFAULT_FULL_BILLS,
        showDebt: Boolean = false,
        showGoal: Boolean = false,
        trackersSideBySide: Boolean = false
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
            total += trackerSectionHeightDp(
                fontScale = fs,
                showDebt = showDebt,
                showGoal = showGoal,
                sideBySide = trackersSideBySide
            )
        }
        return total
    }

    fun requiredHeightDp(
        tier: OverviewWidgetTier,
        fontScale: Float = 1.0f,
        billCount: Int = DEFAULT_FULL_BILLS,
        showDebt: Boolean = false,
        showGoal: Boolean = false,
        trackersSideBySide: Boolean = false
    ): Float {
        if (tier == OverviewWidgetTier.HERO_ONLY) return 0f
        val buffer = if (tier == OverviewWidgetTier.NET_BALANCE_ONLY) {
            COMPACT_SAFETY_BUFFER_DP
        } else {
            STANDARD_SAFETY_BUFFER_DP
        }
        return estimatedContentHeightDp(
            tier = tier,
            fontScale = fontScale,
            billCount = billCount,
            showDebt = showDebt,
            showGoal = showGoal,
            trackersSideBySide = trackersSideBySide
        ) + buffer
    }

    private fun buildScaledFullCandidate(
        scale: Float,
        widthDp: Float,
        fontScale: Float,
        visibleBillCount: Int,
        showDebt: Boolean,
        showGoal: Boolean,
        trackersSideBySide: Boolean,
        extraTileVPadDp: Float = 0f,
        extraGapDp: Float = 0f
    ): OverviewWidgetResolvedLayout {
        val fs = fontScale.coerceAtLeast(1.0f)
        val clampedScale = scale.coerceIn(1.0f, MAX_SCALE)
        val t = ((clampedScale - 1.0f) / (MAX_SCALE - 1.0f)).coerceIn(0f, 1f)
        // Reach >= 12sp labels as soon as there is room while staying smooth.
        val labelT = (t * 2.2f).coerceIn(0f, 1f)

        val outerHPad = if (widthDp < 340f) {
            OUTER_HORIZONTAL_PAD_DP
        } else {
            lerp(OUTER_HORIZONTAL_PAD_DP, OUTER_HORIZONTAL_PAD_MAX_DP, t)
        }
        val innerWidth = (widthDp - 2f * outerHPad).coerceAtLeast(180f)

        val outerTopPad = lerp(OUTER_TOP_PAD_DP, OUTER_TOP_PAD_MAX_DP, t)
        val outerBottomPad = lerp(OUTER_BOTTOM_PAD_FULL_DP, OUTER_BOTTOM_PAD_MAX_DP, t)
        val heroTopGap = lerp(HERO_TOP_GAP_COMPACT_DP, HERO_TOP_GAP_MAX_DP, t) + extraGapDp
        val sectionGap = lerp(SECTION_GAP_DP, SECTION_GAP_MAX_DP, t) + extraGapDp
        val tileRowGap = lerp(METRIC_TILE_GAP_DP, METRIC_TILE_GAP_MAX_DP, t)
        val billGap = lerp(BILL_GAP_COMPACT_DP, BILL_GAP_MAX_DP, t)
        val trackerGap = lerp(TRACKER_GAP_DP, TRACKER_GAP_MAX_DP, t) + extraGapDp

        val tileHPad = lerp(METRIC_TILE_HPAD_DP, METRIC_TILE_HPAD_MAX_DP, t)
        val heroTileVPad = lerp(METRIC_TILE_VPAD_DP, METRIC_TILE_VPAD_MAX_DP, t) + extraTileVPadDp
        val tileVPad = lerp(METRIC_TILE_VPAD_DP, METRIC_TILE_VPAD_MAX_DP, t) + extraTileVPadDp
        val inOutHPad = lerp(IN_OUT_HPAD_DP, IN_OUT_HPAD_MAX_DP, t)
        val inOutVPad = lerp(IN_OUT_VPAD_DP, IN_OUT_VPAD_MAX_DP, t) + extraTileVPadDp
        val billRowHPad = lerp(BILL_ROW_HPAD_DP, BILL_ROW_HPAD_MAX_DP, t)
        val billRowVPad = lerp(BILL_ROW_VPAD_DP, BILL_ROW_VPAD_MAX_DP, t) + extraTileVPadDp
        val trackerRowVPad = lerp(TRACKER_ROW_VPAD_DP, TRACKER_ROW_VPAD_MAX_DP, t) + extraTileVPadDp
        val trackerBarGap = lerp(TRACKER_BAR_GAP_DP, TRACKER_BAR_GAP_MAX_DP, t)
        val trackerBarHeight = lerp(TRACKER_BAR_HEIGHT_DP, TRACKER_BAR_HEIGHT_MAX_DP, t)
        val trackerPercentGap = lerp(TRACKER_PERCENT_GAP_DP, TRACKER_PERCENT_GAP_MAX_DP, t)

        val headerLeftWidth = (innerWidth - HEADER_BUTTON_COUNT * HEADER_TOUCH_TARGET_DP).coerceAtLeast(80f)
        val rawHeaderTitleSp = lerp(HEADER_TITLE_SP, HEADER_TITLE_MAX_SP, t)
        val rawHeaderUpdatedSp = lerp(HEADER_UPDATED_SP, HEADER_UPDATED_MAX_SP, labelT)
        val headerUpdatedSp = (headerLeftWidth / (16.5f * 0.54f * fs))
            .coerceIn(HEADER_UPDATED_SP, rawHeaderUpdatedSp)
        val headerTitleSp = (headerLeftWidth / (9f * 0.60f * fs))
            .coerceIn(HEADER_TITLE_SP, rawHeaderTitleSp)

        val heroTextWidth = (innerWidth - 2f * tileHPad).coerceAtLeast(120f)
        val rawHeroLabelSp = lerp(HERO_LABEL_SP, HERO_LABEL_MAX_SP, labelT)
        val heroLabelSp = (heroTextWidth / (34f * 0.56f * fs))
            .coerceIn(HERO_LABEL_SP, rawHeroLabelSp)
        // Front-load hero growth so Safe to Spend is unmistakably the largest number on the widget
        val heroT = (t * 1.5f).coerceIn(0f, 1f)
        val heroAmountMaxSp = lerp(HERO_AMOUNT_MAX_SP, HERO_AMOUNT_TALL_MAX_SP, heroT)

        val labelIconCircleDp = lerp(LABEL_ICON_CIRCLE_MIN_DP, LABEL_ICON_CIRCLE_MAX_DP, t)
        val labelIconSizeDp = lerp(LABEL_ICON_SIZE_MIN_DP, LABEL_ICON_SIZE_MAX_DP, t)
        val billBadgeSizeDp = lerp(BILL_BADGE_SIZE_MIN_DP, BILL_BADGE_SIZE_MAX_DP, t)

        val tileTextWidth = ((innerWidth - tileRowGap) / 2f - 2f * tileHPad).coerceAtLeast(70f)
        val metricLabelAvailWidth = (tileTextWidth - labelIconCircleDp - 4f).coerceAtLeast(56f)
        val rawMetricLabelSp = lerp(METRIC_LABEL_SP, METRIC_LABEL_MAX_SP, labelT)
        val metricLabelSp = (metricLabelAvailWidth / (11.5f * 0.58f * fs))
            .coerceIn(METRIC_LABEL_SP, rawMetricLabelSp)
        val metricValueMaxSp = lerp(METRIC_VALUE_MAX_SP, METRIC_VALUE_TALL_MAX_SP, t)

        val inOutLabelSp = lerp(IN_OUT_LABEL_SP, IN_OUT_LABEL_MAX_SP, labelT)
        val inOutValueMaxSp = lerp(IN_OUT_VALUE_MAX_SP, IN_OUT_VALUE_TALL_MAX_SP, t)

        val billNameSp = lerp(BILL_NAME_SP, BILL_NAME_MAX_SP, t)
        val billDateSp = lerp(BILL_DATE_SP, BILL_DATE_MAX_SP, labelT)
        val billAmountMaxSp = lerp(BILL_AMOUNT_MAX_SP, BILL_AMOUNT_TALL_MAX_SP, t)
        val billRowHeight = billRowHeightDp(fs, billNameSp, billDateSp)

        val trackerLabelSp = lerp(TRACKER_LABEL_SP, TRACKER_LABEL_MAX_SP, labelT)
        val trackerNameSp = lerp(TRACKER_NAME_SP, TRACKER_NAME_MAX_SP, t)
        val trackerValueMaxSp = lerp(TRACKER_VALUE_MAX_SP, TRACKER_VALUE_TALL_MAX_SP, t)
        val trackerPercentSp = lerp(TRACKER_PERCENT_SP, TRACKER_PERCENT_MAX_SP, labelT)

        val trackerTileHeight = trackerTileHeightDp(
            fontScale = fs,
            sideBySide = trackersSideBySide,
            vPadDp = trackerRowVPad,
            labelSp = trackerLabelSp,
            labelIconCircleDp = labelIconCircleDp,
            nameSp = trackerNameSp,
            valueSp = trackerValueMaxSp,
            barGapDp = trackerBarGap,
            barHeightDp = trackerBarHeight,
            percentGapDp = trackerPercentGap,
            percentSp = trackerPercentSp
        )

        val headerHeight = headerHeightDp(fs, headerTitleSp, headerUpdatedSp)
        val heroHeight = heroTopGap +
            (2f * heroTileVPad) +
            max(WidgetTextSizing.lineHeightDp(heroLabelSp, fs), labelIconCircleDp) +
            WidgetTextSizing.lineHeightDp(heroAmountMaxSp, fs)
        val metricRowHeight = (2f * tileVPad) +
            max(WidgetTextSizing.lineHeightDp(metricLabelSp, fs), labelIconCircleDp) +
            WidgetTextSizing.lineHeightDp(metricValueMaxSp, fs)
        val numbersRowHeight = sectionGap + metricRowHeight
        val inOutHeight = sectionGap +
            (2f * inOutVPad) +
            max(WidgetTextSizing.lineHeightDp(inOutLabelSp, fs), labelIconCircleDp) +
            WidgetTextSizing.lineHeightDp(inOutValueMaxSp, fs)
        val billsCount = visibleBillCount.coerceIn(0, MAX_STORED_BILLS)
        val billsHeaderHeight = max(
            WidgetTextSizing.lineHeightDp(metricLabelSp, fs),
            labelIconCircleDp
        )
        val billsBodyHeight = if (billsCount == 0) {
            WidgetTextSizing.lineHeightDp(billNameSp, fs)
        } else {
            (billsCount * billRowHeight) + ((billsCount - 1) * billGap)
        }
        val billsHeight = sectionGap + (2f * billRowVPad) + billsHeaderHeight + billsBodyHeight

        val trackerCount = (if (showDebt) 1 else 0) + (if (showGoal) 1 else 0)
        val trackersHeight = when {
            trackerCount == 0 -> 0f
            trackersSideBySide && showDebt && showGoal -> sectionGap + trackerTileHeight
            else -> sectionGap + (trackerCount * trackerTileHeight) + ((trackerCount - 1) * trackerGap)
        }

        val totalHeight = outerTopPad + outerBottomPad +
            headerHeight + heroHeight + numbersRowHeight + inOutHeight + billsHeight + trackersHeight

        return OverviewWidgetResolvedLayout(
            tier = OverviewWidgetTier.FULL,
            scale = clampedScale,
            visibleBillCount = billsCount,
            showDebt = showDebt,
            showGoal = showGoal,
            trackersSideBySide = trackersSideBySide,
            outerHorizontalPadDp = outerHPad,
            outerTopPadDp = outerTopPad,
            outerBottomPadDp = outerBottomPad,
            headerButtonVisualSizeDp = lerp(HEADER_BUTTON_VISUAL_MIN_DP, HEADER_BUTTON_VISUAL_MAX_DP, t),
            headerIconSizeDp = lerp(HEADER_ICON_MIN_DP, HEADER_ICON_MAX_DP, t),
            headerTitleSp = headerTitleSp,
            headerUpdatedSp = headerUpdatedSp,
            heroTopGapDp = heroTopGap,
            heroTileVPadDp = heroTileVPad,
            heroLabelSp = heroLabelSp,
            heroAmountMaxSp = heroAmountMaxSp,
            sectionGapDp = sectionGap,
            tileRowGapDp = tileRowGap,
            tileVPadDp = tileVPad,
            tileHPadDp = tileHPad,
            tileCornerRadiusDp = TILE_CORNER_RADIUS_DP,
            labelIconCircleDp = labelIconCircleDp,
            labelIconSizeDp = labelIconSizeDp,
            billBadgeSizeDp = billBadgeSizeDp,
            metricLabelSp = metricLabelSp,
            metricValueMaxSp = metricValueMaxSp,
            inOutVPadDp = inOutVPad,
            inOutHPadDp = inOutHPad,
            inOutLabelSp = inOutLabelSp,
            inOutValueMaxSp = inOutValueMaxSp,
            billGapDp = billGap,
            billRowVPadDp = billRowVPad,
            billRowHPadDp = billRowHPad,
            billRowHeightDp = billRowHeight,
            billNameSp = billNameSp,
            billDateSp = billDateSp,
            billAmountMaxSp = billAmountMaxSp,
            trackerGapDp = trackerGap,
            trackerRowVPadDp = trackerRowVPad,
            trackerLabelSp = trackerLabelSp,
            trackerNameSp = trackerNameSp,
            trackerValueMaxSp = trackerValueMaxSp,
            trackerBarGapDp = trackerBarGap,
            trackerBarHeightDp = trackerBarHeight,
            trackerPercentGapDp = trackerPercentGap,
            trackerPercentSp = trackerPercentSp,
            estimatedContentHeightDp = totalHeight
        )
    }

    /**
     * Resolves whether the top-right payday countdown pill fits beside the Safe to Spend hero
     * without shrinking the amount below [HERO_AMOUNT_MIN_SP]. If the widget is too narrow, the
     * pill is dropped first so the hero amount gets the full tile width and never clips.
     */
    fun resolveHeroPaydayAndAmount(
        safeToSpendText: String,
        paydayPillText: String?,
        heroTextWidthDp: Float,
        layout: OverviewWidgetResolvedLayout,
        fontScale: Float
    ): HeroPaydayLayoutResult {
        val fs = fontScale.coerceAtLeast(1.0f)
        val width = heroTextWidthDp.coerceAtLeast(80f)
        val parts = WidgetPresentationMapper.splitCurrency(safeToSpendText)
        val effectiveLen = (parts.major.length + parts.minor.length * HERO_MINOR_SCALE).coerceAtLeast(1f)
        val pillSp = layout.heroLabelSp.coerceIn(HERO_LABEL_SP, 11.5f)

        if (paydayPillText.isNullOrBlank()) {
            val fullSp = WidgetTextSizing.fitSplitCurrencySp(
                parts = parts,
                availableWidthDp = width,
                maxSp = layout.heroAmountMaxSp,
                minSp = HERO_AMOUNT_MIN_SP,
                fontScale = fs,
                minorScale = HERO_MINOR_SCALE
            )
            return HeroPaydayLayoutResult(
                showPaydayPill = false,
                heroAmountSp = fullSp,
                paydayPillSp = pillSp,
                availableHeroWidthDp = width,
                estimatedHeroWidthDp = effectiveLen * fullSp * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * fs
            )
        }

        val pillHPadDp = if (layout.scale > 1.15f) 8f else 6f
        val pillGapDp = 8f
        val pillWidthDp = (paydayPillText.length * pillSp * 0.56f * fs) + (2f * pillHPadDp)
        val availWithPill = width - pillWidthDp - pillGapDp
        val minHeroWidthAtMinSp = effectiveLen * HERO_AMOUNT_MIN_SP * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * fs
        val minLabelWidth = layout.labelIconCircleDp + 4f + (13f * layout.heroLabelSp * 0.54f * fs)
        val requiredLeftWidth = max(minHeroWidthAtMinSp, minLabelWidth)

        if (availWithPill >= requiredLeftWidth) {
            val fittedSp = WidgetTextSizing.fitSplitCurrencySp(
                parts = parts,
                availableWidthDp = availWithPill,
                maxSp = layout.heroAmountMaxSp,
                minSp = HERO_AMOUNT_MIN_SP,
                fontScale = fs,
                minorScale = HERO_MINOR_SCALE
            )
            return HeroPaydayLayoutResult(
                showPaydayPill = true,
                heroAmountSp = fittedSp,
                paydayPillSp = pillSp,
                availableHeroWidthDp = availWithPill,
                estimatedHeroWidthDp = effectiveLen * fittedSp * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * fs
            )
        }

        // Too narrow for both pill and minimum-size amount: drop the pill first
        val fullSp = WidgetTextSizing.fitSplitCurrencySp(
            parts = parts,
            availableWidthDp = width,
            maxSp = layout.heroAmountMaxSp,
            minSp = HERO_AMOUNT_MIN_SP,
            fontScale = fs,
            minorScale = HERO_MINOR_SCALE
        )
        return HeroPaydayLayoutResult(
            showPaydayPill = false,
            heroAmountSp = fullSp,
            paydayPillSp = pillSp,
            availableHeroWidthDp = width,
            estimatedHeroWidthDp = effectiveLen * fullSp * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * fs
        )
    }

    /**
     * Resolves whether the compact Net balance bar (4x2) has room for the tinted balance-scale
     * icon WITHOUT shrinking the formatted Net balance amount, returning `(showIcon, amountSp)`.
     */
    fun resolveCompactNetBalanceIconAndAmountSp(
        netBalanceText: String,
        innerWidthDp: Float,
        fontScale: Float,
        iconCircleDp: Float = LABEL_ICON_CIRCLE_COMPACT_DP
    ): Pair<Boolean, Float> {
        val fs = fontScale.coerceAtLeast(1.0f)
        val rowInnerW = (innerWidthDp - 2f * COMPACT_NET_BAR_HPAD_DP).coerceAtLeast(120f)
        val labelW = 11f * METRIC_LABEL_SP * 0.58f * fs
        val gapDp = 6f
        val availWithoutIcon = (rowInnerW - labelW - gapDp).coerceAtLeast(60f)
        val availWithIcon = (availWithoutIcon - iconCircleDp - 4f).coerceAtLeast(0f)
        val parts = WidgetPresentationMapper.splitCurrency(netBalanceText)
        val spWithoutIcon = WidgetTextSizing.fitSplitCurrencySp(
            parts = parts,
            availableWidthDp = availWithoutIcon,
            maxSp = COMPACT_NET_BAR_SP,
            minSp = METRIC_VALUE_MIN_SP,
            fontScale = fs
        )
        if (availWithIcon < 48f) {
            return false to spWithoutIcon
        }
        val spWithIcon = WidgetTextSizing.fitSplitCurrencySp(
            parts = parts,
            availableWidthDp = availWithIcon,
            maxSp = COMPACT_NET_BAR_SP,
            minSp = METRIC_VALUE_MIN_SP,
            fontScale = fs
        )
        val effectiveLen = (parts.major.length + parts.minor.length * 0.68f).coerceAtLeast(1f)
        val estAmountWidthWithIcon = effectiveLen * spWithIcon * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * fs
        val fitsWithoutShrinking = spWithIcon >= spWithoutIcon - 0.01f &&
            estAmountWidthWithIcon <= availWithIcon + 0.5f
        return if (fitsWithoutShrinking) {
            true to spWithIcon
        } else {
            false to spWithoutIcon
        }
    }

    /**
     * Resolves the Overview widget's visible tiles, adaptive scale (1.0x..1.5x when FULL has spare
     * height), side-by-side vs stacked Debt/Goal tiles, and spare-height distribution across EVERY
     * tier so there is never an empty gap below the last tile.
     * Drop order as height shrinks:
     * 1. Savings goal
     * 2. Debt
     * 3. Second bill
     * 4. First bill (NO_BILLS)
     * 5. In/Out row (NO_IN_OUT)
     * 6. Checking (NET_BALANCE_ONLY)
     * 7. Net balance (HERO_ONLY)
     */
    fun resolveLayout(
        widthDp: Float,
        heightDp: Float,
        fontScale: Float = 1.0f,
        availableBills: Int = DEFAULT_FULL_BILLS,
        hasDebt: Boolean = false,
        hasGoal: Boolean = false
    ): OverviewWidgetResolvedLayout {
        val fs = fontScale.coerceAtLeast(1.0f)
        val cappedBills = availableBills.coerceIn(0, MAX_STORED_BILLS)

        val fullCandidates = buildList {
            add(Triple(cappedBills, hasDebt, hasGoal))
            if (hasGoal) {
                add(Triple(cappedBills, hasDebt, false))
            }
            if (hasDebt) {
                add(Triple(cappedBills, false, false))
            }
            if (cappedBills >= 2) {
                add(Triple(1, false, false))
            }
        }.distinct()

        val matchedFull = fullCandidates.firstOrNull { (bills, showDebt, showGoal) ->
            val sideBySide = canShowTrackersSideBySide(widthDp, showDebt, showGoal)
            heightDp >= requiredHeightDp(
                tier = OverviewWidgetTier.FULL,
                fontScale = fs,
                billCount = bills,
                showDebt = showDebt,
                showGoal = showGoal,
                trackersSideBySide = sideBySide
            )
        }

        if (matchedFull == null) {
            val tier = when {
                heightDp >= requiredHeightDp(OverviewWidgetTier.NO_BILLS, fs, billCount = 0) -> OverviewWidgetTier.NO_BILLS
                heightDp >= requiredHeightDp(OverviewWidgetTier.NO_IN_OUT, fs, billCount = 0) -> OverviewWidgetTier.NO_IN_OUT
                heightDp >= requiredHeightDp(OverviewWidgetTier.NET_BALANCE_ONLY, fs, billCount = 0) -> OverviewWidgetTier.NET_BALANCE_ONLY
                else -> OverviewWidgetTier.HERO_ONLY
            }
            val compact = !tier.showAccountFigures
            val baseHeight = estimatedContentHeightDp(tier, fs, billCount = 0)
            val buffer = if (compact) COMPACT_SAFETY_BUFFER_DP else STANDARD_SAFETY_BUFFER_DP
            val totalSlack = (heightDp - buffer - baseHeight).coerceAtLeast(0f)

            // Grow Safe to Spend hero amount first into spare vertical slack (never exceeding cap)
            val baseHeroSp = if (compact) HERO_AMOUNT_COMPACT_MAX_SP else HERO_AMOUNT_MAX_SP
            val heroSpCap = if (compact) HERO_AMOUNT_COMPACT_TALL_MAX_SP else HERO_AMOUNT_TALL_MAX_SP
            val maxHeroGrowthDp = ((heroSpCap - baseHeroSp) * WidgetTextSizing.LINE_HEIGHT_FACTOR * fs)
                .coerceAtLeast(0f)
            val heroGrowthDp = (totalSlack * 0.65f).coerceAtMost(maxHeroGrowthDp)
            val resolvedHeroSp = baseHeroSp + (heroGrowthDp / (WidgetTextSizing.LINE_HEIGHT_FACTOR * fs))
            val slack = (totalSlack - heroGrowthDp).coerceAtLeast(0f)

            // Distribute remaining spare height cleanly into visible tile vertical padding & crisp gaps
            val visibleTileRows = 1 +
                (if (tier.showNetBalance) 1 else 0) +
                (if (tier.showInOut) 1 else 0)
            val gapSlots = if (compact) {
                if (tier.showNetBalance) 1 else 0
            } else {
                1 + (if (tier.showNetBalance) 1 else 0) + (if (tier.showInOut) 1 else 0)
            }
            val maxExtraGapPerSlot = if (compact) 4f else 2f
            val gapBudget = (slack * 0.2f).coerceAtMost(gapSlots * maxExtraGapPerSlot)
            val extraGap = if (gapSlots > 0) gapBudget / gapSlots.toFloat() else 0f
            val padBudget = (slack - gapBudget).coerceAtLeast(0f)
            val extraVPad = if (visibleTileRows > 0) padBudget / (visibleTileRows * 2f) else 0f

            val baseHeroVPad = if (compact) COMPACT_TILE_VPAD_DP else METRIC_TILE_VPAD_DP
            val baseMetricVPad = if (compact) COMPACT_NET_BAR_VPAD_DP else METRIC_TILE_VPAD_DP
            val baseSectionGap = if (compact) COMPACT_GAP_DP else SECTION_GAP_DP

            return OverviewWidgetResolvedLayout(
                tier = tier,
                scale = 1.0f,
                visibleBillCount = 0,
                showDebt = false,
                showGoal = false,
                trackersSideBySide = false,
                outerHorizontalPadDp = OUTER_HORIZONTAL_PAD_DP,
                outerTopPadDp = OUTER_TOP_PAD_DP,
                outerBottomPadDp = if (compact) OUTER_BOTTOM_PAD_COMPACT_DP else OUTER_BOTTOM_PAD_FULL_DP,
                headerButtonVisualSizeDp = HEADER_BUTTON_VISUAL_MIN_DP,
                headerIconSizeDp = HEADER_ICON_MIN_DP,
                headerTitleSp = HEADER_TITLE_SP,
                headerUpdatedSp = HEADER_UPDATED_SP,
                heroTopGapDp = if (compact) 0f else (HERO_TOP_GAP_COMPACT_DP + extraGap),
                heroTileVPadDp = baseHeroVPad + extraVPad,
                heroLabelSp = HERO_LABEL_SP,
                heroAmountMaxSp = resolvedHeroSp,
                sectionGapDp = baseSectionGap + extraGap,
                tileRowGapDp = METRIC_TILE_GAP_DP,
                tileVPadDp = baseMetricVPad + extraVPad,
                tileHPadDp = METRIC_TILE_HPAD_DP,
                tileCornerRadiusDp = TILE_CORNER_RADIUS_DP,
                labelIconCircleDp = if (compact) LABEL_ICON_CIRCLE_COMPACT_DP else LABEL_ICON_CIRCLE_MIN_DP,
                labelIconSizeDp = if (compact) LABEL_ICON_SIZE_COMPACT_DP else LABEL_ICON_SIZE_MIN_DP,
                billBadgeSizeDp = BILL_BADGE_SIZE_MIN_DP,
                metricLabelSp = METRIC_LABEL_SP,
                metricValueMaxSp = METRIC_VALUE_MAX_SP,
                inOutVPadDp = IN_OUT_VPAD_DP + extraVPad,
                inOutHPadDp = IN_OUT_HPAD_DP,
                inOutLabelSp = IN_OUT_LABEL_SP,
                inOutValueMaxSp = IN_OUT_VALUE_MAX_SP,
                billGapDp = BILL_GAP_COMPACT_DP,
                billRowVPadDp = BILL_ROW_VPAD_DP,
                billRowHPadDp = BILL_ROW_HPAD_DP,
                billRowHeightDp = billRowHeightDp(fs),
                billNameSp = BILL_NAME_SP,
                billDateSp = BILL_DATE_SP,
                billAmountMaxSp = BILL_AMOUNT_MAX_SP,
                trackerGapDp = TRACKER_GAP_DP,
                trackerRowVPadDp = TRACKER_ROW_VPAD_DP,
                trackerLabelSp = TRACKER_LABEL_SP,
                trackerNameSp = TRACKER_NAME_SP,
                trackerValueMaxSp = TRACKER_VALUE_MAX_SP,
                trackerBarGapDp = TRACKER_BAR_GAP_DP,
                trackerBarHeightDp = TRACKER_BAR_HEIGHT_DP,
                trackerPercentGapDp = TRACKER_PERCENT_GAP_DP,
                trackerPercentSp = TRACKER_PERCENT_SP,
                estimatedContentHeightDp = baseHeight + totalSlack
            )
        }

        val (visibleBills, showDebt, showGoal) = matchedFull
        val trackersSideBySide = canShowTrackersSideBySide(widthDp, showDebt, showGoal)
        val targetMaxHeight = (heightDp - STANDARD_SAFETY_BUFFER_DP).coerceAtLeast(0f)

        // 1. Scale up text, tile padding, and gaps up to MAX_SCALE (1.5x) to fill spare height.
        val maxScaleLayout = buildScaledFullCandidate(
            scale = MAX_SCALE,
            widthDp = widthDp,
            fontScale = fs,
            visibleBillCount = visibleBills,
            showDebt = showDebt,
            showGoal = showGoal,
            trackersSideBySide = trackersSideBySide
        )
        val chosenScale: Float = if (maxScaleLayout.estimatedContentHeightDp <= targetMaxHeight) {
            MAX_SCALE
        } else {
            var low = 1.0f
            var high = MAX_SCALE
            repeat(18) {
                val mid = (low + high) * 0.5f
                val probe = buildScaledFullCandidate(
                    scale = mid,
                    widthDp = widthDp,
                    fontScale = fs,
                    visibleBillCount = visibleBills,
                    showDebt = showDebt,
                    showGoal = showGoal,
                    trackersSideBySide = trackersSideBySide
                )
                if (probe.estimatedContentHeightDp <= targetMaxHeight) {
                    low = mid
                } else {
                    high = mid
                }
            }
            low
        }

        // 2. Grow every visible tile's vertical padding evenly to absorb any remaining vertical slack
        //    so gaps stay crisp (6-8dp) and there is zero empty space below the last tile.
        val preSpread = buildScaledFullCandidate(
            scale = chosenScale,
            widthDp = widthDp,
            fontScale = fs,
            visibleBillCount = visibleBills,
            showDebt = showDebt,
            showGoal = showGoal,
            trackersSideBySide = trackersSideBySide
        )
        val remainder = (targetMaxHeight - preSpread.estimatedContentHeightDp).coerceAtLeast(0f)
        if (remainder <= 0.5f) return preSpread

        val trackerRowCount = when {
            !showDebt && !showGoal -> 0
            trackersSideBySide && showDebt && showGoal -> 1
            showDebt && showGoal -> 2
            else -> 1
        }
        // Tile rows that grow: Hero (1) + Net/Checking (1) + In/Out (1) + Bills (1) + trackerRowCount
        val totalTileRows = 4 + trackerRowCount
        val extraTileVPad = remainder / (totalTileRows * 2f)
        return buildScaledFullCandidate(
            scale = chosenScale,
            widthDp = widthDp,
            fontScale = fs,
            visibleBillCount = visibleBills,
            showDebt = showDebt,
            showGoal = showGoal,
            trackersSideBySide = trackersSideBySide,
            extraTileVPadDp = extraTileVPad
        )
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
            billCount: Int = OverviewWidgetLayoutSpec.DEFAULT_FULL_BILLS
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
    val tileHorizontalPaddingDp: Float,
    val tileVerticalPaddingDp: Float,
    val labelIconCircleDp: Float,
    val labelIconSizeDp: Float,
    val labelSp: Float,
    val amountSp: Float,
    val untilSp: Float,
    val innerLineGapDp: Float,
    val showNetBalance: Boolean,
    val netBalanceLabelText: String,
    val netBalanceTopGapDp: Float,
    val netBalanceLabelSp: Float,
    val netBalanceAmountSp: Float,
    val estimatedNetBalanceRowWidthDp: Float,
    val topBottomGapDp: Float,
    val addButtonHeightDp: Float,
    val addButtonTextSp: Float,
    val estimatedContentHeightDp: Float,
    val estimatedAmountWidthDp: Float,
    val availableTextWidthDp: Float
)

/**
 * Single source of truth for the Safe to Spend widget:
 * - Single borderless dark card (no nested inner tile): SAFE TO SPEND / amount / Until / NET BALANCE
 *   sit directly on the widget background, with the emerald Add button below.
 * - Compact at the smallest 2x2 sizes (dropping Net balance first).
 * - Scales Safe to Spend up to ~40sp and label/"Until" up to ~16sp to fill larger sizes.
 * - Guarantees long amounts such as -$12,345.67 never clip, including at 360dp width and 1.3x font scale.
 */
object SafeToSpendWidgetLayoutSpec {
    const val HORIZONTAL_PAD_MIN_DP = 10f
    const val HORIZONTAL_PAD_MAX_DP = 14f
    const val VERTICAL_PAD_COMPACT_DP = 6f
    const val VERTICAL_PAD_NORMAL_DP = 10f
    const val VERTICAL_PAD_MAX_DP = 14f
    const val ADD_BUTTON_HEIGHT_DP = 48f
    const val BUTTON_GAP_COMPACT_DP = 4f
    const val BUTTON_GAP_NORMAL_DP = 6f
    const val BUTTON_GAP_MAX_DP = 8f
    const val LABEL_COMPACT_SP = 8.5f
    const val LABEL_NORMAL_SP = 10f
    const val LABEL_MAX_SP = 16f
    const val AMOUNT_MAX_SP = 40f
    const val AMOUNT_COMPACT_MAX_SP = 18f
    const val AMOUNT_MIN_SP = 10.5f
    const val NET_LABEL_MIN_SP = 9f
    const val NET_LABEL_MAX_SP = 12f
    const val NET_AMOUNT_MIN_SP = 9f
    const val NET_AMOUNT_MAX_SP = 13.5f
    const val NET_ROW_INLINE_GAP_DP = 6f
    const val SAFETY_BUFFER_DP = 2f

    private fun lerp(start: Float, end: Float, fraction: Float): Float =
        start + (end - start) * fraction.coerceIn(0f, 1f)

    fun resolve(
        widthDp: Float,
        heightDp: Float,
        fontScale: Float,
        amountLength: Int,
        netBalanceLength: Int = 8
    ): SafeToSpendLayoutMetrics {
        val fs = fontScale.coerceAtLeast(1.0f)
        val isCompactHeight = heightDp < 130f || (heightDp < 146f && fs > 1.15f)

        val widthT = ((widthDp - 170f) / 40f).coerceIn(0f, 1f)
        val heightT = ((heightDp - 146f) / 87f).coerceIn(0f, 1f)

        val hPad = if (isCompactHeight) {
            HORIZONTAL_PAD_MIN_DP
        } else {
            lerp(HORIZONTAL_PAD_MIN_DP, HORIZONTAL_PAD_MAX_DP, widthT)
        }
        val vPad = if (isCompactHeight) {
            VERTICAL_PAD_COMPACT_DP
        } else {
            lerp(VERTICAL_PAD_NORMAL_DP, VERTICAL_PAD_MAX_DP, heightT)
        }
        val tileHPad = 0f
        val tileVPad = 0f
        val bottomGap = if (isCompactHeight) {
            BUTTON_GAP_COMPACT_DP
        } else {
            lerp(BUTTON_GAP_NORMAL_DP, BUTTON_GAP_MAX_DP, heightT)
        }
        val innerLineGap = if (isCompactHeight) 0f else lerp(1f, 3f, heightT)
        val addButtonTextSp = if (isCompactHeight) 12f else lerp(12f, 14f, heightT)

        val availWidth = (widthDp - 2f * hPad).coerceAtLeast(60f)
        val fixedHeight = 2f * vPad + bottomGap + ADD_BUTTON_HEIGHT_DP
        val availableCenterHeight = (heightDp - fixedHeight).coerceAtLeast(28f)

        // 1. Uppercase "SAFE TO SPEND" label (with minimal label icon) and "Until <date>" scale up to ~16sp.
        val labelIconCircleDp = if (isCompactHeight) 13f else lerp(14f, 16f, heightT)
        val labelIconSizeDp = if (isCompactHeight) 9.5f else lerp(10.5f, 12f, heightT)
        val labelAvailWidth = (availWidth - labelIconCircleDp - 4f).coerceAtLeast(48f)
        val rawLabelSp = if (isCompactHeight) {
            LABEL_COMPACT_SP
        } else {
            lerp(LABEL_NORMAL_SP, LABEL_MAX_SP, heightT)
        }
        val maxWidthSafeLabelSp = (labelAvailWidth / (14.0f * 0.56f * fs))
            .coerceIn(LABEL_COMPACT_SP, LABEL_MAX_SP)
        val maxHeightSafeLabelSp = ((availableCenterHeight * 0.48f) / (2f * WidgetTextSizing.LINE_HEIGHT_FACTOR * fs))
            .coerceIn(LABEL_COMPACT_SP, LABEL_MAX_SP)
        val labelSp = minOf(rawLabelSp, maxWidthSafeLabelSp, maxHeightSafeLabelSp)
            .coerceAtLeast(LABEL_COMPACT_SP)
        val untilSp = labelSp

        // 2. Safe to Spend amount scales to fill available width & height up to ~40sp.
        val labelAndUntilHeight = max(WidgetTextSizing.lineHeightDp(labelSp, fs), labelIconCircleDp) +
            WidgetTextSizing.lineHeightDp(untilSp, fs) +
            (2f * innerLineGap)
        val maxAllowedAmountSp = if (isCompactHeight) AMOUNT_COMPACT_MAX_SP else AMOUNT_MAX_SP
        val remainingForAmount = (availableCenterHeight - labelAndUntilHeight).coerceAtLeast(14f)
        val maxHeightSafeAmountSp = (remainingForAmount / (WidgetTextSizing.LINE_HEIGHT_FACTOR * fs))
            .coerceIn(AMOUNT_MIN_SP, maxAllowedAmountSp)

        // Account for smaller cents (.XX at 0.68x) when sizing split currency amounts
        val effectiveAmountLen = if (amountLength >= 5) {
            (amountLength - 3) + (3f * 0.68f)
        } else {
            amountLength.coerceAtLeast(1).toFloat()
        }
        val amountSp = (availWidth / (effectiveAmountLen * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * fs))
            .coerceIn(AMOUNT_MIN_SP, maxHeightSafeAmountSp)

        val coreCenterHeight = labelAndUntilHeight + WidgetTextSizing.lineHeightDp(amountSp, fs)
        val amountWidth = effectiveAmountLen * amountSp * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * fs

        // 3. When space still remains (and not compact smallest 2x2), show NET BALANCE on its own line.
        val remainingAfterCore = availableCenterHeight - coreCenterHeight
        val netTopGap = if (heightDp >= 180f) 6f else 4f
        val rawNetLabelSp = lerp(NET_LABEL_MIN_SP, NET_LABEL_MAX_SP, heightT)
        val rawNetAmountSp = lerp(NET_AMOUNT_MIN_SP, NET_AMOUNT_MAX_SP, heightT)

        val fullLabelCharWidthFactor = 11.5f * 0.58f * fs
        val shortLabelCharWidthFactor = 3.5f * 0.58f * fs

        val effectiveNetLen = if (netBalanceLength >= 5) {
            (netBalanceLength - 3) + (3f * 0.68f)
        } else {
            netBalanceLength.coerceAtLeast(1).toFloat()
        }
        val minNetAmountWidth = effectiveNetLen * NET_AMOUNT_MIN_SP * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * fs

        val fullLabelSpAtMin = rawNetLabelSp.coerceAtMost(
            ((availWidth - NET_ROW_INLINE_GAP_DP - minNetAmountWidth) / fullLabelCharWidthFactor).coerceAtLeast(0f)
        )
        val (chosenNetLabelText, chosenNetLabelSp, chosenNetLabelWidth) = if (fullLabelSpAtMin >= NET_LABEL_MIN_SP) {
            val lblSp = fullLabelSpAtMin.coerceIn(NET_LABEL_MIN_SP, rawNetLabelSp)
            Triple("NET BALANCE", lblSp, lblSp * fullLabelCharWidthFactor)
        } else {
            val shortSp = rawNetLabelSp.coerceAtMost(
                ((availWidth - NET_ROW_INLINE_GAP_DP - minNetAmountWidth) / shortLabelCharWidthFactor).coerceAtLeast(0f)
            ).coerceIn(NET_LABEL_MIN_SP, rawNetLabelSp)
            Triple("NET", shortSp, shortSp * shortLabelCharWidthFactor)
        }

        val netAmountAvailWidth = (availWidth - chosenNetLabelWidth - NET_ROW_INLINE_GAP_DP).coerceAtLeast(0f)
        val chosenNetAmountSp = if (netAmountAvailWidth > 0f) {
            (netAmountAvailWidth / (effectiveNetLen * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * fs))
                .coerceIn(NET_AMOUNT_MIN_SP, rawNetAmountSp)
        } else {
            NET_AMOUNT_MIN_SP
        }
        val netAmountWidth = effectiveNetLen * chosenNetAmountSp * WidgetTextSizing.MONO_CHAR_WIDTH_FACTOR * fs
        val netRowWidth = chosenNetLabelWidth + NET_ROW_INLINE_GAP_DP + netAmountWidth
        val netRowHeight = netTopGap + max(
            WidgetTextSizing.lineHeightDp(chosenNetLabelSp, fs),
            WidgetTextSizing.lineHeightDp(chosenNetAmountSp, fs)
        )

        val showNetBalance = !isCompactHeight &&
            netAmountAvailWidth >= netAmountWidth - 0.5f &&
            remainingAfterCore >= netRowHeight + SAFETY_BUFFER_DP

        val totalHeight = fixedHeight + coreCenterHeight + if (showNetBalance) netRowHeight else 0f

        return SafeToSpendLayoutMetrics(
            horizontalPaddingDp = hPad,
            verticalPaddingDp = vPad,
            tileHorizontalPaddingDp = tileHPad,
            tileVerticalPaddingDp = tileVPad,
            labelIconCircleDp = labelIconCircleDp,
            labelIconSizeDp = labelIconSizeDp,
            labelSp = labelSp,
            amountSp = amountSp,
            untilSp = untilSp,
            innerLineGapDp = innerLineGap,
            showNetBalance = showNetBalance,
            netBalanceLabelText = chosenNetLabelText,
            netBalanceTopGapDp = if (showNetBalance) netTopGap else 0f,
            netBalanceLabelSp = chosenNetLabelSp,
            netBalanceAmountSp = chosenNetAmountSp,
            estimatedNetBalanceRowWidthDp = if (showNetBalance) netRowWidth else 0f,
            topBottomGapDp = bottomGap,
            addButtonHeightDp = ADD_BUTTON_HEIGHT_DP,
            addButtonTextSp = addButtonTextSp,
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
    val accountName: String? = null,
    val subtitle: String = dateLabel,
    val amountText: String,
    val isSubscription: Boolean,
    val badgeLetter: String = "$",
    val badgeTone: WidgetBadgeTone = WidgetBadgeTone.EMERALD,
    val contentDescription: String
)

data class WidgetDebtPresentation(
    val id: String,
    val name: String,
    val amountText: String,
    val progressFraction: Float,
    val progressPercentText: String?,
    val showProgressBar: Boolean,
    val contentDescription: String
)

data class WidgetGoalPresentation(
    val id: String,
    val name: String,
    val amountText: String,
    val progressFraction: Float,
    val progressPercentText: String?,
    val showProgressBar: Boolean,
    val contentDescription: String
)

data class OverviewWidgetPresentation(
    val status: WidgetStatus,
    val statusMessage: String?,
    val hideAmounts: Boolean,
    val safeToSpendText: String,
    val safeToSpendIsLow: Boolean,
    val safeToSpendTone: SafeToSpendTone,
    val safeToSpendContentDescription: String,
    val nextPaydayText: String,
    val paydayPillText: String? = null,
    val paydayShortDateText: String? = null,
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
    val debt: WidgetDebtPresentation? = null,
    val goal: WidgetGoalPresentation? = null,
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
    val safeToSpendTone: SafeToSpendTone,
    val untilDateText: String,
    val netBalanceText: String,
    val netBalanceIsNegative: Boolean,
    val netBalanceContentDescription: String,
    val widgetContentDescription: String,
    val addButtonContentDescription: String
)

object WidgetSnapshotMapper {

    /**
     * Maps the repository's [FinTrackSnapshot] and optional server [CashForecast] to a compact
     * [WidgetSnapshot] using the exact same calculations as the Home (Overview) screen.
     * Applies local [WidgetOverviewPreferences] for bills (at most 2), featured debt, and
     * featured savings goal, with automatic defaults and fallbacks.
     */
    fun fromSnapshot(
        snapshot: FinTrackSnapshot,
        serverForecast: CashForecast?,
        updatedAtEpochMillis: Long,
        today: LocalDate = FormatUtils.torontoToday(),
        currentMonth: YearMonth = YearMonth.from(today),
        checkingAvailable: Boolean = snapshot.hasDashboardChecking,
        previousSnapshot: WidgetSnapshot? = null,
        overviewPreferences: WidgetOverviewPreferences = WidgetOverviewPreferences()
    ): WidgetSnapshot {
        val activeTx = snapshot.transactions.filter { it.deletedAt == null }
        val currentMonthKey = currentMonth.toString()
        val snapshotSummaryMatchesMonth =
            snapshot.dashboardMonthSummaryMonth != null &&
                snapshot.dashboardMonthSummaryMonth == currentMonthKey
        val previousReadyMatchesMonth =
            previousSnapshot?.status == WidgetStatus.READY &&
                previousSnapshot.monthSummaryMonth != null &&
                previousSnapshot.monthSummaryMonth == currentMonthKey

        val monthIncome = (if (snapshotSummaryMatchesMonth) snapshot.dashboardMonthIncome else null)
            ?.takeIf { it.isFinite() }
            ?: (if (previousReadyMatchesMonth) previousSnapshot?.monthIncome else null)
                ?.takeIf { it.isFinite() }
        val monthExpenses = (if (snapshotSummaryMatchesMonth) snapshot.dashboardMonthSpending else null)
            ?.takeIf { it.isFinite() }
            ?: (if (previousReadyMatchesMonth) previousSnapshot?.monthExpenses else null)
                ?.takeIf { it.isFinite() }
        val monthSummaryMonth = if (monthIncome != null || monthExpenses != null) {
            currentMonthKey
        } else {
            null
        }

        val normalizedPrefs = overviewPreferences.normalized()
        val upcomingBills = WidgetSelectionEngine.selectBills(
            transactions = snapshot.transactions,
            today = today,
            pickedBillKeys = normalizedPrefs.pickedBillKeys
        )
        val featuredDebt = WidgetSelectionEngine.selectDebt(
            debts = snapshot.debts,
            pickedDebtId = normalizedPrefs.pickedDebtId
        )
        val featuredGoal = WidgetSelectionEngine.selectGoal(
            goals = snapshot.savingsGoals,
            pickedGoalId = normalizedPrefs.pickedGoalId
        )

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
            monthSummaryMonth = monthSummaryMonth,
            upcomingBills = upcomingBills,
            featuredDebt = featuredDebt,
            featuredGoal = featuredGoal,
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

    /**
     * Splits formatted currency text into bold dollars ([SplitCurrencyParts.major]) and
     * smaller dimmed cents/suffix ([SplitCurrencyParts.minor]) for two-Text rendering in a Row.
     */
    fun splitCurrency(text: String): SplitCurrencyParts {
        if (text.isBlank() || text == MISSING_VALUE || text == MASKED_AMOUNT) {
            return SplitCurrencyParts(major = text, minor = "")
        }
        val slashIndex = text.indexOf(" / ")
        val leftIndex = text.indexOf(" left")
        val firstPartEnd = listOf(slashIndex, leftIndex).filter { it >= 0 }.minOrNull() ?: text.length
        val dotIndex = text.indexOf('.')
        if (dotIndex in 1 until firstPartEnd &&
            dotIndex + 2 < text.length &&
            text[dotIndex + 1].isDigit() &&
            text[dotIndex + 2].isDigit()
        ) {
            return SplitCurrencyParts(
                major = text.substring(0, dotIndex),
                minor = text.substring(dotIndex)
            )
        }
        if (firstPartEnd in 1 until text.length) {
            return SplitCurrencyParts(
                major = text.substring(0, firstPartEnd),
                minor = text.substring(firstPartEnd)
            )
        }
        return SplitCurrencyParts(major = text, minor = "")
    }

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

    fun resolveSafeToSpendTone(amount: Double?): SafeToSpendTone = when {
        amount == null || !amount.isFinite() -> SafeToSpendTone.UNAVAILABLE
        amount < -0.004 -> SafeToSpendTone.NEGATIVE
        amount > 0.004 -> SafeToSpendTone.POSITIVE
        else -> SafeToSpendTone.ZERO
    }

    fun formatBillDueLabel(
        dueDateIso: String,
        today: LocalDate = FormatUtils.torontoToday()
    ): String {
        val dueDate = FormatUtils.parseDateOrNull(dueDateIso)
            ?: return FormatUtils.formatShortDate(dueDateIso)
        return when (val days = ChronoUnit.DAYS.between(today, dueDate)) {
            0L -> "Today"
            1L -> "Tomorrow"
            in 2L..6L -> "In $days days"
            else -> FormatUtils.formatShortDate(dueDateIso)
        }
    }

    fun formatBillSubtitle(
        dueDateIso: String,
        accountName: String?,
        today: LocalDate = FormatUtils.torontoToday()
    ): String {
        val dueLabel = formatBillDueLabel(dueDateIso, today)
        val cleanAccount = accountName?.trim()?.takeIf { it.isNotEmpty() }
        return if (cleanAccount != null) "$dueLabel · $cleanAccount" else dueLabel
    }

    /**
     * Computes the payday countdown pill label at draw time from Toronto today:
     * - 0 days -> "Payday today"
     * - 1 day  -> "Tomorrow"
     * - N days -> "N days to payday"
     * - Missing, blank, invalid, or already passed -> null (no pill)
     */
    fun formatPaydayPill(
        nextPaydayIso: String?,
        today: LocalDate = FormatUtils.torontoToday()
    ): String? {
        val clean = nextPaydayIso?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val paydayDate = FormatUtils.parseDateOrNull(clean) ?: return null
        val days = ChronoUnit.DAYS.between(today, paydayDate)
        return when {
            days < 0L -> null
            days == 0L -> "Payday today"
            days == 1L -> "Tomorrow"
            else -> "$days days to payday"
        }
    }

    /**
     * Formats the short date caption ("Dec 24") shown under the payday pill when a valid
     * upcoming/today payday exists; returns null when missing or invalid.
     */
    fun formatPaydayShortDate(
        nextPaydayIso: String?,
        today: LocalDate = FormatUtils.torontoToday()
    ): String? {
        val clean = nextPaydayIso?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (formatPaydayPill(clean, today) == null) return null
        return FormatUtils.formatShortDate(clean).takeIf { it.isNotBlank() }
    }

    /**
     * Extracts a single bold badge character from a bill name:
     * - First letter or digit of the trimmed name (uppercased), e.g. "Gym" -> "G", "407 ETR" -> "4", "@Home" -> "H"
     * - Falls back to "$" for blank or symbol-only names.
     */
    fun billBadgeLetter(name: String): String {
        val trimmed = name.trim()
        val firstAlphaNum = trimmed.firstOrNull { it.isLetterOrDigit() }
        return firstAlphaNum?.uppercaseChar()?.toString() ?: "$"
    }

    /**
     * Deterministically picks one of the 4 existing palette tones (Emerald, Sky, Amber, Rose)
     * from the normalized bill name so the same bill always gets the same badge color.
     */
    fun billBadgeTone(name: String): WidgetBadgeTone {
        val normalized = name.trim().lowercase(Locale.US)
        if (normalized.isEmpty()) return WidgetBadgeTone.EMERALD
        var hash = 2166136261u
        for (ch in normalized) {
            hash = (hash xor ch.code.toUInt()) * 16777619u
        }
        val tones = WidgetBadgeTone.entries
        return tones[(hash % tones.size.toUInt()).toInt()]
    }

    fun buildOverview(
        snapshot: WidgetSnapshot,
        hideAmounts: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault(),
        currentMonth: YearMonth = FormatUtils.torontoYearMonth(),
        today: LocalDate = FormatUtils.torontoToday()
    ): OverviewWidgetPresentation {
        val statusMsg = when (snapshot.status) {
            WidgetStatus.NO_DATA -> OPEN_FINTRACK_MESSAGE
            WidgetStatus.SESSION_EXPIRED -> SIGN_IN_MESSAGE
            WidgetStatus.READY -> null
        }

        val safeText = formatVisibleAmount(snapshot.safeToSpend)
        val safeTone = resolveSafeToSpendTone(snapshot.safeToSpend)
        val safeDesc = if (safeText == MISSING_VALUE) {
            "Safe to spend unavailable"
        } else {
            "Safe to spend $safeText"
        }

        val nextPaydayText = snapshot.nextPayday
            ?.takeIf { it.isNotBlank() }
            ?.let { "Next payday ${FormatUtils.formatShortDate(it)}" }
            ?: "Next 60 days"
        val paydayPillText = formatPaydayPill(snapshot.nextPayday, today)
        val paydayShortDateText = formatPaydayShortDate(snapshot.nextPayday, today)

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

        val summaryMatchesCurrentMonth =
            snapshot.monthSummaryMonth != null &&
                snapshot.monthSummaryMonth == currentMonth.toString()
        val displayMonthIncome = if (summaryMatchesCurrentMonth) snapshot.monthIncome else null
        val displayMonthExpenses = if (summaryMatchesCurrentMonth) snapshot.monthExpenses else null

        val inText = formatHideableAmount(displayMonthIncome, hideAmounts, prefix = "+")
        val inDesc = buildHideableContentDescription("This month money in", inText, hideAmounts)

        val outText = formatHideableAmount(displayMonthExpenses, hideAmounts, prefix = "-")
        val outDesc = buildHideableContentDescription("This month money out", outText, hideAmounts)

        val bills = snapshot.upcomingBills
            .take(OverviewWidgetLayoutSpec.MAX_STORED_BILLS)
            .map { bill ->
                val dateLabel = formatBillDueLabel(bill.date, today)
                val cleanAccount = bill.accountName?.trim()?.takeIf { it.isNotEmpty() }
                val subtitle = if (cleanAccount != null) "$dateLabel · $cleanAccount" else dateLabel
                val accountSuffix = if (cleanAccount != null) ", $cleanAccount" else ""
                val amtText = formatHideableAmount(bill.amount, hideAmounts)
                val billDesc = when {
                    hideAmounts -> "${bill.name}, due $dateLabel$accountSuffix, amount hidden"
                    amtText == MISSING_VALUE -> "${bill.name}, due $dateLabel$accountSuffix, amount unavailable"
                    else -> "${bill.name}, due $dateLabel$accountSuffix, $amtText"
                }
                WidgetBillPresentation(
                    id = bill.id,
                    name = bill.name,
                    dateLabel = dateLabel,
                    accountName = cleanAccount,
                    subtitle = subtitle,
                    amountText = amtText,
                    isSubscription = bill.isSubscription,
                    badgeLetter = billBadgeLetter(bill.name),
                    badgeTone = billBadgeTone(bill.name),
                    contentDescription = billDesc
                )
            }

        val debtPresentation = snapshot.featuredDebt?.let { debt ->
            val rawAmt = formatHideableAmount(debt.balanceLeft, hideAmounts)
            val amtText = when {
                hideAmounts -> MASKED_AMOUNT
                rawAmt == MISSING_VALUE -> MISSING_VALUE
                else -> "$rawAmt left"
            }
            val pct = (debt.progressFraction.coerceIn(0f, 1f) * 100f).roundToInt().coerceIn(0, 100)
            val percentCaption = if (hideAmounts) null else "$pct% PAID"
            val desc = if (hideAmounts) {
                "${debt.name} debt, balance hidden"
            } else {
                "${debt.name} debt, $amtText, $pct percent paid off"
            }
            WidgetDebtPresentation(
                id = debt.id,
                name = debt.name,
                amountText = amtText,
                progressFraction = debt.progressFraction.coerceIn(0f, 1f),
                progressPercentText = percentCaption,
                showProgressBar = !hideAmounts,
                contentDescription = desc
            )
        }

        val goalPresentation = snapshot.featuredGoal?.let { goal ->
            val amtText = if (hideAmounts) {
                MASKED_AMOUNT
            } else {
                WidgetSelectionEngine.formatGoalProgressAmount(goal.currentAmount, goal.targetAmount)
            }
            val pct = (goal.progressFraction.coerceIn(0f, 1f) * 100f).roundToInt().coerceIn(0, 100)
            val percentCaption = if (hideAmounts) null else "$pct% SAVED"
            val desc = if (hideAmounts) {
                "${goal.name} savings goal, amount hidden"
            } else {
                "${goal.name} savings goal, $amtText, $pct percent saved"
            }
            WidgetGoalPresentation(
                id = goal.id,
                name = goal.name,
                amountText = amtText,
                progressFraction = goal.progressFraction.coerceIn(0f, 1f),
                progressPercentText = percentCaption,
                showProgressBar = !hideAmounts,
                contentDescription = desc
            )
        }

        return OverviewWidgetPresentation(
            status = snapshot.status,
            statusMessage = statusMsg,
            hideAmounts = hideAmounts,
            safeToSpendText = safeText,
            safeToSpendIsLow = snapshot.safeToSpendIsLow,
            safeToSpendTone = safeTone,
            safeToSpendContentDescription = safeDesc,
            nextPaydayText = nextPaydayText,
            paydayPillText = paydayPillText,
            paydayShortDateText = paydayShortDateText,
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
            debt = debtPresentation,
            goal = goalPresentation,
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
        val safeTone = resolveSafeToSpendTone(snapshot.safeToSpend)
        val untilDateText = snapshot.nextPayday
            ?.takeIf { it.isNotBlank() }
            ?.let { "Until ${FormatUtils.formatShortDate(it)}" }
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

        val widgetDesc = when (snapshot.status) {
            WidgetStatus.NO_DATA -> OPEN_FINTRACK_MESSAGE
            WidgetStatus.SESSION_EXPIRED -> SIGN_IN_MESSAGE
            WidgetStatus.READY -> {
                val base = if (safeText == MISSING_VALUE) {
                    "Safe to spend unavailable, $untilDateText."
                } else {
                    "Safe to spend $safeText, $untilDateText."
                }
                "$base $netBalanceDesc. Tap to open FinTrack."
            }
        }

        return SafeToSpendWidgetPresentation(
            status = snapshot.status,
            statusMessage = statusMsg,
            safeToSpendText = safeText,
            safeToSpendIsLow = snapshot.safeToSpendIsLow,
            safeToSpendTone = safeTone,
            untilDateText = untilDateText,
            netBalanceText = netBalanceText,
            netBalanceIsNegative = netBalanceIsNegative,
            netBalanceContentDescription = netBalanceDesc,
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
