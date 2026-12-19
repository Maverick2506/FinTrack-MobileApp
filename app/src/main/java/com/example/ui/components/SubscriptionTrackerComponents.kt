package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.domain.Categories
import com.example.domain.FormatUtils
import com.example.domain.SubscriptionCategoryCost
import com.example.domain.SubscriptionSummary
import com.example.domain.TrackedSubscription
import com.example.ui.theme.Amber300
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Sky300
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Violet300
import com.example.ui.theme.Violet400
import com.example.ui.theme.VioletSurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import kotlin.math.roundToInt

/**
 * Obsidian hero card displaying normalized monthly & annual subscription cost,
 * 7-day renewal exposure, daily burn rate, and an animated Canvas category breakdown bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthlySubscriptionCostCard(
    summary: SubscriptionSummary,
    modifier: Modifier = Modifier
) {
    GlassPanel(
        modifier = modifier.fillMaxWidth(),
        borderColor = Violet400.copy(alpha = 0.28f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("NORMALIZED MONTHLY COST", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                Spacer(Modifier.height(4.dp))
                AnimatedCurrencyText(
                    amount = summary.totalMonthlyCost,
                    color = Zinc100,
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    showCents = true
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${FormatUtils.formatCurrency(summary.totalAnnualCost, false)}/yr · ${FormatUtils.formatCurrency(summary.dailyAverageCost)}/day across ${summary.activeSubscriptions.size} active",
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc400
                )
            }

            if (summary.renewalAlerts.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(AmberSurface)
                        .border(1.dp, AmberBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = Amber400,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${summary.renewalAlerts.size} soon",
                        style = MaterialTheme.typography.labelSmall,
                        color = Amber300,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Due Next 7d / Due Next 30d quick exposure chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExposureMiniTile(
                label = "NEXT 7 DAYS",
                amount = summary.dueNext7DaysAmount,
                sub = "${summary.dueNext7DaysCount} renewal${if (summary.dueNext7DaysCount == 1) "" else "s"}",
                accent = if (summary.dueNext7DaysCount > 0) Amber400 else Zinc400,
                modifier = Modifier.weight(1f)
            )
            ExposureMiniTile(
                label = "NEXT 30 DAYS",
                amount = summary.dueNext30DaysAmount,
                sub = "${summary.dueNext30DaysCount} renewal${if (summary.dueNext30DaysCount == 1) "" else "s"}",
                accent = Sky300,
                modifier = Modifier.weight(1f)
            )
        }

        if (summary.categoryBreakdown.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text("MONTHLY COST BY CATEGORY", style = MaterialTheme.typography.labelSmall, color = Zinc500)
            Spacer(Modifier.height(8.dp))
            SubscriptionCategoryStrip(breakdown = summary.categoryBreakdown)
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                summary.categoryBreakdown.forEach { cat ->
                    val style = Categories.styleFor(cat.category)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Zinc950.copy(alpha = 0.72f))
                            .border(1.dp, GlassBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(style.tint)
                        )
                        Text(
                            text = cat.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = Zinc400
                        )
                        Text(
                            text = FormatUtils.formatCurrency(cat.monthlyCost, false),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = Zinc100,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExposureMiniTile(
    label: String,
    amount: Double,
    sub: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Zinc950.copy(alpha = 0.72f))
            .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Zinc500)
            AnimatedCurrencyText(
                amount = amount,
                color = accent,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                showCents = true
            )
            Text(sub, style = MaterialTheme.typography.labelSmall, color = Zinc400)
        }
    }
}

@Composable
private fun SubscriptionCategoryStrip(breakdown: List<SubscriptionCategoryCost>) {
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }

    val animScale by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 620, easing = FastOutSlowInEasing),
        label = "sub_category_strip"
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(999.dp))
    ) {
        drawRoundRect(
            color = Zinc800,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
        )
        var startX = 0f
        val gapPx = 2.dp.toPx()
        breakdown.forEach { cat ->
            val segW = size.width * cat.share * animScale
            if (segW > 1f) {
                val color = Categories.styleFor(cat.category).tint
                drawRect(
                    color = color,
                    topLeft = Offset(startX, 0f),
                    size = Size((segW - gapPx).coerceAtLeast(1f), size.height)
                )
                startX += segW
            }
        }
    }
}

/**
 * Interactive card for a single tracked recurring subscription with billing cycle progress bar,
 * renewal alert countdown pill, normalized monthly cost, and edit/cancel actions.
 */
