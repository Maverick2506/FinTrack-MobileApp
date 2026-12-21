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
    val monthSummaryMonth: String? = null,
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
 * Fully resolved dimensions for rendering [FinTrackOverviewWidget] at any size and font scale.
 * Compact tiers keep the tight 1.0x spec; tall FULL widgets scale up text, padding, and gaps
 * (up to ~1.5x, enlarging Safe to Spend the most and bringing labels to >= 12sp when there is
 * room), then add extra whole bill rows up to 5, and distribute any remaining vertical slack evenly.
 */
data class OverviewWidgetResolvedLayout(
    val tier: OverviewWidgetTier,
    val scale: Float,
    val visibleBillCount: Int,
    val outerHorizontalPadDp: Float,
    val outerTopPadDp: Float,
    val outerBottomPadDp: Float,
    val headerButtonVisualSizeDp: Float,
    val headerIconSizeDp: Float,
    val headerTitleSp: Float,
    val headerUpdatedSp: Float,
    val heroTopGapDp: Float,
    val heroLabelSp: Float,
    val heroAmountMaxSp: Float,
    val sectionGapDp: Float,
    val tileRowGapDp: Float,
    val tileVPadDp: Float,
    val tileHPadDp: Float,
    val tileCornerRadiusDp: Float,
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
    val estimatedContentHeightDp: Float
)

/**
 * Single source of truth for the FinTrack Overview widget's dimensions so tier
 * breakpoints and tall-widget scaling match the real rendered heights (including header,
 * padding, 48dp touch targets, and font scale).
 */
object OverviewWidgetLayoutSpec {
    const val MAX_STORED_BILLS = 5
    const val DEFAULT_FULL_BILLS = 2
    const val MAX_SCALE = 1.5f

    const val OUTER_HORIZONTAL_PAD_DP = 10f
    const val OUTER_HORIZONTAL_PAD_MAX_DP = 15f
    const val OUTER_TOP_PAD_DP = 2f
    const val OUTER_TOP_PAD_MAX_DP = 12f
    const val OUTER_BOTTOM_PAD_FULL_DP = 6f
    const val OUTER_BOTTOM_PAD_MAX_DP = 12f
    const val OUTER_BOTTOM_PAD_COMPACT_DP = 4f

    const val HEADER_TOUCH_TARGET_DP = 48f
    const val HEADER_BUTTON_COUNT = 3 // Add, Hide amounts, Refresh
    const val HEADER_BUTTON_VISUAL_MIN_DP = 32f
    const val HEADER_BUTTON_VISUAL_MAX_DP = 36f
    const val HEADER_ICON_MIN_DP = 16f
    const val HEADER_ICON_MAX_DP = 18f
    const val HEADER_TITLE_SP = 11f
    const val HEADER_TITLE_MAX_SP = 15.5f
    const val HEADER_UPDATED_SP = 9f
    const val HEADER_UPDATED_MAX_SP = 12f

    const val HERO_TOP_GAP_MAX_DP = 6f
    const val HERO_LABEL_SP = 9f
    const val HERO_LABEL_MAX_SP = 12.5f
    const val HERO_AMOUNT_MAX_SP = 18f
    const val HERO_AMOUNT_TALL_MAX_SP = 30f
    const val HERO_AMOUNT_COMPACT_MAX_SP = 15.5f
    const val HERO_AMOUNT_MIN_SP = 11f

    const val SECTION_GAP_DP = 3f
    const val SECTION_GAP_MAX_DP = 8f
    const val TILE_ROW_GAP_MAX_DP = 7f
    const val COMPACT_GAP_DP = 2f

    const val COMPACT_NET_BAR_VPAD_DP = 2f
    const val COMPACT_NET_BAR_HPAD_DP = 8f
    const val COMPACT_NET_BAR_SP = 10.5f

    const val METRIC_TILE_VPAD_DP = 3f
    const val METRIC_TILE_VPAD_MAX_DP = 7f
    const val METRIC_TILE_HPAD_DP = 7f
    const val METRIC_TILE_HPAD_MAX_DP = 11f
    const val METRIC_TILE_GAP_DP = 6f
    const val METRIC_LABEL_SP = 9f
    const val METRIC_LABEL_MAX_SP = 12f
    const val METRIC_VALUE_MAX_SP = 11f
    const val METRIC_VALUE_TALL_MAX_SP = 16f
    const val METRIC_VALUE_MIN_SP = 8.5f

