package com.example.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.R
import com.example.data.remote.SecureAuthStore
import com.example.domain.FormatUtils
import java.time.YearMonth

class FinTrackOverviewWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = WidgetSnapshotStore.getInstance(context)
        store.reloadFromDisk()

        provideContent {
            val snapshot by store.snapshotFlow.collectAsState()
            val hideAmounts by store.hideAmountsFlow.collectAsState()
            val today = FormatUtils.torontoToday()
            val currentTorontoMonth = YearMonth.from(today)
            val presentation = remember(snapshot, hideAmounts, today, currentTorontoMonth) {
                WidgetPresentationMapper.buildOverview(
                    snapshot = snapshot,
                    hideAmounts = hideAmounts,
                    currentMonth = currentTorontoMonth,
                    today = today
                )
            }
            OverviewWidgetContent(presentation = presentation)
        }
    }
}

class FinTrackOverviewWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FinTrackOverviewWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        if (!SecureAuthStore(context.applicationContext).getToken().isNullOrBlank()) {
            WidgetRefreshWorker.schedulePeriodic(context)
        }
    }
}

// Existing FinTrack Obsidian dark palette only — no new accent colors.
internal val WidgetTextPrimary = ColorProvider(Color(0xFFF4F4F5))
internal val WidgetTextSecondary = ColorProvider(Color(0xFFA1A1AA))
internal val WidgetTextMuted = ColorProvider(Color(0xFF71717A))
internal val WidgetEmerald = ColorProvider(Color(0xFF34D399))
internal val WidgetEmeraldDim = ColorProvider(Color(0xB334D399))
internal val WidgetSky = ColorProvider(Color(0xFF38BDF8))
internal val WidgetAmber = ColorProvider(Color(0xFFFBBF24))
internal val WidgetAmberDim = ColorProvider(Color(0xB3FBBF24))
internal val WidgetRose = ColorProvider(Color(0xFFFB7185))
internal val WidgetRoseDim = ColorProvider(Color(0xB3FB7185))
internal val WidgetDivider = ColorProvider(Color(0x1FFFFFFF))
internal val WidgetProgressTrack = ColorProvider(Color(0xFF27272A))

internal fun widgetSafeToSpendColor(tone: SafeToSpendTone): ColorProvider = when (tone) {
    SafeToSpendTone.NEGATIVE -> WidgetRose
    SafeToSpendTone.ZERO -> WidgetAmber
    SafeToSpendTone.POSITIVE -> WidgetEmerald
    SafeToSpendTone.UNAVAILABLE -> WidgetTextPrimary
}

internal fun widgetSafeToSpendMinorColor(tone: SafeToSpendTone): ColorProvider = when (tone) {
    SafeToSpendTone.NEGATIVE -> WidgetRoseDim
    SafeToSpendTone.ZERO -> WidgetAmberDim
    SafeToSpendTone.POSITIVE -> WidgetEmeraldDim
    SafeToSpendTone.UNAVAILABLE -> WidgetTextSecondary
}

internal fun widgetSafeToSpendCircleRes(tone: SafeToSpendTone): Int = when (tone) {
    SafeToSpendTone.NEGATIVE -> R.drawable.widget_circle_rose
    SafeToSpendTone.ZERO -> R.drawable.widget_circle_amber
    SafeToSpendTone.POSITIVE -> R.drawable.widget_circle_emerald
    SafeToSpendTone.UNAVAILABLE -> R.drawable.widget_circle_neutral
}

internal fun widgetBadgeCircleRes(tone: WidgetBadgeTone): Int = when (tone) {
    WidgetBadgeTone.EMERALD -> R.drawable.widget_circle_emerald
    WidgetBadgeTone.SKY -> R.drawable.widget_circle_sky
    WidgetBadgeTone.AMBER -> R.drawable.widget_circle_amber
    WidgetBadgeTone.ROSE -> R.drawable.widget_circle_rose
}

internal fun widgetBadgeTextColor(tone: WidgetBadgeTone): ColorProvider = when (tone) {
    WidgetBadgeTone.EMERALD -> WidgetEmerald
    WidgetBadgeTone.SKY -> WidgetSky
    WidgetBadgeTone.AMBER -> WidgetAmber
    WidgetBadgeTone.ROSE -> WidgetRose
}

/**
 * Small round tinted icon badge paired with an uppercase tile label.
 * Stays visible even when Hide amounts is enabled.
 */
@Composable
internal fun WidgetLabelWithIcon(
    label: String,
    iconRes: Int,
    circleBgRes: Int,
    iconTint: ColorProvider,
    circleSizeDp: Float,
    iconSizeDp: Float,
    labelSp: Float,
    modifier: GlanceModifier = GlanceModifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = GlanceModifier
                .size(circleSizeDp.dp)
                .background(ImageProvider(circleBgRes))
                .cornerRadius(999.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(iconRes),
                contentDescription = null,
                colorFilter = ColorFilter.tint(iconTint),
                modifier = GlanceModifier.size(iconSizeDp.dp)
            )
        }
        Spacer(modifier = GlanceModifier.width(4.dp))
        Text(
            text = label,
            style = TextStyle(
                color = WidgetTextSecondary,
                fontSize = labelSp.sp,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1
        )
    }
}