@Composable
fun TrackedSubscriptionCard(
    item: TrackedSubscription,
    onEdit: () -> Unit,
    onMarkPaid: (() -> Unit)?,
    onRequestCancel: () -> Unit,
    editLabel: String? = null
) {
    val sub = item.transaction
    val (cycleFg, cycleBg) = when (sub.recurrence) {
        Recurrence.WEEKLY -> Amber300 to AmberSurface
        Recurrence.BI_WEEKLY -> Sky300 to SkySurface
        Recurrence.MONTHLY -> Violet300 to VioletSurface
        Recurrence.YEARLY -> Emerald400 to EmeraldSurface
        Recurrence.NONE -> Zinc400 to Zinc900
    }

    val barColor = when {
        item.isOverdue -> Rose400
        item.isWithinAlertWindow -> Amber400
        else -> cycleFg
    }

    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("subscription_card_${sub.id}"),
        borderColor = when {
            item.isOverdue -> RoseBorder
            item.isWithinAlertWindow -> AmberBorder
            else -> GlassBorder
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            CategoryIconBadge(category = sub.category, type = sub.type, size = 42.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = sub.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Zinc100,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = sub.recurrence.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = cycleFg,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(cycleBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${sub.accountName} · ${sub.category}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc400,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                MoneyText(
                    text = FormatUtils.formatCurrency(sub.amount),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Zinc100
                )
                Text(
                    text = "${FormatUtils.formatCurrency(item.monthlyEquivalent)}/mo",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = Zinc400
                )
            }
        }

        // Renewal Cycle Countdown Bar
        Spacer(Modifier.height(12.dp))
        FinTrackProgressBar(
            progress = item.cycleProgress,
            color = barColor,
            height = 5.dp
        )
        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val days = item.daysUntilRenewal
            val dateStr = item.nextRenewalDate?.let { FormatUtils.formatShortDate(it.toString()) }
                ?: FormatUtils.formatShortDate(sub.date)

            val (statusCopy, statusFg, statusBg) = when {
                !sub.hasScheduledCharge && dateStr.isBlank() -> Triple("Not scheduled", Zinc400, Zinc800)
                !sub.hasScheduledCharge && days == 0 -> Triple("Est. today (not scheduled)", Amber300, AmberSurface)
                !sub.hasScheduledCharge && days != null -> Triple("Est. $dateStr (in ${days}d)", Zinc400, Zinc950)
                !sub.hasScheduledCharge -> Triple("Est. $dateStr", Zinc400, Zinc800)
                days == null -> Triple(if (dateStr.isNotBlank()) "Next: $dateStr" else "No renewal date", Zinc400, Zinc800)
                days < 0 -> Triple("Overdue ${-days}d · $dateStr", Rose400, RoseSurface)
                days == 0 -> Triple("Renews today", Amber300, AmberSurface)
                days == 1 -> Triple("Renews tomorrow · $dateStr", Amber300, AmberSurface)
                item.isWithinAlertWindow -> Triple("Renews in ${days}d · $dateStr", Sky300, SkySurface)
                else -> Triple("Renews $dateStr (in ${days}d)", Zinc400, Zinc950)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(statusBg)
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = statusFg,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = statusCopy,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusFg,
                    fontWeight = if (item.isWithinAlertWindow || item.isOverdue) FontWeight.SemiBold else FontWeight.Normal
                )
            }

            Text(
                text = "${(item.shareOfMonthlyTotal * 100f).roundToInt()}% of subs",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = Zinc500
            )
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = GlassBorder)
        Spacer(Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Annualized: ${FormatUtils.formatCurrency(item.annualEquivalent, false)}/yr",
                style = MaterialTheme.typography.labelSmall,
                color = Zinc500
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onMarkPaid != null) {
                    IconButton(
                        onClick = onMarkPaid,
                        modifier = Modifier.testTag("subscription_mark_paid_${sub.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Mark ${sub.name} paid",
                            tint = Emerald400,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                if (editLabel != null) {
                    TextButton(
                        onClick = onEdit,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("subscription_edit_${sub.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = Sky300,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = editLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = Sky300
                        )
                    }
                } else {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("subscription_edit_${sub.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit ${sub.name}",
                            tint = Zinc400,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onRequestCancel,
                    modifier = Modifier.testTag("subscription_cancel_${sub.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Cancel,
                        contentDescription = "Cancel ${sub.name} subscription",
                        tint = Rose400,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * 30-day renewal schedule list rendered inside the Renewal Alerts tab.
 */
@Composable
fun RenewalTimelineCard(
    upcoming: List<TrackedSubscription>,
    onMarkPaid: (String) -> Unit,
    resolveMarkPaidId: (Transaction) -> String? = { tx ->
        if (!tx.isPaid && tx.hasScheduledCharge) (tx.nextTransactionId ?: tx.id) else null
    }
) {
    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("UPCOMING RENEWALS", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                Text("Next 30 Days Schedule", style = MaterialTheme.typography.titleMedium, color = Zinc100)
            }
            Text(
                text = "${upcoming.size} due",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = Emerald400,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(EmeraldSurface)
                    .border(1.dp, EmeraldBorder, RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }

        Spacer(Modifier.height(12.dp))

        if (upcoming.isEmpty()) {
            Text(
                text = "No subscriptions are scheduled to renew in the next 30 days.",
                style = MaterialTheme.typography.bodySmall,
                color = Zinc400
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                upcoming.forEach { item ->
                    val tx = item.transaction
                    val days = item.daysUntilRenewal ?: 0
                    val urgencyColor = when {
                        days < 0 -> Rose400
                        days <= 1 -> Amber400
                        days <= 7 -> Sky300
                        else -> Zinc400
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Zinc950.copy(alpha = 0.72f))
                            .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(urgencyColor)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tx.name, style = MaterialTheme.typography.titleSmall, color = Zinc100)
                            val dateStr = item.nextRenewalDate?.let { FormatUtils.formatShortDate(it.toString()) }
                                ?: FormatUtils.formatShortDate(tx.date)
                            val countdown = when {
                                days < 0 -> "Overdue ${-days}d"
                                days == 0 -> "Due today"
                                days == 1 -> "Tomorrow"
                                else -> "In ${days}d"
                            }
                            Text(
                                text = "$countdown · $dateStr · ${tx.accountName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = urgencyColor
                            )
                        }
                        MoneyText(
                            text = FormatUtils.formatCurrency(tx.amount),
                            style = MaterialTheme.typography.titleSmall,
                            color = Zinc100
                        )
                        val markPaidId = resolveMarkPaidId(tx)
                        if (markPaidId != null) {
                            IconButton(onClick = { onMarkPaid(markPaidId) }) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = "Mark ${tx.name} paid",
                                    tint = Emerald400,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