    const val IN_OUT_VPAD_DP = 3f
    const val IN_OUT_VPAD_MAX_DP = 7f
    const val IN_OUT_HPAD_DP = 7f
    const val IN_OUT_HPAD_MAX_DP = 11f
    const val IN_OUT_LABEL_SP = 9f
    const val IN_OUT_LABEL_MAX_SP = 12f
    const val IN_OUT_VALUE_MAX_SP = 10.5f
    const val IN_OUT_VALUE_TALL_MAX_SP = 15f
    const val IN_OUT_VALUE_MIN_SP = 8.5f

    const val BILL_ROW_TOUCH_TARGET_DP = 48f
    const val BILL_ROW_VPAD_DP = 3f
    const val BILL_ROW_VPAD_MAX_DP = 6f
    const val BILL_ROW_HPAD_DP = 8f
    const val BILL_ROW_HPAD_MAX_DP = 12f
    const val BILL_GAP_MAX_DP = 6f
    const val BILL_NAME_SP = 10.5f
    const val BILL_NAME_MAX_SP = 14.5f
    const val BILL_DATE_SP = 9f
    const val BILL_DATE_MAX_SP = 12f
    const val BILL_AMOUNT_MAX_SP = 10.5f
    const val BILL_AMOUNT_TALL_MAX_SP = 14.5f
    const val BILL_AMOUNT_MIN_SP = 8.5f

    const val COMPACT_SAFETY_BUFFER_DP = 1.5f
    const val STANDARD_SAFETY_BUFFER_DP = 4f

    private fun lerp(start: Float, end: Float, fraction: Float): Float =
        start + (end - start) * fraction.coerceIn(0f, 1f)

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

    fun billRowHeightDp(
        fontScale: Float,
        vPadDp: Float = BILL_ROW_VPAD_DP,
        nameSp: Float = BILL_NAME_SP,
        dateSp: Float = BILL_DATE_SP
    ): Float {
        val textHeight = (2f * vPadDp) +
            WidgetTextSizing.lineHeightDp(nameSp, fontScale) +
            WidgetTextSizing.lineHeightDp(dateSp, fontScale)
        return max(BILL_ROW_TOUCH_TARGET_DP, textHeight)
    }

    fun billsSectionHeightDp(fontScale: Float, billCount: Int = DEFAULT_FULL_BILLS): Float {
        val count = billCount.coerceIn(0, MAX_STORED_BILLS)
        if (count == 0) {
            return SECTION_GAP_DP + 10f + WidgetTextSizing.lineHeightDp(BILL_NAME_SP, fontScale)
        }
        val row = billRowHeightDp(fontScale)
        return SECTION_GAP_DP + (count * row) + ((count - 1) * SECTION_GAP_DP)
    }

    fun estimatedContentHeightDp(
        tier: OverviewWidgetTier,
        fontScale: Float = 1.0f,
        billCount: Int = DEFAULT_FULL_BILLS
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
        billCount: Int = DEFAULT_FULL_BILLS
    ): Float {
        if (tier == OverviewWidgetTier.HERO_ONLY) return 0f
        val buffer = if (tier == OverviewWidgetTier.NET_BALANCE_ONLY) {
            COMPACT_SAFETY_BUFFER_DP
        } else {
            STANDARD_SAFETY_BUFFER_DP
        }
        return estimatedContentHeightDp(tier, fontScale, billCount) + buffer
    }