/**
 * Renders formatted currency amounts with large bold dollars and smaller dimmer cents/suffix
 * using two Glance [Text] elements inside a [Row].
 */
@Composable
internal fun WidgetSplitAmountText(
    text: String,
    majorSp: Float,
    majorColor: ColorProvider,
    minorColor: ColorProvider,
    minorScale: Float = 0.68f,
    alignEnd: Boolean = false,
    modifier: GlanceModifier = GlanceModifier
) {
    val parts = WidgetPresentationMapper.splitCurrency(text)
    val minorSp = (majorSp * minorScale).coerceAtLeast(8f)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.Bottom,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start
    ) {
        Text(
            text = parts.major,
            style = TextStyle(
                color = majorColor,
                fontSize = majorSp.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        if (parts.minor.isNotEmpty()) {
            Text(
                text = parts.minor,
                style = TextStyle(
                    color = minorColor,
                    fontSize = minorSp.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun OverviewWidgetContent(presentation: OverviewWidgetPresentation) {
    val context = LocalContext.current
    val size = LocalSize.current
    val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1.0f)
    val layout = OverviewWidgetLayoutSpec.resolveLayout(
        widthDp = size.width.value,
        heightDp = size.height.value,
        fontScale = fontScale,
        availableBills = presentation.bills.size,
        hasDebt = presentation.debt != null,
        hasGoal = presentation.goal != null
    )
    val tier = layout.tier
    val innerWidthDp = (size.width.value - 2f * layout.outerHorizontalPadDp).coerceAtLeast(180f)

    val openHomeAction = actionStartActivity(
        WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_HOME)
    )
    val openQuickAddAction = actionStartActivity(
        WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_QUICK_ADD)
    )

    // Root Column holds at most 6 direct children (Header, Hero, Figures, In/Out, Bills, Trackers) —
    // strictly below Glance's 10-child container limit.
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_bg_dark))
            .cornerRadius(20.dp)
            .clickable(openHomeAction)
            .padding(
                start = layout.outerHorizontalPadDp.dp,
                end = layout.outerHorizontalPadDp.dp,
                top = layout.outerTopPadDp.dp,
                bottom = layout.outerBottomPadDp.dp
            )
    ) {
        // 1. Header: FinTrack + Updated time + Add / Hide amounts / Refresh (>= 48dp touch targets)
        OverviewHeaderSection(
            presentation = presentation,
            layout = layout,
            openQuickAddAction = openQuickAddAction
        )

        if (presentation.status != WidgetStatus.READY) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight()
                    .padding(top = 4.dp)
                    .background(ImageProvider(R.drawable.widget_tile_dark))
                    .cornerRadius(layout.tileCornerRadiusDp.dp)
                    .semantics { contentDescription = presentation.statusMessage.orEmpty() },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = presentation.statusMessage.orEmpty(),
                        style = TextStyle(
                            color = WidgetTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    Text(
                        text = "Tap to open FinTrack",
                        style = TextStyle(
                            color = WidgetEmerald,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
            return@Column
        }

        // 2. Hero tile: SAFE TO SPEND + large hero amount on left, payday countdown pill + date on right
        OverviewHeroSection(
            presentation = presentation,
            layout = layout,
            innerWidthDp = innerWidthDp,
            fontScale = fontScale,
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
        )

        // 3. Net balance & Checking (two side-by-side soft tiles; compact Net balance tile at 4x2)
        if (tier.showNetBalance) {
            OverviewFiguresSection(
                presentation = presentation,
                layout = layout,
                innerWidthDp = innerWidthDp,
                fontScale = fontScale
            )
        }

        // 4. This month's money In and Out inside one soft tile with tinted icons
        if (tier.showInOut) {
            OverviewInOutSection(
                presentation = presentation,
                layout = layout,
                innerWidthDp = innerWidthDp,
                fontScale = fontScale
            )
        }

        // 5. Upcoming unpaid bills inside a BILLS tile with deterministic letter badges (up to 2 rows)
        if (tier.showBills) {
            OverviewBillsSection(
                context = context,
                presentation = presentation,
                layout = layout,
                innerWidthDp = innerWidthDp,
                fontScale = fontScale
            )
        }

        // 6. Featured debt & savings goal tiles (side-by-side when wide enough, stacked otherwise)
        val showDebtRow = tier.showBills && layout.showDebt && presentation.debt != null
        val showGoalRow = tier.showBills && layout.showGoal && presentation.goal != null
        if (showDebtRow || showGoalRow) {
            OverviewTrackersSection(
                context = context,
                debt = if (showDebtRow) presentation.debt else null,
                goal = if (showGoalRow) presentation.goal else null,
                hideAmounts = presentation.hideAmounts,
                layout = layout,
                innerWidthDp = innerWidthDp,
                fontScale = fontScale
            )
        }
    }
}

@Composable
private fun OverviewHeaderSection(
    presentation: OverviewWidgetPresentation,
    layout: OverviewWidgetResolvedLayout,
    openQuickAddAction: Action
) {
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = "FinTrack",
                style = TextStyle(
                    color = WidgetTextPrimary,
                    fontSize = layout.headerTitleSp.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
            if (presentation.updatedText.isNotEmpty() && presentation.status == WidgetStatus.READY) {
                Text(
                    text = presentation.updatedText,
                    style = TextStyle(
                        color = WidgetTextMuted,
                        fontSize = layout.headerUpdatedSp.sp
                    ),
                    maxLines = 1
                )
            }
        }

        if (presentation.status == WidgetStatus.READY) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WidgetHeaderIconButton(
                    iconRes = R.drawable.ic_widget_add_subtle,
                    backgroundRes = R.drawable.widget_header_btn_bg,
                    visualSizeDp = layout.headerButtonVisualSizeDp,
                    iconSizeDp = layout.headerIconSizeDp,
                    description = presentation.addButtonContentDescription,
                    onClick = openQuickAddAction
                )
                WidgetHeaderIconButton(
                    iconRes = if (presentation.hideAmounts) {
                        R.drawable.ic_widget_visibility_off
                    } else {
                        R.drawable.ic_widget_visibility
                    },
                    backgroundRes = R.drawable.widget_header_btn_bg,
                    visualSizeDp = layout.headerButtonVisualSizeDp,
                    iconSizeDp = layout.headerIconSizeDp,
                    description = presentation.hideToggleContentDescription,
                    onClick = actionRunCallback<ToggleWidgetHideAmountsAction>()
                )
                WidgetHeaderIconButton(
                    iconRes = R.drawable.ic_widget_refresh,
                    backgroundRes = R.drawable.widget_header_btn_bg,
                    visualSizeDp = layout.headerButtonVisualSizeDp,
                    iconSizeDp = layout.headerIconSizeDp,
                    description = presentation.refreshContentDescription,
                    onClick = actionRunCallback<RefreshOverviewWidgetAction>()
                )
            }
        }
    }
}

