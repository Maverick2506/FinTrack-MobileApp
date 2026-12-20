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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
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

class FinTrackSafeToSpendWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = WidgetSnapshotStore.getInstance(context)
        store.reloadFromDisk()

        provideContent {
            val snapshot by store.snapshotFlow.collectAsState()
            val presentation = remember(snapshot) {
                WidgetPresentationMapper.buildSafeToSpend(snapshot)
            }
            SafeToSpendWidgetContent(presentation = presentation)
        }
    }
}

class FinTrackSafeToSpendWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FinTrackSafeToSpendWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        if (!SecureAuthStore(context.applicationContext).getToken().isNullOrBlank()) {
            WidgetRefreshWorker.schedulePeriodic(context)
        }
    }
}

private val SafeTextPrimary = ColorProvider(Color(0xFFF4F4F5))
private val SafeTextSecondary = ColorProvider(Color(0xFFA1A1AA))
private val SafeTextDark = ColorProvider(Color(0xFF09090B))
private val SafeEmerald = ColorProvider(Color(0xFF34D399))
private val SafeRose = ColorProvider(Color(0xFFFB7185))

@Composable
private fun SafeToSpendWidgetContent(presentation: SafeToSpendWidgetPresentation) {
    val context = LocalContext.current
    val size = LocalSize.current
    val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1.0f)
    val metrics = SafeToSpendWidgetLayoutSpec.resolve(
        widthDp = size.width.value,
        heightDp = size.height.value,
        fontScale = fontScale,
        amountLength = presentation.safeToSpendText.length,
        netBalanceLength = presentation.netBalanceText.length
    )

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
            .semantics { contentDescription = presentation.widgetContentDescription }
            .padding(
                horizontal = metrics.horizontalPaddingDp.dp,
                vertical = metrics.verticalPaddingDp.dp
            )
    ) {
        if (presentation.status != WidgetStatus.READY) {
            Box(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = presentation.statusMessage.orEmpty(),
                    style = TextStyle(
                        color = SafeTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
            return@Column
        }

        // Vertically centre the hero group in the space above the Add button
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight(),
            contentAlignment = Alignment.CenterStart
        ) {
            Column(modifier = GlanceModifier.fillMaxWidth()) {
                Text(
                    text = "Safe to spend",
                    style = TextStyle(
                        color = SafeTextSecondary,
                        fontSize = metrics.labelSp.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(top = metrics.innerLineGapDp.dp)
                ) {
                    Text(
                        text = presentation.safeToSpendText,
                        style = TextStyle(
                            color = if (presentation.safeToSpendIsLow) SafeRose else SafeTextPrimary,
                            fontSize = metrics.amountSp.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    )
                }
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(top = metrics.innerLineGapDp.dp)
                ) {
                    Text(
                        text = presentation.untilDateText,
                        style = TextStyle(
                            color = if (presentation.safeToSpendIsLow) SafeRose else SafeEmerald,
                            fontSize = metrics.untilSp.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                }

                if (metrics.showNetBalance) {
                    Box(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .padding(top = metrics.netBalanceTopGapDp.dp)
                    ) {
                        Row(
                            modifier = GlanceModifier
                                .fillMaxWidth()
                                .semantics { contentDescription = presentation.netBalanceContentDescription },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = metrics.netBalanceLabelText,
                                style = TextStyle(
                                    color = SafeTextSecondary,
                                    fontSize = metrics.netBalanceLabelSp.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1,
                                modifier = GlanceModifier.defaultWeight()
                            )
                            Spacer(modifier = GlanceModifier.width(SafeToSpendWidgetLayoutSpec.NET_ROW_INLINE_GAP_DP.dp))
                            Text(
                                text = presentation.netBalanceText,
                                style = TextStyle(
                                    color = if (presentation.netBalanceIsNegative) SafeRose else SafeTextPrimary,
                                    fontSize = metrics.netBalanceAmountSp.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = GlanceModifier.height(metrics.topBottomGapDp.dp))

        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(metrics.addButtonHeightDp.dp)
                .background(ImageProvider(R.drawable.widget_pill_emerald))
                .cornerRadius(999.dp)
                .clickable(openQuickAddAction)
                .semantics { contentDescription = presentation.addButtonContentDescription },
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_widget_add),
                contentDescription = null,
                modifier = GlanceModifier.size(16.dp)
            )
            Spacer(modifier = GlanceModifier.width(4.dp))
            Text(
                text = "Add",
                style = TextStyle(
                    color = SafeTextDark,
                    fontSize = metrics.addButtonTextSp.sp,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1
            )
        }
    }
}