    private fun buildScaledFullCandidate(
        scale: Float,
        widthDp: Float,
        fontScale: Float,
        visibleBillCount: Int,
        extraPerSlotDp: Float = 0f
    ): OverviewWidgetResolvedLayout {
        val fs = fontScale.coerceAtLeast(1.0f)
        val clampedScale = scale.coerceIn(1.0f, MAX_SCALE)
        val t = ((clampedScale - 1.0f) / (MAX_SCALE - 1.0f)).coerceIn(0f, 1f)
        // Reach >= 12sp labels as soon as there is room (~1.3x scale) while staying smooth.
        val labelT = (t * 1.4f).coerceIn(0f, 1f)

        val outerHPad = if (widthDp < 340f) {
            OUTER_HORIZONTAL_PAD_DP
        } else {
            lerp(OUTER_HORIZONTAL_PAD_DP, OUTER_HORIZONTAL_PAD_MAX_DP, t)
        }
        val innerWidth = (widthDp - 2f * outerHPad).coerceAtLeast(180f)

        val outerTopPad = lerp(OUTER_TOP_PAD_DP, OUTER_TOP_PAD_MAX_DP, t) + extraPerSlotDp
        val outerBottomPad = lerp(OUTER_BOTTOM_PAD_FULL_DP, OUTER_BOTTOM_PAD_MAX_DP, t) + extraPerSlotDp
        val heroTopGap = lerp(0f, HERO_TOP_GAP_MAX_DP, t) + extraPerSlotDp
        val sectionGap = lerp(SECTION_GAP_DP, SECTION_GAP_MAX_DP, t) + extraPerSlotDp
        val tileRowGap = lerp(SECTION_GAP_DP, TILE_ROW_GAP_MAX_DP, t) + extraPerSlotDp
        val billGap = lerp(SECTION_GAP_DP, BILL_GAP_MAX_DP, t) + extraPerSlotDp

        val tileVPad = lerp(METRIC_TILE_VPAD_DP, METRIC_TILE_VPAD_MAX_DP, t)
        val tileHPad = if (widthDp < 340f) {
            METRIC_TILE_HPAD_DP
        } else {
            lerp(METRIC_TILE_HPAD_DP, METRIC_TILE_HPAD_MAX_DP, t)
        }
        val inOutVPad = lerp(IN_OUT_VPAD_DP, IN_OUT_VPAD_MAX_DP, t)
        val inOutHPad = if (widthDp < 340f) {
            IN_OUT_HPAD_DP
        } else {
            lerp(IN_OUT_HPAD_DP, IN_OUT_HPAD_MAX_DP, t)
        }
        val billRowVPad = lerp(BILL_ROW_VPAD_DP, BILL_ROW_VPAD_MAX_DP, t)
        val billRowHPad = if (widthDp < 340f) {
            BILL_ROW_HPAD_DP
        } else {
            lerp(BILL_ROW_HPAD_DP, BILL_ROW_HPAD_MAX_DP, t)
        }

        val headerLeftWidth = (innerWidth - HEADER_BUTTON_COUNT * HEADER_TOUCH_TARGET_DP).coerceAtLeast(80f)
        val rawHeaderTitleSp = lerp(HEADER_TITLE_SP, HEADER_TITLE_MAX_SP, t)
        val rawHeaderUpdatedSp = lerp(HEADER_UPDATED_SP, HEADER_UPDATED_MAX_SP, labelT)
        val headerUpdatedSp = (headerLeftWidth / (16.5f * 0.54f * fs))
            .coerceIn(HEADER_UPDATED_SP, rawHeaderUpdatedSp)
        val headerTitleSp = (headerLeftWidth / (9f * 0.60f * fs))
            .coerceIn(HEADER_TITLE_SP, rawHeaderTitleSp)

        val rawHeroLabelSp = lerp(HERO_LABEL_SP, HERO_LABEL_MAX_SP, labelT)
        val heroLabelSp = (innerWidth / (33f * 0.54f * fs))
            .coerceIn(HERO_LABEL_SP, rawHeroLabelSp)
        val heroAmountMaxSp = lerp(HERO_AMOUNT_MAX_SP, HERO_AMOUNT_TALL_MAX_SP, t)

        val tileTextWidth = ((innerWidth - METRIC_TILE_GAP_DP) / 2f - 2f * tileHPad).coerceAtLeast(80f)
        val rawMetricLabelSp = lerp(METRIC_LABEL_SP, METRIC_LABEL_MAX_SP, labelT)
        val metricLabelSp = (tileTextWidth / (11.5f * 0.56f * fs))
            .coerceIn(METRIC_LABEL_SP, rawMetricLabelSp)
        val metricValueMaxSp = lerp(METRIC_VALUE_MAX_SP, METRIC_VALUE_TALL_MAX_SP, t)

        val inOutLabelSp = lerp(IN_OUT_LABEL_SP, IN_OUT_LABEL_MAX_SP, labelT)
        val inOutValueMaxSp = lerp(IN_OUT_VALUE_MAX_SP, IN_OUT_VALUE_TALL_MAX_SP, t)

        val billNameSp = lerp(BILL_NAME_SP, BILL_NAME_MAX_SP, t)
        val billDateSp = lerp(BILL_DATE_SP, BILL_DATE_MAX_SP, labelT)
        val billAmountMaxSp = lerp(BILL_AMOUNT_MAX_SP, BILL_AMOUNT_TALL_MAX_SP, t)
        val billRowHeight = billRowHeightDp(fs, billRowVPad, billNameSp, billDateSp)

        val headerHeight = headerHeightDp(fs, headerTitleSp, headerUpdatedSp)
        val heroHeight = heroTopGap +
            WidgetTextSizing.lineHeightDp(heroLabelSp, fs) +
            WidgetTextSizing.lineHeightDp(heroAmountMaxSp, fs)
        val metricRowHeight = (2f * tileVPad) +
            WidgetTextSizing.lineHeightDp(metricLabelSp, fs) +
            WidgetTextSizing.lineHeightDp(metricValueMaxSp, fs)
        val metricGridHeight = sectionGap + metricRowHeight + tileRowGap + metricRowHeight
        val inOutHeight = sectionGap +
            (2f * inOutVPad) +
            max(
                WidgetTextSizing.lineHeightDp(inOutLabelSp, fs),
                WidgetTextSizing.lineHeightDp(inOutValueMaxSp, fs)
            )
        val billsCount = visibleBillCount.coerceIn(0, MAX_STORED_BILLS)
        val billsHeight = if (billsCount == 0) {
            sectionGap + (2f * billRowVPad) + WidgetTextSizing.lineHeightDp(billNameSp, fs)
        } else {
            sectionGap + (billsCount * billRowHeight) + ((billsCount - 1) * billGap)
        }

        val totalHeight = outerTopPad + outerBottomPad +
            headerHeight + heroHeight + metricGridHeight + inOutHeight + billsHeight

        return OverviewWidgetResolvedLayout(
            tier = OverviewWidgetTier.FULL,
            scale = clampedScale,
            visibleBillCount = billsCount,
            outerHorizontalPadDp = outerHPad,
            outerTopPadDp = outerTopPad,
            outerBottomPadDp = outerBottomPad,
            headerButtonVisualSizeDp = lerp(HEADER_BUTTON_VISUAL_MIN_DP, HEADER_BUTTON_VISUAL_MAX_DP, t),
            headerIconSizeDp = lerp(HEADER_ICON_MIN_DP, HEADER_ICON_MAX_DP, t),
            headerTitleSp = headerTitleSp,
            headerUpdatedSp = headerUpdatedSp,
            heroTopGapDp = heroTopGap,
            heroLabelSp = heroLabelSp,
            heroAmountMaxSp = heroAmountMaxSp,
            sectionGapDp = sectionGap,
            tileRowGapDp = tileRowGap,
            tileVPadDp = tileVPad,
            tileHPadDp = tileHPad,
            tileCornerRadiusDp = lerp(10f, 13f, t),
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
            estimatedContentHeightDp = totalHeight
        )
    }

