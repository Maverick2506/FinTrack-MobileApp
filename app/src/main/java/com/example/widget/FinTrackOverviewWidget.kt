package com.example.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.R
import com.example.data.remote.SecureAuthStore
import com.example.domain.FormatUtils

class FinTrackOverviewWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = WidgetSnapshotStore.getInstance(context)
        store.reloadFromDisk()

        provideContent {
            val snapshot by store.snapshotFlow.collectAsState()
            val hideAmounts by store.hideAmountsFlow.collectAsState()
            val currentTorontoMonth = FormatUtils.torontoYearMonth()
            val presentation = remember(snapshot, hideAmounts, currentTorontoMonth) {
                WidgetPresentationMapper.buildOverview(
                    snapshot = snapshot,
                    hideAmounts = hideAmounts,
                    currentMonth = currentTorontoMonth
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

private val WidgetTextPrimary = ColorProvider(Color(0xFFF4F4F5))
private val WidgetTextSecondary = ColorProvider(Color(0xFFA1A1AA))
private val WidgetTextMuted = ColorProvider(Color(0xFF71717A))
private val WidgetEmerald = ColorProvider(Color(0xFF34D399))
private val WidgetRose = ColorProvider(Color(0xFFFB7185))

@Composable
private fun OverviewWidgetContent(presentation: OverviewWidgetPresentation) {
    val context = LocalContext.current
    val size = LocalSize.current
    val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1.0f)
    val layout = OverviewWidgetLayoutSpec.resolveLayout(
        widthDp = size.width.value,
        heightDp = size.height.value,
        fontScale = fontScale,
        availableBills = presentation.bills.size
    )
    val tier = layout.tier
    val innerWidthDp = (size.width.value - 2f * layout.outerHorizontalPadDp).coerceAtLeast(180f)

    val openHomeAction = actionStartActivity(
        WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_HOME)
    )
    val openQuickAddAction = actionStartActivity(
        WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_QUICK_ADD)
    )

    // Root Column holds at most 5 direct children (Header, Hero, Figures, In/Out, Bills) —
    // well below Glance's 10-child container limit.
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
        // 1. Header: Title + Updated timestamp + Add (48dp) + Hide amounts (48dp) + Refresh (48dp)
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

        // 2. Hero: Safe to Spend (enlarged most when tall) + Next payday
        OverviewHeroSection(
            presentation = presentation,
            layout = layout,
            innerWidthDp = innerWidthDp,
            fontScale = fontScale
        )

        // 3. Small figures: Checking/Cards/Debts drop before Net balance (Net balance goes last)
        if (tier.showNetBalance) {
            OverviewFiguresSection(
                presentation = presentation,
                layout = layout,
                innerWidthDp = innerWidthDp,
                fontScale = fontScale
            )
        }

        // 4. This month's money in and out (dropped before small figures)
        if (tier.showInOut) {
            OverviewInOutSection(
                presentation = presentation,
                layout = layout,
                innerWidthDp = innerWidthDp,
                fontScale = fontScale
            )
        }

        // 5. Upcoming unpaid bills (2 at compact 4x4, up to 5 when whole rows fit; dropped first)
        if (tier.showBills) {
            OverviewBillsSection(
                context = context,
                presentation = presentation,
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
                    iconRes = R.drawable.ic_widget_add,
                    backgroundRes = R.drawable.widget_pill_emerald,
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
                    backgroundRes = R.drawable.widget_pill_icon_bg,
                    visualSizeDp = layout.headerButtonVisualSizeDp,
                    iconSizeDp = layout.headerIconSizeDp,
                    description = presentation.hideToggleContentDescription,
                    onClick = actionRunCallback<ToggleWidgetHideAmountsAction>()
                )
                WidgetHeaderIconButton(
                    iconRes = R.drawable.ic_widget_refresh,
                    backgroundRes = R.drawable.widget_pill_icon_bg,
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
    fontScale: Float
) {
    val heroAmountSp = WidgetTextSizing.fitMonospaceSp(
        textLength = presentation.safeToSpendText.length,
        availableWidthDp = innerWidthDp,
        maxSp = layout.heroAmountMaxSp,
        minSp = OverviewWidgetLayoutSpec.HERO_AMOUNT_MIN_SP,
        fontScale = fontScale
    )
    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(top = layout.heroTopGapDp.dp)
            .semantics {
                contentDescription = "${presentation.safeToSpendContentDescription}, ${presentation.nextPaydayText}"
            }
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Safe to spend",
                style = TextStyle(
                    color = WidgetTextSecondary,
                    fontSize = layout.heroLabelSp.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight()
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Text(
                text = presentation.nextPaydayText,
                style = TextStyle(
                    color = if (presentation.safeToSpendIsLow) WidgetRose else WidgetEmerald,
                    fontSize = layout.heroLabelSp.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1
            )
        }
        Text(
            text = presentation.safeToSpendText,
            style = TextStyle(
                color = if (presentation.safeToSpendIsLow) WidgetRose else WidgetTextPrimary,
                fontSize = heroAmountSp.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        )
    }
}

@Composable
private fun OverviewFiguresSection(
    presentation: OverviewWidgetPresentation,
    layout: OverviewWidgetResolvedLayout,
    innerWidthDp: Float,
    fontScale: Float
) {
    if (layout.tier.showAccountFigures) {
        val tileTextWidthDp = ((innerWidthDp - OverviewWidgetLayoutSpec.METRIC_TILE_GAP_DP) / 2f) -
            (2f * layout.tileHPadDp)
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(top = layout.sectionGapDp.dp)
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                WidgetMetricTile(
                    label = "Net balance",
                    value = presentation.netBalanceText,
                    valueColor = if (presentation.netBalanceIsNegative) WidgetRose else WidgetTextPrimary,
                    description = presentation.netBalanceContentDescription,
                    availableTextWidthDp = tileTextWidthDp,
                    fontScale = fontScale,
                    layout = layout,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(OverviewWidgetLayoutSpec.METRIC_TILE_GAP_DP.dp))
                WidgetMetricTile(
                    label = "Checking",
                    value = presentation.checkingText,
                    valueColor = WidgetTextPrimary,
                    description = presentation.checkingContentDescription,
                    availableTextWidthDp = tileTextWidthDp,
                    fontScale = fontScale,
                    layout = layout,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(top = layout.tileRowGapDp.dp)
            ) {
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    WidgetMetricTile(
                        label = "Cards owed",
                        value = presentation.cardsOwedText,
                        valueColor = WidgetTextPrimary,
                        description = presentation.cardsOwedContentDescription,
                        availableTextWidthDp = tileTextWidthDp,
                        fontScale = fontScale,
                        layout = layout,
                        modifier = GlanceModifier.defaultWeight()
                    )
                    Spacer(modifier = GlanceModifier.width(OverviewWidgetLayoutSpec.METRIC_TILE_GAP_DP.dp))
                    WidgetMetricTile(
                        label = "Debts owed",
                        value = presentation.debtsOwedText,
                        valueColor = WidgetTextPrimary,
                        description = presentation.debtsOwedContentDescription,
                        availableTextWidthDp = tileTextWidthDp,
                        fontScale = fontScale,
                        layout = layout,
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
            }
        }
    } else {
        // Compact 4x2: Checking/Cards/Debts dropped, Net balance stays in a 1-line bar
        val netValueSp = WidgetTextSizing.fitMonospaceSp(
            textLength = presentation.netBalanceText.length,
            availableWidthDp = (innerWidthDp - 96f).coerceAtLeast(80f),
            maxSp = OverviewWidgetLayoutSpec.COMPACT_NET_BAR_SP,
            minSp = OverviewWidgetLayoutSpec.METRIC_VALUE_MIN_SP,
            fontScale = fontScale
        )
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(top = OverviewWidgetLayoutSpec.COMPACT_GAP_DP.dp)
        ) {
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ImageProvider(R.drawable.widget_tile_dark))
                    .cornerRadius(10.dp)
                    .semantics { contentDescription = presentation.netBalanceContentDescription }
                    .padding(
                        horizontal = OverviewWidgetLayoutSpec.COMPACT_NET_BAR_HPAD_DP.dp,
                        vertical = OverviewWidgetLayoutSpec.COMPACT_NET_BAR_VPAD_DP.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Net balance",
                    style = TextStyle(
                        color = WidgetTextSecondary,
                        fontSize = OverviewWidgetLayoutSpec.METRIC_LABEL_SP.sp
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(modifier = GlanceModifier.width(6.dp))
                Text(
                    text = presentation.netBalanceText,
                    style = TextStyle(
                        color = if (presentation.netBalanceIsNegative) WidgetRose else WidgetTextPrimary,
                        fontSize = netValueSp.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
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
    val halfInnerWidth = ((innerWidthDp - 2f * layout.inOutHPadDp - 6f) / 2f).coerceAtLeast(70f)
    val inLabelWidth = layout.inOutLabelSp * 1.4f * fontScale + 6f
    val outLabelWidth = layout.inOutLabelSp * 2.0f * fontScale + 6f
    val inAmountSp = WidgetTextSizing.fitMonospaceSp(
        textLength = presentation.monthInText.length,
        availableWidthDp = (halfInnerWidth - inLabelWidth).coerceAtLeast(48f),
        maxSp = layout.inOutValueMaxSp,
        minSp = OverviewWidgetLayoutSpec.IN_OUT_VALUE_MIN_SP,
        fontScale = fontScale
    )
    val outAmountSp = WidgetTextSizing.fitMonospaceSp(
        textLength = presentation.monthOutText.length,
        availableWidthDp = (halfInnerWidth - outLabelWidth).coerceAtLeast(48f),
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
            Row(
                modifier = GlanceModifier
                    .defaultWeight()
                    .semantics { contentDescription = presentation.monthInContentDescription },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "In",
                    style = TextStyle(
                        color = WidgetTextMuted,
                        fontSize = layout.inOutLabelSp.sp
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                Text(
                    text = presentation.monthInText,
                    style = TextStyle(
                        color = if (presentation.hideAmounts) WidgetTextSecondary else WidgetEmerald,
                        fontSize = inAmountSp.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                )
            }
            Spacer(modifier = GlanceModifier.width(6.dp))
            Row(
                modifier = GlanceModifier
                    .defaultWeight()
                    .semantics { contentDescription = presentation.monthOutContentDescription },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Out",
                    style = TextStyle(
                        color = WidgetTextMuted,
                        fontSize = layout.inOutLabelSp.sp
                    ),
                    maxLines = 1
                )
                Spacer(modifier = GlanceModifier.width(4.dp))
                Text(
                    text = presentation.monthOutText,
                    style = TextStyle(
                        color = if (presentation.hideAmounts) WidgetTextSecondary else WidgetRose,
                        fontSize = outAmountSp.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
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
    // Column holds at most 5 bill Boxes (no Spacer siblings) — strictly <= 10 children.
    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(top = layout.sectionGapDp.dp)
    ) {
        if (visibleBills.isEmpty()) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ImageProvider(R.drawable.widget_tile_dark))
                    .cornerRadius(layout.tileCornerRadiusDp.dp)
                    .padding(horizontal = layout.billRowHPadDp.dp, vertical = layout.billRowVPadDp.dp)
            ) {
                Text(
                    text = "No upcoming unpaid bills",
                    style = TextStyle(
                        color = WidgetTextSecondary,
                        fontSize = layout.billNameSp.sp
                    ),
                    maxLines = 1
                )
            }
        } else {
            visibleBills.forEachIndexed { index, bill ->
                val billDest = WidgetIntents.destinationForBill(bill.isSubscription)
                val billAction = actionStartActivity(
                    WidgetIntents.createLaunchIntent(context, billDest)
                )
                val billAmountSp = WidgetTextSizing.fitMonospaceSp(
                    textLength = bill.amountText.length,
                    availableWidthDp = (innerWidthDp * 0.45f).coerceAtLeast(80f),
                    maxSp = layout.billAmountMaxSp,
                    minSp = OverviewWidgetLayoutSpec.BILL_AMOUNT_MIN_SP,
                    fontScale = fontScale
                )
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(top = if (index > 0) layout.billGapDp.dp else 0.dp)
                ) {
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(layout.billRowHeightDp.dp)
                            .background(ImageProvider(R.drawable.widget_tile_dark))
                            .cornerRadius(layout.tileCornerRadiusDp.dp)
                            .clickable(billAction)
                            .semantics { contentDescription = bill.contentDescription }
                            .padding(horizontal = layout.billRowHPadDp.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                                text = bill.dateLabel,
                                style = TextStyle(
                                    color = WidgetTextMuted,
                                    fontSize = layout.billDateSp.sp
                                ),
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = bill.amountText,
                            style = TextStyle(
                                color = if (presentation.hideAmounts) WidgetTextSecondary else WidgetTextPrimary,
                                fontSize = billAmountSp.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        )
                    }
                }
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
    value: String,
    valueColor: ColorProvider,
    description: String,
    availableTextWidthDp: Float,
    fontScale: Float,
    layout: OverviewWidgetResolvedLayout,
    modifier: GlanceModifier = GlanceModifier
) {
    val valueFontSize = WidgetTextSizing.fitMonospaceSp(
        textLength = value.length,
        availableWidthDp = availableTextWidthDp,
        maxSp = layout.metricValueMaxSp,
        minSp = OverviewWidgetLayoutSpec.METRIC_VALUE_MIN_SP,
        fontScale = fontScale
    )
    Column(
        modifier = modifier
            .background(ImageProvider(R.drawable.widget_tile_dark))
            .cornerRadius(layout.tileCornerRadiusDp.dp)
            .semantics { contentDescription = description }
            .padding(
                horizontal = layout.tileHPadDp.dp,
                vertical = layout.tileVPadDp.dp
            )
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = WidgetTextSecondary,
                fontSize = layout.metricLabelSp.sp
            ),
            maxLines = 1
        )
        Text(
            text = value,
            style = TextStyle(
                color = valueColor,
                fontSize = valueFontSize.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        )
    }
}