@Composable
private fun OverviewHeroSection(
    presentation: OverviewWidgetPresentation,
    layout: OverviewWidgetResolvedLayout,
    innerWidthDp: Float,
    fontScale: Float,
    modifier: GlanceModifier = GlanceModifier
) {
    val heroTextWidthDp = (innerWidthDp - 2f * layout.tileHPadDp).coerceAtLeast(120f)
    val heroLayout = OverviewWidgetLayoutSpec.resolveHeroPaydayAndAmount(
        safeToSpendText = presentation.safeToSpendText,
        paydayPillText = presentation.paydayPillText,
        heroTextWidthDp = heroTextWidthDp,
        layout = layout,
        fontScale = fontScale
    )
    val pillHPadDp = if (layout.scale > 1.15f) 8.dp else 6.dp
    val pillVPadDp = if (layout.scale > 1.15f) 3.dp else 2.dp
    val safeInnerVPadDp = layout.heroTileVPadDp.coerceAtMost(6f)

    Box(
        modifier = modifier.padding(top = layout.heroTopGapDp.dp)
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(R.drawable.widget_tile_dark))
                .cornerRadius(layout.tileCornerRadiusDp.dp)
                .semantics {
                    contentDescription = "${presentation.safeToSpendContentDescription}, ${presentation.nextPaydayText}"
                }
                .padding(
                    horizontal = layout.tileHPadDp.dp,
                    vertical = safeInnerVPadDp.dp
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    WidgetLabelWithIcon(
                        label = "SAFE TO SPEND",
                        iconRes = R.drawable.ic_widget_wallet,
                        circleBgRes = widgetSafeToSpendCircleRes(presentation.safeToSpendTone),
                        iconTint = widgetSafeToSpendColor(presentation.safeToSpendTone),
                        circleSizeDp = layout.labelIconCircleDp,
                        iconSizeDp = layout.labelIconSizeDp,
                        labelSp = layout.heroLabelSp
                    )
                    WidgetSplitAmountText(
                        text = presentation.safeToSpendText,
                        majorSp = heroLayout.heroAmountSp,
                        majorColor = widgetSafeToSpendColor(presentation.safeToSpendTone),
                        minorColor = widgetSafeToSpendMinorColor(presentation.safeToSpendTone),
                        minorScale = OverviewWidgetLayoutSpec.HERO_MINOR_SCALE,
                        modifier = GlanceModifier.fillMaxWidth()
                    )
                }

                if (heroLayout.showPaydayPill && !presentation.paydayPillText.isNullOrBlank()) {
                    Spacer(modifier = GlanceModifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Box(
                            modifier = GlanceModifier
                                .background(ImageProvider(R.drawable.widget_payday_pill_bg))
                                .cornerRadius(999.dp)
                                .padding(horizontal = pillHPadDp, vertical = pillVPadDp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = presentation.paydayPillText,
                                style = TextStyle(
                                    color = WidgetTextSecondary,
                                    fontSize = heroLayout.paydayPillSp.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }
                        if (!presentation.paydayShortDateText.isNullOrBlank()) {
                            Spacer(modifier = GlanceModifier.height(2.dp))
                            Text(
                                text = presentation.paydayShortDateText,
                                style = TextStyle(
                                    color = WidgetTextSecondary,
                                    fontSize = layout.heroLabelSp.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewFiguresSection(
    presentation: OverviewWidgetPresentation,
    layout: OverviewWidgetResolvedLayout,
    innerWidthDp: Float,
    fontScale: Float
) {
    val netBalanceCircleRes = if (presentation.netBalanceIsNegative) {
        R.drawable.widget_circle_rose
    } else {
        R.drawable.widget_circle_emerald
    }
    val netBalanceIconTint = if (presentation.netBalanceIsNegative) WidgetRose else WidgetEmerald

    if (layout.tier.showAccountFigures) {
        val tileTextWidthDp = ((innerWidthDp - layout.tileRowGapDp) / 2f) - (2f * layout.tileHPadDp)
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(top = layout.sectionGapDp.dp)
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                WidgetMetricTile(
                    label = "NET BALANCE",
                    iconRes = R.drawable.ic_widget_balance_scale,
                    circleBgRes = netBalanceCircleRes,
                    iconTint = netBalanceIconTint,
                    value = presentation.netBalanceText,
                    valueColor = if (presentation.netBalanceIsNegative) WidgetRose else WidgetTextPrimary,
                    valueMinorColor = if (presentation.netBalanceIsNegative) WidgetRoseDim else WidgetTextSecondary,
                    description = presentation.netBalanceContentDescription,
                    availableTextWidthDp = tileTextWidthDp,
                    fontScale = fontScale,
                    layout = layout,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(layout.tileRowGapDp.dp))
                WidgetMetricTile(
                    label = "CHECKING",
                    iconRes = R.drawable.ic_widget_bank,
                    circleBgRes = R.drawable.widget_circle_sky,
                    iconTint = WidgetSky,
                    value = presentation.checkingText,
                    valueColor = if (presentation.hideAmounts) WidgetTextSecondary else WidgetTextPrimary,
                    valueMinorColor = WidgetTextSecondary,
                    description = presentation.checkingContentDescription,
                    availableTextWidthDp = tileTextWidthDp,
                    fontScale = fontScale,
                    layout = layout,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
        }
    } else {
        // Compact 4x2: Checking dropped, Net balance stays in a compact rounded tile
        val (showCompactIcon, netValueSp) = OverviewWidgetLayoutSpec.resolveCompactNetBalanceIconAndAmountSp(
            netBalanceText = presentation.netBalanceText,
            innerWidthDp = innerWidthDp,
            fontScale = fontScale,
            iconCircleDp = layout.labelIconCircleDp
        )
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(top = layout.sectionGapDp.dp)
        ) {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ImageProvider(R.drawable.widget_tile_dark))
                    .cornerRadius(layout.tileCornerRadiusDp.dp)
                    .semantics { contentDescription = presentation.netBalanceContentDescription }
                    .padding(
                        horizontal = OverviewWidgetLayoutSpec.COMPACT_NET_BAR_HPAD_DP.dp,
                        vertical = layout.tileVPadDp.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showCompactIcon) {
                    WidgetLabelWithIcon(
                        label = "NET BALANCE",
                        iconRes = R.drawable.ic_widget_balance_scale,
                        circleBgRes = netBalanceCircleRes,
                        iconTint = netBalanceIconTint,
                        circleSizeDp = layout.labelIconCircleDp,
                        iconSizeDp = layout.labelIconSizeDp,
                        labelSp = OverviewWidgetLayoutSpec.METRIC_LABEL_SP,
                        modifier = GlanceModifier.defaultWeight()
                    )
                } else {
                    Text(
                        text = "NET BALANCE",
                        style = TextStyle(
                            color = WidgetTextSecondary,
                            fontSize = OverviewWidgetLayoutSpec.METRIC_LABEL_SP.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1,
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
                Spacer(modifier = GlanceModifier.width(6.dp))
                WidgetSplitAmountText(
                    text = presentation.netBalanceText,
                    majorSp = netValueSp,
                    majorColor = if (presentation.netBalanceIsNegative) WidgetRose else WidgetTextPrimary,
                    minorColor = if (presentation.netBalanceIsNegative) WidgetRoseDim else WidgetTextSecondary,
                    alignEnd = true
                )
            }
        }
    }
}

@Composable
private fun OverviewInOutSection(
    presentation: OverviewWidgetPresentation,
    layout: OverviewWidgetResolvedLayout,
    innerWidthDp: Float,
    fontScale: Float
) {
    val columnGapDp = layout.tileRowGapDp
    val halfInnerWidth = ((innerWidthDp - 2f * layout.inOutHPadDp - columnGapDp) / 2f).coerceAtLeast(68f)
    val inParts = WidgetPresentationMapper.splitCurrency(presentation.monthInText)
    val outParts = WidgetPresentationMapper.splitCurrency(presentation.monthOutText)
    val inAmountSp = WidgetTextSizing.fitSplitCurrencySp(
        parts = inParts,
        availableWidthDp = halfInnerWidth,
        maxSp = layout.inOutValueMaxSp,
        minSp = OverviewWidgetLayoutSpec.IN_OUT_VALUE_MIN_SP,
        fontScale = fontScale
    )
    val outAmountSp = WidgetTextSizing.fitSplitCurrencySp(
        parts = outParts,
        availableWidthDp = halfInnerWidth,
        maxSp = layout.inOutValueMaxSp,
        minSp = OverviewWidgetLayoutSpec.IN_OUT_VALUE_MIN_SP,
        fontScale = fontScale
    )

    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(top = layout.sectionGapDp.dp)
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(ImageProvider(R.drawable.widget_tile_dark))
                .cornerRadius(layout.tileCornerRadiusDp.dp)
                .padding(
                    horizontal = layout.inOutHPadDp.dp,
                    vertical = layout.inOutVPadDp.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .semantics { contentDescription = presentation.monthInContentDescription }
            ) {
                WidgetLabelWithIcon(
                    label = "IN",
                    iconRes = R.drawable.ic_widget_arrow_down,
                    circleBgRes = R.drawable.widget_circle_emerald,
                    iconTint = WidgetEmerald,
                    circleSizeDp = layout.labelIconCircleDp,
                    iconSizeDp = layout.labelIconSizeDp,
                    labelSp = layout.inOutLabelSp
                )
                WidgetSplitAmountText(
                    text = presentation.monthInText,
                    majorSp = inAmountSp,
                    majorColor = if (presentation.hideAmounts) WidgetTextSecondary else WidgetEmerald,
                    minorColor = if (presentation.hideAmounts) WidgetTextSecondary else WidgetEmeraldDim,
                    modifier = GlanceModifier.fillMaxWidth()
                )
            }
            Spacer(modifier = GlanceModifier.width(columnGapDp.dp))
            Column(
                modifier = GlanceModifier
                    .defaultWeight()
                    .semantics { contentDescription = presentation.monthOutContentDescription }
            ) {
                WidgetLabelWithIcon(
                    label = "OUT",
                    iconRes = R.drawable.ic_widget_arrow_up,
                    circleBgRes = R.drawable.widget_circle_rose,
                    iconTint = WidgetRose,
                    circleSizeDp = layout.labelIconCircleDp,
                    iconSizeDp = layout.labelIconSizeDp,
                    labelSp = layout.inOutLabelSp
                )
                WidgetSplitAmountText(
                    text = presentation.monthOutText,
                    majorSp = outAmountSp,
                    majorColor = if (presentation.hideAmounts) WidgetTextSecondary else WidgetRose,
                    minorColor = if (presentation.hideAmounts) WidgetTextSecondary else WidgetRoseDim,
                    modifier = GlanceModifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun OverviewBillsSection(
    context: Context,
    presentation: OverviewWidgetPresentation,
    layout: OverviewWidgetResolvedLayout,
    innerWidthDp: Float,
    fontScale: Float
) {
    val visibleBills = presentation.bills.take(layout.visibleBillCount)
    val dividerPadDp = ((layout.billGapDp - OverviewWidgetLayoutSpec.BILL_DIVIDER_HEIGHT_DP) / 2f)
        .coerceAtLeast(0f)
    val tileInnerWidthDp = (innerWidthDp - 2f * layout.billRowHPadDp).coerceAtLeast(120f)
    val badgeBlockDp = layout.billBadgeSizeDp + 8f
    val badgeFontSp = (layout.billBadgeSizeDp * 0.44f).coerceIn(11f, 13f)

    // Soft rounded BILLS tile holding header + icon + at most 2 compact rows with letter badges.
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(top = layout.sectionGapDp.dp)
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(ImageProvider(R.drawable.widget_tile_dark))
                .cornerRadius(layout.tileCornerRadiusDp.dp)
                .padding(
                    horizontal = layout.billRowHPadDp.dp,
                    vertical = layout.billRowVPadDp.dp
                )
        ) {
            WidgetLabelWithIcon(
                label = "BILLS",
                iconRes = R.drawable.ic_widget_calendar,
                circleBgRes = R.drawable.widget_circle_neutral,
                iconTint = WidgetTextSecondary,
                circleSizeDp = layout.labelIconCircleDp,
                iconSizeDp = layout.labelIconSizeDp,
                labelSp = layout.metricLabelSp
            )
            if (visibleBills.isEmpty()) {
                Text(
                    text = "No upcoming unpaid bills",
                    style = TextStyle(
                        color = WidgetTextSecondary,
                        fontSize = layout.billNameSp.sp
                    ),
                    maxLines = 1
                )
            } else {
                visibleBills.forEachIndexed { index, bill ->
                    val billDest = WidgetIntents.destinationForBill(bill.isSubscription)
                    val billAction = actionStartActivity(
                        WidgetIntents.createLaunchIntent(context, billDest)
                    )
                    val billParts = WidgetPresentationMapper.splitCurrency(bill.amountText)
                    val billAmountSp = WidgetTextSizing.fitSplitCurrencySp(
                        parts = billParts,
                        availableWidthDp = ((tileInnerWidthDp - badgeBlockDp) * 0.44f).coerceAtLeast(76f),
                        maxSp = layout.billAmountMaxSp,
                        minSp = OverviewWidgetLayoutSpec.BILL_AMOUNT_MIN_SP,
                        fontScale = fontScale
                    )
                    Column(modifier = GlanceModifier.fillMaxWidth()) {
                        if (index > 0) {
                            Box(
                                modifier = GlanceModifier
                                    .fillMaxWidth()
                                    .padding(vertical = dividerPadDp.dp)
                            ) {
                                Box(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .height(OverviewWidgetLayoutSpec.BILL_DIVIDER_HEIGHT_DP.dp)
                                        .background(WidgetDivider)
                                ) {}
                            }
                        }
                        Row(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .height(layout.billRowHeightDp.dp)
                                .clickable(billAction)
                                .semantics { contentDescription = bill.contentDescription },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = GlanceModifier
                                    .size(layout.billBadgeSizeDp.dp)
                                    .background(ImageProvider(widgetBadgeCircleRes(bill.badgeTone)))
                                    .cornerRadius(999.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = bill.badgeLetter,
                                    style = TextStyle(
                                        color = widgetBadgeTextColor(bill.badgeTone),
                                        fontSize = badgeFontSp.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1
                                )
                            }
                            Spacer(modifier = GlanceModifier.width(8.dp))
                            Column(modifier = GlanceModifier.defaultWeight()) {
                                Text(
                                    text = bill.name,
                                    style = TextStyle(
                                        color = WidgetTextPrimary,
                                        fontSize = layout.billNameSp.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 1
                                )
                                Text(
                                    text = bill.subtitle,
                                    style = TextStyle(
                                        color = WidgetTextSecondary,
                                        fontSize = layout.billDateSp.sp
                                    ),
                                    maxLines = 1
                                )
                            }
                            Spacer(modifier = GlanceModifier.width(6.dp))
                            WidgetSplitAmountText(
                                text = bill.amountText,
                                majorSp = billAmountSp,
                                majorColor = if (presentation.hideAmounts) WidgetTextSecondary else WidgetTextPrimary,
                                minorColor = WidgetTextSecondary,
                                alignEnd = true
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewTrackersSection(
    context: Context,
    debt: WidgetDebtPresentation?,
    goal: WidgetGoalPresentation?,
    hideAmounts: Boolean,
    layout: OverviewWidgetResolvedLayout,
    innerWidthDp: Float,
    fontScale: Float
) {
    val sideBySide = layout.trackersSideBySide && debt != null && goal != null
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(top = layout.sectionGapDp.dp)
    ) {
        if (sideBySide) {
            val halfTileWidthDp = ((innerWidthDp - layout.tileRowGapDp) / 2f).coerceAtLeast(100f)
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                val openDebtsAction = actionStartActivity(
                    WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_DEBTS)
                )
                OverviewProgressTrackerTile(
                    sectionLabel = "DEBT",
                    iconRes = R.drawable.ic_widget_debt,
                    circleBgRes = R.drawable.widget_circle_sky,
                    iconTint = WidgetSky,
                    name = debt!!.name,
                    amountText = debt.amountText,
                    amountColor = if (hideAmounts) WidgetTextSecondary else WidgetTextPrimary,
                    progressFraction = debt.progressFraction,
                    progressPercentText = debt.progressPercentText,
                    showProgressBar = debt.showProgressBar,
                    progressColor = WidgetSky,
                    description = debt.contentDescription,
                    sideBySide = true,
                    tileWidthDp = halfTileWidthDp,
                    amountWidthFraction = 1.0f,
                    layout = layout,
                    fontScale = fontScale,
                    onClick = openDebtsAction,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(layout.tileRowGapDp.dp))
                val openSavingsAction = actionStartActivity(
                    WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_SAVINGS)
                )
                OverviewProgressTrackerTile(
                    sectionLabel = "SAVINGS GOAL",
                    iconRes = R.drawable.ic_widget_goal,
                    circleBgRes = R.drawable.widget_circle_emerald,
                    iconTint = WidgetEmerald,
                    name = goal!!.name,
                    amountText = goal.amountText,
                    amountColor = if (hideAmounts) WidgetTextSecondary else WidgetTextPrimary,
                    progressFraction = goal.progressFraction,
                    progressPercentText = goal.progressPercentText,
                    showProgressBar = goal.showProgressBar,
                    progressColor = WidgetEmerald,
                    description = goal.contentDescription,
                    sideBySide = true,
                    tileWidthDp = halfTileWidthDp,
                    amountWidthFraction = 1.0f,
                    layout = layout,
                    fontScale = fontScale,
                    onClick = openSavingsAction,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
        } else {
            Column(modifier = GlanceModifier.fillMaxWidth()) {
                if (debt != null) {
                    val openDebtsAction = actionStartActivity(
                        WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_DEBTS)
                    )
                    OverviewProgressTrackerTile(
                        sectionLabel = "DEBT",
                        iconRes = R.drawable.ic_widget_debt,
                        circleBgRes = R.drawable.widget_circle_sky,
                        iconTint = WidgetSky,
                        name = debt.name,
                        amountText = debt.amountText,
                        amountColor = if (hideAmounts) WidgetTextSecondary else WidgetTextPrimary,
                        progressFraction = debt.progressFraction,
                        progressPercentText = debt.progressPercentText,
                        showProgressBar = debt.showProgressBar,
                        progressColor = WidgetSky,
                        description = debt.contentDescription,
                        sideBySide = false,
                        tileWidthDp = innerWidthDp,
                        amountWidthFraction = 0.56f,
                        layout = layout,
                        fontScale = fontScale,
                        onClick = openDebtsAction,
                        modifier = GlanceModifier.fillMaxWidth()
                    )
                }
                if (debt != null && goal != null) {
                    Spacer(modifier = GlanceModifier.height(layout.trackerGapDp.dp))
                }
                if (goal != null) {
                    val openSavingsAction = actionStartActivity(
                        WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_SAVINGS)
                    )
                    OverviewProgressTrackerTile(
                        sectionLabel = "SAVINGS GOAL",
                        iconRes = R.drawable.ic_widget_goal,
                        circleBgRes = R.drawable.widget_circle_emerald,
                        iconTint = WidgetEmerald,
                        name = goal.name,
                        amountText = goal.amountText,
                        amountColor = if (hideAmounts) WidgetTextSecondary else WidgetTextPrimary,
                        progressFraction = goal.progressFraction,
                        progressPercentText = goal.progressPercentText,
                        showProgressBar = goal.showProgressBar,
                        progressColor = WidgetEmerald,
                        description = goal.contentDescription,
                        sideBySide = false,
                        tileWidthDp = innerWidthDp,
                        amountWidthFraction = 0.58f,
                        layout = layout,
                        fontScale = fontScale,
                        onClick = openSavingsAction,
                        modifier = GlanceModifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewProgressTrackerTile(
    sectionLabel: String,
    iconRes: Int,
    circleBgRes: Int,
    iconTint: ColorProvider,
    name: String,
    amountText: String,
    amountColor: ColorProvider,
    progressFraction: Float,
    progressPercentText: String?,
    showProgressBar: Boolean,
    progressColor: ColorProvider,
    description: String,
    sideBySide: Boolean,
    tileWidthDp: Float,
    amountWidthFraction: Float,
    layout: OverviewWidgetResolvedLayout,
    fontScale: Float,
    onClick: Action,
    modifier: GlanceModifier = GlanceModifier
) {
    val tileInnerWidthDp = (tileWidthDp - 2f * layout.tileHPadDp).coerceAtLeast(72f)
    val amountAvailWidthDp = if (sideBySide) {
        tileInnerWidthDp
    } else {
        (tileInnerWidthDp * amountWidthFraction).coerceAtLeast(80f)
    }
    val parts = WidgetPresentationMapper.splitCurrency(amountText)
    val amountSp = WidgetTextSizing.fitSplitCurrencySp(
        parts = parts,
        availableWidthDp = amountAvailWidthDp,
        maxSp = layout.trackerValueMaxSp,
        minSp = OverviewWidgetLayoutSpec.TRACKER_VALUE_MIN_SP,
        fontScale = fontScale
    )

    Column(
        modifier = modifier
            .background(ImageProvider(R.drawable.widget_tile_dark))
            .cornerRadius(layout.tileCornerRadiusDp.dp)
            .clickable(onClick)
            .semantics { contentDescription = description }
            .padding(
                horizontal = layout.tileHPadDp.dp,
                vertical = layout.trackerRowVPadDp.dp
            )
    ) {
        WidgetLabelWithIcon(
            label = sectionLabel,
            iconRes = iconRes,
            circleBgRes = circleBgRes,
            iconTint = iconTint,
            circleSizeDp = layout.labelIconCircleDp,
            iconSizeDp = layout.labelIconSizeDp,
            labelSp = layout.trackerLabelSp
        )
        if (sideBySide) {
            Text(
                text = name,
                style = TextStyle(
                    color = WidgetTextPrimary,
                    fontSize = layout.trackerNameSp.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
            WidgetSplitAmountText(
                text = amountText,
                majorSp = amountSp,
                majorColor = amountColor,
                minorColor = WidgetTextSecondary,
                modifier = GlanceModifier.fillMaxWidth()
            )
        } else {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = name,
                    style = TextStyle(
                        color = WidgetTextPrimary,
                        fontSize = layout.trackerNameSp.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                WidgetSplitAmountText(
                    text = amountText,
                    majorSp = amountSp,
                    majorColor = amountColor,
                    minorColor = WidgetTextSecondary,
                    alignEnd = true
                )
            }
        }
        if (showProgressBar) {
            Spacer(modifier = GlanceModifier.height(layout.trackerBarGapDp.dp))
            LinearProgressIndicator(
                progress = progressFraction.coerceIn(0f, 1f),
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(layout.trackerBarHeightDp.dp)
                    .cornerRadius(999.dp),
                color = progressColor,
                backgroundColor = WidgetProgressTrack
            )
            if (!progressPercentText.isNullOrEmpty()) {
                Spacer(modifier = GlanceModifier.height(layout.trackerPercentGapDp.dp))
                Text(
                    text = progressPercentText,
                    style = TextStyle(
                        color = WidgetTextSecondary,
                        fontSize = layout.trackerPercentSp.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun WidgetHeaderIconButton(
    iconRes: Int,
    backgroundRes: Int,
    visualSizeDp: Float,
    iconSizeDp: Float,
    description: String,
    onClick: Action
) {
    Box(
        modifier = GlanceModifier
            .size(OverviewWidgetLayoutSpec.HEADER_TOUCH_TARGET_DP.dp)
            .clickable(onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = GlanceModifier
                .size(visualSizeDp.dp)
                .background(ImageProvider(backgroundRes))
                .cornerRadius(999.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(iconRes),
                contentDescription = description,
                modifier = GlanceModifier.size(iconSizeDp.dp)
            )
        }
    }
}

@Composable
private fun WidgetMetricTile(
    label: String,
    iconRes: Int,
    circleBgRes: Int,
    iconTint: ColorProvider,
    value: String,
    valueColor: ColorProvider,
    valueMinorColor: ColorProvider,
    description: String,
    availableTextWidthDp: Float,
    fontScale: Float,
    layout: OverviewWidgetResolvedLayout,
    modifier: GlanceModifier = GlanceModifier
) {
    val parts = WidgetPresentationMapper.splitCurrency(value)
    val valueFontSize = WidgetTextSizing.fitSplitCurrencySp(
        parts = parts,
        availableWidthDp = availableTextWidthDp,
        maxSp = layout.metricValueMaxSp,
        minSp = OverviewWidgetLayoutSpec.METRIC_VALUE_MIN_SP,
        fontScale = fontScale
    )
    val labelAvailWidth = (availableTextWidthDp - layout.labelIconCircleDp - 4f).coerceAtLeast(56f)
    val fittedLabelSp = (labelAvailWidth / (label.length.coerceAtLeast(1) * 0.58f * fontScale))
        .coerceIn(OverviewWidgetLayoutSpec.METRIC_LABEL_SP, layout.metricLabelSp)
    Column(
        modifier = modifier
            .background(ImageProvider(R.drawable.widget_tile_dark))
            .cornerRadius(layout.tileCornerRadiusDp.dp)
            .semantics { contentDescription = description }
            .padding(
                horizontal = layout.tileHPadDp.dp,
                vertical = layout.tileVPadDp.dp
            ),
        horizontalAlignment = Alignment.Start
    ) {
        WidgetLabelWithIcon(
            label = label,
            iconRes = iconRes,
            circleBgRes = circleBgRes,
            iconTint = iconTint,
            circleSizeDp = layout.labelIconCircleDp,
            iconSizeDp = layout.labelIconSizeDp,
            labelSp = fittedLabelSp,
            modifier = GlanceModifier.fillMaxWidth()
        )
        WidgetSplitAmountText(
            text = value,
            majorSp = valueFontSize,
            majorColor = valueColor,
            minorColor = valueMinorColor,
            modifier = GlanceModifier.fillMaxWidth()
        )
    }
}