    /**
     * Resolves the Overview widget's tier, adaptive scale (1.0x..1.5x when FULL has spare height),
     * number of visible whole bill rows (up to 5 when space remains after scaling), and evenly
     * distributed remainder spacing. Smaller tiers stay compact and keep the exact drop order.
     */
    fun resolveLayout(
        widthDp: Float,
        heightDp: Float,
        fontScale: Float = 1.0f,
        availableBills: Int = DEFAULT_FULL_BILLS
    ): OverviewWidgetResolvedLayout {
        val fs = fontScale.coerceAtLeast(1.0f)
        val clampedAvailableBills = availableBills.coerceIn(0, MAX_STORED_BILLS)
        val tier = OverviewWidgetTier.resolve(
            heightDp = heightDp,
            fontScale = fs,
            billCount = DEFAULT_FULL_BILLS
        )

        if (tier != OverviewWidgetTier.FULL) {
            val compact = !tier.showAccountFigures
            return OverviewWidgetResolvedLayout(
                tier = tier,
                scale = 1.0f,
                visibleBillCount = 0,
                outerHorizontalPadDp = OUTER_HORIZONTAL_PAD_DP,
                outerTopPadDp = OUTER_TOP_PAD_DP,
                outerBottomPadDp = if (compact) OUTER_BOTTOM_PAD_COMPACT_DP else OUTER_BOTTOM_PAD_FULL_DP,
                headerButtonVisualSizeDp = HEADER_BUTTON_VISUAL_MIN_DP,
                headerIconSizeDp = HEADER_ICON_MIN_DP,
                headerTitleSp = HEADER_TITLE_SP,
                headerUpdatedSp = HEADER_UPDATED_SP,
                heroTopGapDp = 0f,
                heroLabelSp = HERO_LABEL_SP,
                heroAmountMaxSp = if (compact) HERO_AMOUNT_COMPACT_MAX_SP else HERO_AMOUNT_MAX_SP,
                sectionGapDp = SECTION_GAP_DP,
                tileRowGapDp = SECTION_GAP_DP,
                tileVPadDp = METRIC_TILE_VPAD_DP,
                tileHPadDp = METRIC_TILE_HPAD_DP,
                tileCornerRadiusDp = 10f,
                metricLabelSp = METRIC_LABEL_SP,
                metricValueMaxSp = METRIC_VALUE_MAX_SP,
                inOutVPadDp = IN_OUT_VPAD_DP,
                inOutHPadDp = IN_OUT_HPAD_DP,
                inOutLabelSp = IN_OUT_LABEL_SP,
                inOutValueMaxSp = IN_OUT_VALUE_MAX_SP,
                billGapDp = SECTION_GAP_DP,
                billRowVPadDp = BILL_ROW_VPAD_DP,
                billRowHPadDp = BILL_ROW_HPAD_DP,
                billRowHeightDp = billRowHeightDp(fs),
                billNameSp = BILL_NAME_SP,
                billDateSp = BILL_DATE_SP,
                billAmountMaxSp = BILL_AMOUNT_MAX_SP,
                estimatedContentHeightDp = estimatedContentHeightDp(tier, fs, billCount = 0)
            )
        }

        val targetMaxHeight = (heightDp - STANDARD_SAFETY_BUFFER_DP).coerceAtLeast(0f)
        val baseBills = clampedAvailableBills.coerceAtMost(DEFAULT_FULL_BILLS)

        // 1. Scale up text, padding, and gaps up to MAX_SCALE (1.5x) to fill spare height.
        val maxScaleLayout = buildScaledFullCandidate(
            scale = MAX_SCALE,
            widthDp = widthDp,
            fontScale = fs,
            visibleBillCount = baseBills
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
                    visibleBillCount = baseBills
                )
                if (probe.estimatedContentHeightDp <= targetMaxHeight) {
                    low = mid
                } else {
                    high = mid
                }
            }
            low
        }

        // 2. If max scale is reached and there is still room, add more whole bill rows up to 5.
        var visibleBills = baseBills
        if (chosenScale >= MAX_SCALE - 0.001f && clampedAvailableBills > baseBills) {
            for (candidateCount in (baseBills + 1)..clampedAvailableBills) {
                val probe = buildScaledFullCandidate(
                    scale = MAX_SCALE,
                    widthDp = widthDp,
                    fontScale = fs,
                    visibleBillCount = candidateCount
                )
                if (probe.estimatedContentHeightDp <= targetMaxHeight) {
                    visibleBills = candidateCount
                } else {
                    break
                }
            }
        }

        // 3. Spread any remaining vertical slack evenly across outer padding and section/bill gaps.
        val preSpread = buildScaledFullCandidate(
            scale = chosenScale,
            widthDp = widthDp,
            fontScale = fs,
            visibleBillCount = visibleBills
        )
        val remainder = (targetMaxHeight - preSpread.estimatedContentHeightDp).coerceAtLeast(0f)
        if (remainder <= 0.5f) return preSpread

        // Slots: outerTop, outerBottom, heroTopGap, metricTopGap, tileRowGap, inOutTopGap, billsTopGap + (visibleBills - 1) bill gaps
        val slotCount = 7 + (visibleBills - 1).coerceAtLeast(0)
        val extraPerSlot = remainder / slotCount.toFloat()
        return buildScaledFullCandidate(
            scale = chosenScale,
            widthDp = widthDp,
            fontScale = fs,
            visibleBillCount = visibleBills,
            extraPerSlotDp = extraPerSlot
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
 * - Compact at the smallest 2x2 sizes (dropping Net balance first).
 * - Scales Safe to Spend up to ~40sp and label/"Until" up to ~16sp to fill larger sizes.
 * - Shows Net balance on its own line under the date when space remains.
 * - Guarantees long amounts such as -$12,345.67 never clip, including at 360dp width and 1.3x font scale.
 */
object SafeToSpendWidgetLayoutSpec {
    const val HORIZONTAL_PAD_MIN_DP = 10f
    const val HORIZONTAL_PAD_MAX_DP = 14f
    const val VERTICAL_PAD_COMPACT_DP = 6f
    const val VERTICAL_PAD_NORMAL_DP = 8f
    const val VERTICAL_PAD_MAX_DP = 14f
    const val ADD_BUTTON_HEIGHT_DP = 48f
    const val BUTTON_GAP_COMPACT_DP = 2f
    const val BUTTON_GAP_NORMAL_DP = 4f
    const val BUTTON_GAP_MAX_DP = 10f
    const val LABEL_COMPACT_SP = 9f
    const val LABEL_NORMAL_SP = 10f
    const val LABEL_MAX_SP = 16f
    const val AMOUNT_MAX_SP = 40f
    const val AMOUNT_COMPACT_MAX_SP = 18f
    const val AMOUNT_MIN_SP = 10.5f
    const val NET_LABEL_MIN_SP = 9.5f
    const val NET_LABEL_MAX_SP = 13f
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
        val bottomGap = if (isCompactHeight) {
            BUTTON_GAP_COMPACT_DP
        } else {
            lerp(BUTTON_GAP_NORMAL_DP, BUTTON_GAP_MAX_DP, heightT)
        }
        val innerLineGap = if (isCompactHeight) 0f else lerp(1f, 3f, heightT)
        val addButtonTextSp = if (isCompactHeight) 12f else lerp(12f, 14f, heightT)

        val availWidth = (widthDp - 2f * hPad).coerceAtLeast(60f)
        val fixedHeight = 2f * vPad + bottomGap + ADD_BUTTON_HEIGHT_DP
        val availableCenterHeight = (heightDp - fixedHeight).coerceAtLeast(30f)

        // 1. Label ("Safe to spend") and "Until <date>" scale up to ~16sp when room allows.
        val rawLabelSp = if (isCompactHeight) {
            LABEL_COMPACT_SP
        } else {
            lerp(LABEL_NORMAL_SP, LABEL_MAX_SP, heightT)
        }
        val maxWidthSafeLabelSp = (availWidth / (14.5f * 0.54f * fs))
            .coerceIn(LABEL_COMPACT_SP, LABEL_MAX_SP)
        val maxHeightSafeLabelSp = ((availableCenterHeight * 0.45f) / (2f * WidgetTextSizing.LINE_HEIGHT_FACTOR * fs))
            .coerceIn(LABEL_COMPACT_SP, LABEL_MAX_SP)
        val labelSp = minOf(rawLabelSp, maxWidthSafeLabelSp, maxHeightSafeLabelSp)
            .coerceAtLeast(LABEL_COMPACT_SP)
        val untilSp = labelSp

        // 2. Safe to Spend amount scales to fill available width & height up to ~40sp.
        val labelAndUntilHeight = WidgetTextSizing.lineHeightDp(labelSp, fs) +
            WidgetTextSizing.lineHeightDp(untilSp, fs) +
            (2f * innerLineGap)
        val maxAllowedAmountSp = if (isCompactHeight) AMOUNT_COMPACT_MAX_SP else AMOUNT_MAX_SP
        val remainingForAmount = (availableCenterHeight - labelAndUntilHeight).coerceAtLeast(14f)
        val maxHeightSafeAmountSp = (remainingForAmount / (WidgetTextSizing.LINE_HEIGHT_FACTOR * fs))
            .coerceIn(AMOUNT_MIN_SP, maxAllowedAmountSp)

        val amountSp = WidgetTextSizing.fitMonospaceSp(
            textLength = amountLength,
            availableWidthDp = availWidth,
            maxSp = maxHeightSafeAmountSp,
            minSp = AMOUNT_MIN_SP,
            fontScale = fs
        )

        val coreCenterHeight = labelAndUntilHeight + WidgetTextSizing.lineHeightDp(amountSp, fs)
        val amountWidth = WidgetTextSizing.estimatedMonospaceWidthDp(amountLength, amountSp, fs)

        // 3. When space still remains (and not compact smallest 2x2), show Net balance on its own line.
        val remainingAfterCore = availableCenterHeight - coreCenterHeight
        val netTopGap = if (heightDp >= 180f) 6f else 4f
        val rawNetLabelSp = lerp(NET_LABEL_MIN_SP, NET_LABEL_MAX_SP, heightT)
        val rawNetAmountSp = lerp(NET_AMOUNT_MIN_SP, NET_AMOUNT_MAX_SP, heightT)

        val fullLabelCharWidthFactor = 11.5f * 0.54f * fs
        val shortLabelCharWidthFactor = 3.5f * 0.54f * fs

        // Prefer full "Net balance" label; fall back to "Net" only when narrow + large font scale needs room.
        val fullLabelSpAtMin = rawNetLabelSp.coerceAtMost(
            ((availWidth - NET_ROW_INLINE_GAP_DP - WidgetTextSizing.estimatedMonospaceWidthDp(netBalanceLength, NET_AMOUNT_MIN_SP, fs)) /
                fullLabelCharWidthFactor).coerceAtLeast(0f)
        )
        val (chosenNetLabelText, chosenNetLabelSp, chosenNetLabelWidth) = if (fullLabelSpAtMin >= NET_LABEL_MIN_SP) {
            val lblSp = fullLabelSpAtMin.coerceIn(NET_LABEL_MIN_SP, rawNetLabelSp)
            Triple("Net balance", lblSp, lblSp * fullLabelCharWidthFactor)
        } else {
            val shortSp = rawNetLabelSp.coerceAtMost(
                ((availWidth - NET_ROW_INLINE_GAP_DP - WidgetTextSizing.estimatedMonospaceWidthDp(netBalanceLength, NET_AMOUNT_MIN_SP, fs)) /
                    shortLabelCharWidthFactor).coerceAtLeast(0f)
            ).coerceIn(NET_LABEL_MIN_SP, rawNetLabelSp)
            Triple("Net", shortSp, shortSp * shortLabelCharWidthFactor)
        }

        val netAmountAvailWidth = (availWidth - chosenNetLabelWidth - NET_ROW_INLINE_GAP_DP).coerceAtLeast(0f)
        val chosenNetAmountSp = if (netAmountAvailWidth > 0f) {
            WidgetTextSizing.fitMonospaceSp(
                textLength = netBalanceLength,
                availableWidthDp = netAmountAvailWidth,
                maxSp = rawNetAmountSp,
                minSp = NET_AMOUNT_MIN_SP,
                fontScale = fs
            )
        } else {
            NET_AMOUNT_MIN_SP
        }
        val netAmountWidth = WidgetTextSizing.estimatedMonospaceWidthDp(netBalanceLength, chosenNetAmountSp, fs)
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
     * Upcoming bills scan across month boundaries (today onward) and save up to 5 bills so
     * taller Overview widgets can display additional rows when space permits.
     */
    fun fromSnapshot(
        snapshot: FinTrackSnapshot,
        serverForecast: CashForecast?,
        updatedAtEpochMillis: Long,
        today: LocalDate = FormatUtils.torontoToday(),
        currentMonth: YearMonth = YearMonth.from(today),
        checkingAvailable: Boolean = snapshot.hasDashboardChecking,
        previousSnapshot: WidgetSnapshot? = null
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

        val upcomingBills = activeTx
            .asSequence()
            .filter { !it.isPaid && it.type == TransactionType.EXPENSE && !it.isAdjustment() }
            .mapNotNull { tx ->
                val dueDate = FormatUtils.parseDateOrNull(tx.date) ?: return@mapNotNull null
                if (dueDate.isBefore(today)) return@mapNotNull null
                dueDate to tx
            }
            .sortedWith(
                compareBy<Pair<LocalDate, com.example.data.model.Transaction>> { it.first }
                    .thenBy { it.second.name.lowercase(Locale.US) }
            )
            .take(OverviewWidgetLayoutSpec.MAX_STORED_BILLS)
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
            monthSummaryMonth = monthSummaryMonth,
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
        zoneId: ZoneId = ZoneId.systemDefault(),
        currentMonth: YearMonth = FormatUtils.torontoYearMonth()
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
