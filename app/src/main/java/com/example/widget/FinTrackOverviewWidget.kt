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

class FinTrackOverviewWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = WidgetSnapshotStore.getInstance(context)
        store.reloadFromDisk()

        provideContent {
            val snapshot by store.snapshotFlow.collectAsState()
            val hideAmounts by store.hideAmountsFlow.collectAsState()
            val presentation = remember(snapshot, hideAmounts) {
                WidgetPresentationMapper.buildOverview(snapshot, hideAmounts)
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
    val billCountForLayout = presentation.bills.size.coerceIn(0, 2)
    val tier = OverviewWidgetTier.resolve(
        heightDp = size.height.value,
        fontScale = fontScale,
        billCount = if (billCountForLayout > 0) billCountForLayout else 2
    )
    val compact = !tier.showAccountFigures
    val innerWidthDp = (size.width.value - 2f * OverviewWidgetLayoutSpec.OUTER_HORIZONTAL_PAD_DP)
        .coerceAtLeast(180f)
    val bottomPad = if (compact) {
        OverviewWidgetLayoutSpec.OUTER_BOTTOM_PAD_COMPACT_DP.dp
    } else {
        OverviewWidgetLayoutSpec.OUTER_BOTTOM_PAD_FULL_DP.dp
    }

    val openHomeAction = actionStartActivity(
        WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_HOME)
    )
    val openQuickAddAction = actionStartActivity(
        WidgetIntents.createLaunchIntent(context, WidgetIntents.DEST_QUICK_ADD)
    )

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.widget_bg_dark))
            .cornerRadius(20.dp)
            .clickable(openHomeAction)
            .padding(
                start = OverviewWidgetLayoutSpec.OUTER_HORIZONTAL_PAD_DP.dp,
                end = OverviewWidgetLayoutSpec.OUTER_HORIZONTAL_PAD_DP.dp,
                top = OverviewWidgetLayoutSpec.OUTER_TOP_PAD_DP.dp,
                bottom = bottomPad
            )
    ) {
        // Header: Title + Updated timestamp + Add (48dp) + Hide amounts (48dp) + Refresh (48dp)
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = "FinTrack",
                    style = TextStyle(
                        color = WidgetTextPrimary,
                        fontSize = OverviewWidgetLayoutSpec.HEADER_TITLE_SP.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                if (presentation.updatedText.isNotEmpty() && presentation.status == WidgetStatus.READY) {
                    Text(
                        text = presentation.updatedText,
                        style = TextStyle(
                            color = WidgetTextMuted,
                            fontSize = OverviewWidgetLayoutSpec.HEADER_UPDATED_SP.sp
                        ),
                        maxLines = 1
                    )
                }
            }

            if (presentation.status == WidgetStatus.READY) {
                WidgetHeaderIconButton(
                    iconRes = R.drawable.ic_widget_add,
                    backgroundRes = R.drawable.widget_pill_emerald,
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
                    description = presentation.hideToggleContentDescription,
                    onClick = actionRunCallback<ToggleWidgetHideAmountsAction>()
                )
                WidgetHeaderIconButton(
                    iconRes = R.drawable.ic_widget_refresh,
                    backgroundRes = R.drawable.widget_pill_icon_bg,
                    description = presentation.refreshContentDescription,
                    onClick = actionRunCallback<RefreshOverviewWidgetAction>()
                )
            }
        }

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

        // Hero: Safe to Spend + Next payday on compact 2-line block
        val heroMaxSp = if (compact) {
            OverviewWidgetLayoutSpec.HERO_AMOUNT_COMPACT_MAX_SP
        } else {
            OverviewWidgetLayoutSpec.HERO_AMOUNT_MAX_SP
        }
        val heroAmountSp = WidgetTextSizing.fitMonospaceSp(
            textLength = presentation.safeToSpendText.length,
            availableWidthDp = innerWidthDp,
            maxSp = heroMaxSp,
            minSp = OverviewWidgetLayoutSpec.HERO_AMOUNT_MIN_SP,
            fontScale = fontScale
        )
        Column(
            modifier = GlanceModifier
                .fillMaxWidth()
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
                        fontSize = OverviewWidgetLayoutSpec.HERO_LABEL_SP.sp,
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
                        fontSize = OverviewWidgetLayoutSpec.HERO_LABEL_SP.sp,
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

        // Small figures: Checking/Cards/Debts drop before Net balance (Net balance goes last)
        if (tier.showNetBalance) {
            if (tier.showAccountFigures) {
                val tileTextWidthDp = ((innerWidthDp - OverviewWidgetLayoutSpec.METRIC_TILE_GAP_DP) / 2f) -
                    (2f * OverviewWidgetLayoutSpec.METRIC_TILE_HPAD_DP)
                Spacer(modifier = GlanceModifier.height(OverviewWidgetLayoutSpec.SECTION_GAP_DP.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    WidgetMetricTile(
                        label = "Net balance",
                        value = presentation.netBalanceText,
                        valueColor = if (presentation.netBalanceIsNegative) WidgetRose else WidgetTextPrimary,
                        description = presentation.netBalanceContentDescription,
                        availableTextWidthDp = tileTextWidthDp,
                        fontScale = fontScale,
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
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
                Spacer(modifier = GlanceModifier.height(OverviewWidgetLayoutSpec.SECTION_GAP_DP.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    WidgetMetricTile(
                        label = "Cards owed",
                        value = presentation.cardsOwedText,
                        valueColor = WidgetTextPrimary,
                        description = presentation.cardsOwedContentDescription,
                        availableTextWidthDp = tileTextWidthDp,
                        fontScale = fontScale,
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
                        modifier = GlanceModifier.defaultWeight()
                    )
                }
            } else {
                // Compact 4x2: Checking/Cards/Debts dropped, Net balance stays in a 1-line bar
                Spacer(modifier = GlanceModifier.height(OverviewWidgetLayoutSpec.COMPACT_GAP_DP.dp))
                val netValueSp = WidgetTextSizing.fitMonospaceSp(
                    textLength = presentation.netBalanceText.length,
                    availableWidthDp = (innerWidthDp - 96f).coerceAtLeast(80f),
                    maxSp = OverviewWidgetLayoutSpec.COMPACT_NET_BAR_SP,
                    minSp = OverviewWidgetLayoutSpec.METRIC_VALUE_MIN_SP,
                    fontScale = fontScale
                )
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

        // This month's money in and out (single compact row, dropped before small figures)
        if (tier.showInOut) {
            Spacer(modifier = GlanceModifier.height(OverviewWidgetLayoutSpec.SECTION_GAP_DP.dp))
            val halfInnerWidth = ((innerWidthDp - 2f * OverviewWidgetLayoutSpec.IN_OUT_HPAD_DP - 6f) / 2f)
                .coerceAtLeast(70f)
            val inAmountSp = WidgetTextSizing.fitMonospaceSp(
                textLength = presentation.monthInText.length,
                availableWidthDp = (halfInnerWidth - 20f * fontScale).coerceAtLeast(48f),
                maxSp = OverviewWidgetLayoutSpec.IN_OUT_VALUE_MAX_SP,
                minSp = OverviewWidgetLayoutSpec.IN_OUT_VALUE_MIN_SP,
                fontScale = fontScale
            )
            val outAmountSp = WidgetTextSizing.fitMonospaceSp(
                textLength = presentation.monthOutText.length,
                availableWidthDp = (halfInnerWidth - 26f * fontScale).coerceAtLeast(48f),
                maxSp = OverviewWidgetLayoutSpec.IN_OUT_VALUE_MAX_SP,
                minSp = OverviewWidgetLayoutSpec.IN_OUT_VALUE_MIN_SP,
                fontScale = fontScale
            )
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(ImageProvider(R.drawable.widget_tile_dark))
                    .cornerRadius(10.dp)
                    .padding(
                        horizontal = OverviewWidgetLayoutSpec.IN_OUT_HPAD_DP.dp,
                        vertical = OverviewWidgetLayoutSpec.IN_OUT_VPAD_DP.dp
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
                            fontSize = OverviewWidgetLayoutSpec.IN_OUT_LABEL_SP.sp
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
                            fontSize = OverviewWidgetLayoutSpec.IN_OUT_LABEL_SP.sp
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

        // Next 2 unpaid bills across month boundaries (dropped first when shorter)
        if (tier.showBills) {
            Spacer(modifier = GlanceModifier.height(OverviewWidgetLayoutSpec.SECTION_GAP_DP.dp))
            if (presentation.bills.isEmpty()) {
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .background(ImageProvider(R.drawable.widget_tile_dark))
                        .cornerRadius(10.dp)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "No upcoming unpaid bills",
                        style = TextStyle(
                            color = WidgetTextSecondary,
                            fontSize = OverviewWidgetLayoutSpec.BILL_NAME_SP.sp
                        ),
                        maxLines = 1
                    )
                }
            } else {
                val billRowHeight = OverviewWidgetLayoutSpec.billRowHeightDp(fontScale).dp
                Column(modifier = GlanceModifier.fillMaxWidth()) {
                    presentation.bills.forEachIndexed { index, bill ->
                        if (index > 0) {
                            Spacer(modifier = GlanceModifier.height(OverviewWidgetLayoutSpec.SECTION_GAP_DP.dp))
                        }
                        val billDest = WidgetIntents.destinationForBill(bill.isSubscription)
                        val billAction = actionStartActivity(
                            WidgetIntents.createLaunchIntent(context, billDest)
                        )
                        val billAmountSp = WidgetTextSizing.fitMonospaceSp(
                            textLength = bill.amountText.length,
                            availableWidthDp = (innerWidthDp * 0.45f).coerceAtLeast(80f),
                            maxSp = OverviewWidgetLayoutSpec.BILL_AMOUNT_MAX_SP,
                            minSp = OverviewWidgetLayoutSpec.BILL_AMOUNT_MIN_SP,
                            fontScale = fontScale
                        )
                        Row(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .height(billRowHeight)
                                .background(ImageProvider(R.drawable.widget_tile_dark))
                                .cornerRadius(10.dp)
                                .clickable(billAction)
                                .semantics { contentDescription = bill.contentDescription }
                                .padding(horizontal = OverviewWidgetLayoutSpec.BILL_ROW_HPAD_DP.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = GlanceModifier.defaultWeight()) {
                                Text(
                                    text = bill.name,
                                    style = TextStyle(
                                        color = WidgetTextPrimary,
                                        fontSize = OverviewWidgetLayoutSpec.BILL_NAME_SP.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 1
                                )
                                Text(
                                    text = bill.dateLabel,
                                    style = TextStyle(
                                        color = WidgetTextMuted,
                                        fontSize = OverviewWidgetLayoutSpec.BILL_DATE_SP.sp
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
}

@Composable
private fun WidgetHeaderIconButton(
    iconRes: Int,
    backgroundRes: Int,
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
                .size(32.dp)
                .background(ImageProvider(backgroundRes))
                .cornerRadius(999.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                provider = ImageProvider(iconRes),
                contentDescription = description,
                modifier = GlanceModifier.size(16.dp)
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
    modifier: GlanceModifier = GlanceModifier
) {
    val valueFontSize = WidgetTextSizing.fitMonospaceSp(
        textLength = value.length,
        availableWidthDp = availableTextWidthDp,
        maxSp = OverviewWidgetLayoutSpec.METRIC_VALUE_MAX_SP,
        minSp = OverviewWidgetLayoutSpec.METRIC_VALUE_MIN_SP,
        fontScale = fontScale
    )
    Column(
        modifier = modifier
            .background(ImageProvider(R.drawable.widget_tile_dark))
            .cornerRadius(10.dp)
            .semantics { contentDescription = description }
            .padding(
                horizontal = OverviewWidgetLayoutSpec.METRIC_TILE_HPAD_DP.dp,
                vertical = OverviewWidgetLayoutSpec.METRIC_TILE_VPAD_DP.dp
            )
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = WidgetTextSecondary,
                fontSize = OverviewWidgetLayoutSpec.METRIC_LABEL_SP.sp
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
