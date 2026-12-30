package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Transaction
import com.example.domain.CategoryRolloverItem
import com.example.domain.FormatUtils
import com.example.domain.PaychequeCyclePlan
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Sky400
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Violet400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc950
import kotlin.math.max

private data class SplitPreset(
    val label: String,
    val needs: Int,
    val wants: Int,
    val savings: Int
)

private val SPLIT_PRESETS = listOf(
    SplitPreset("50 / 30 / 20", 50, 30, 20),
    SplitPreset("60 / 20 / 20", 60, 20, 20),
    SplitPreset("70 / 15 / 15", 70, 15, 15),
    SplitPreset("40 / 30 / 30", 40, 30, 30)
)

@Composable
fun PaychequeCycleHeroCard(
    plan: PaychequeCyclePlan,
    onToggleRollover: (Boolean) -> Unit,
    onEditPaySchedule: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isHealthy = plan.safeDiscretionaryLeft >= 0.0
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(plan) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
    }

    GlassPanel(
        modifier = modifier.fillMaxWidth(),
        borderColor = if (isHealthy) EmeraldBorder else RoseBorder
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PAYCHEQUE CYCLE · ${plan.cadenceLabel.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc400
                )
                Text(
                    text = "${FormatUtils.formatShortDate(plan.cycleStart.toString())} – ${FormatUtils.formatShortDate(plan.cycleEnd.toString())} · ${plan.daysRemaining}d left",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sky400
                )
            }
            if (!plan.usingRealPaycheques) {
                TextButton(
                    onClick = onEditPaySchedule,
                    modifier = Modifier.testTag("paycheque_edit_schedule_button")
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, tint = Emerald400, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (plan.isPayConfigured) "Edit Pay" else "Set Pay",
                        style = MaterialTheme.typography.labelMedium,
                        color = Emerald400
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Text("Safe Discretionary Left", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                AnimatedCurrencyText(
                    amount = plan.safeDiscretionaryLeft,
                    color = if (isHealthy) Emerald400 else Rose400,
                    style = MaterialTheme.typography.displaySmall,
                    showCents = false
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Cycle Pool", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                MoneyText(
                    text = FormatUtils.formatCurrency(plan.effectiveCyclePool, false),
                    color = Zinc100,
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        // Animated Segmented Paycheque Allocation Bar
        val segments = remember(plan) {
            val base = max(plan.effectiveCyclePool, 1.0)
            listOf(
                Triple("Bills Due", plan.unpaidBillsRemainingTotal, Amber400),
                Triple("Spent", plan.spentSoFarTotal, Rose400),
                Triple("Savings", plan.plannedSavingsTarget, Violet400),
                Triple("Left", max(0.0, plan.safeDiscretionaryLeft), Emerald400)
            ).filter { it.second > 0.0 }
                .let { list ->
                    val sum = list.sumOf { it.second }.coerceAtLeast(base)
                    list.map { Triple(it.first, (it.second / sum).toFloat(), it.third) }
                }
        }

        if (segments.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .clip(RoundedCornerShape(999.dp))
            ) {
                val gap = 3.dp.toPx()
                val usableW = (size.width - gap * (segments.size - 1)).coerceAtLeast(1f)
                var x = 0f
                val p = reveal.value.coerceIn(0f, 1f)
                segments.forEach { (_, frac, color) ->
                    val w = (usableW * frac * p).coerceAtLeast(2.dp.toPx())
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, 0f),
                        size = Size(w, size.height),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    x += w + gap
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AllocationLegendDot("Bills", plan.unpaidBillsRemainingTotal, Amber400)
                AllocationLegendDot("Spent", plan.spentSoFarTotal, Rose400)
                AllocationLegendDot("Save", plan.plannedSavingsTarget, Violet400)
                AllocationLegendDot("Left", max(0.0, plan.safeDiscretionaryLeft), Emerald400)
            }
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = GlassBorder)
        Spacer(Modifier.height(8.dp))

        // Rollover Switch Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Budget Rollover",
                        style = MaterialTheme.typography.titleSmall,
                        color = Zinc100
                    )
                    val deltaPositive = plan.totalRolloverDelta >= 0.0
                    Text(
                        text = if (plan.rolloverEnabled) {
                            "${FormatUtils.formatSignedCurrency(plan.totalRolloverDelta, false)} carried in"
                        } else {
                            "Paused"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            !plan.rolloverEnabled -> Zinc500
                            deltaPositive -> Emerald400
                            else -> Rose400
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                when {
                                    !plan.rolloverEnabled -> Zinc850
                                    deltaPositive -> EmeraldSurface
                                    else -> RoseSurface
                                }
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = "Carry unused surplus or overspend from prior paycheque",
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc500
                )
            }
            Switch(
                checked = plan.rolloverEnabled,
                onCheckedChange = onToggleRollover,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Zinc950,
                    checkedTrackColor = Emerald400,
                    uncheckedThumbColor = Zinc400,
                    uncheckedTrackColor = Zinc800
                ),
                modifier = Modifier.testTag("paycheque_rollover_switch")
            )
        }
    }
}

@Composable
private fun AllocationLegendDot(label: String, amount: Double, color: Color) {
    Column(horizontalAlignment = Alignment.Start) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
            Text(label, style = MaterialTheme.typography.labelSmall, color = Zinc500)
        }
        MoneyText(
            text = FormatUtils.formatCurrency(amount, false),
            color = Zinc300,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
fun PaychequeAllocationHelperCard(
    plan: PaychequeCyclePlan,
    onSelectSplit: (needs: Int, wants: Int, savings: Int) -> Unit,
    onEditTransaction: (Transaction) -> Unit,
    onMarkPaid: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassPanel(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "PAYCHEQUE ALLOCATION HELPER",
            style = MaterialTheme.typography.labelSmall,
            color = Zinc400
        )
        Text(
            text = "Choose your Needs / Wants / Savings split for each paycheque",
            style = MaterialTheme.typography.bodySmall,
            color = Zinc500
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SPLIT_PRESETS.forEach { preset ->
                val isSelected = plan.needsPercent == preset.needs &&
                    plan.wantsPercent == preset.wants &&
                    plan.savingsPercent == preset.savings
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectSplit(preset.needs, preset.wants, preset.savings) },
                    label = { Text(preset.label, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Zinc100,
                        selectedLabelColor = Zinc950,
                        containerColor = Zinc850,
                        labelColor = Zinc400
                    ),
                    modifier = Modifier.testTag("paycheque_split_${preset.needs}_${preset.wants}_${preset.savings}")
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Three Allocation Target Buckets
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AllocationBucketRow(
                title = "Needs & Bills (${plan.needsPercent}%)",
                target = plan.plannedNeedsTarget,
                actual = plan.committedBillsTotal,
                actualLabel = "Committed",
                barColor = Amber400
            )
            AllocationBucketRow(
                title = "Wants & Flexible (${plan.wantsPercent}%)",
                target = plan.plannedWantsTarget,
                actual = max(0.0, plan.spentSoFarTotal - (plan.committedBillsTotal - plan.unpaidBillsRemainingTotal)),
                actualLabel = "Flexible spend",
                barColor = Sky400
            )
            AllocationBucketRow(
                title = "Savings & Debt Paydown (${plan.savingsPercent}%)",
                target = plan.plannedSavingsTarget,
                actual = max(0.0, plan.safeDiscretionaryLeft + plan.plannedSavingsTarget).coerceAtMost(plan.plannedSavingsTarget),
                actualLabel = "Available to allocate",
                barColor = Violet400
            )
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = GlassBorder)
        Spacer(Modifier.height(10.dp))

        // Bills Due Before Next Payday
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "BILLS DUE THIS PAYCHEQUE",
                style = MaterialTheme.typography.labelSmall,
                color = Zinc400
            )
            Text(
                text = "Next pay ${FormatUtils.formatShortDate(plan.nextPayday.toString())}",
                style = MaterialTheme.typography.labelSmall,
                color = Emerald400
            )
        }
        Spacer(Modifier.height(6.dp))

        if (plan.cycleBillEvents.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.EventAvailable, contentDescription = null, tint = Emerald400, modifier = Modifier.size(18.dp))
                Text(
                    text = "No unpaid bills or card due dates before your next paycheque.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc400
                )
            }
        } else {
            plan.cycleBillEvents.forEachIndexed { idx, ev ->
                CalendarEventRow(
                    event = ev,
                    onEditTransaction = onEditTransaction,
                    onMarkPaid = onMarkPaid,
                    showDateSub = true
                )
                if (idx < plan.cycleBillEvents.lastIndex) HorizontalDivider(color = GlassBorder)
            }
        }
    }
}

@Composable
private fun AllocationBucketRow(
    title: String,
    target: Double,
    actual: Double,
    actualLabel: String,
    barColor: Color
) {
    val ratio = if (target > 0.0) (actual / target).toFloat().coerceIn(0f, 1f) else 0f
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Zinc100)
            MoneyText(
                text = FormatUtils.formatCurrency(target, false),
                color = barColor,
                style = MaterialTheme.typography.labelLarge
            )
        }
        FinTrackProgressBar(progress = ratio, color = barColor)
        Text(
            text = "$actualLabel: ${FormatUtils.formatCurrency(actual, false)} of ${FormatUtils.formatCurrency(target, false)}",
            style = MaterialTheme.typography.labelSmall,
            color = Zinc500
        )
    }
}

@Composable
fun CategoryRolloverListCard(
    rollovers: List<CategoryRolloverItem>,
    rolloverEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    GlassPanel(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CATEGORY ROLLOVER ENVELOPES",
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc400
                )
                Text(
                    text = "Monthly budgets scaled to this paycheque cycle",
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc500
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (rollovers.isEmpty()) {
            Text(
                text = "Set monthly category budgets in Analytics → Budgets to track paycheque-to-paycheque rollover envelopes.",
                style = MaterialTheme.typography.bodySmall,
                color = Zinc400
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rollovers.forEachIndexed { idx, item ->
                    val pct = if (item.effectiveCycleLimit > 0.0) {
                        (item.currentCycleSpent / item.effectiveCycleLimit).toFloat().coerceIn(0f, 1f)
                    } else 1f
                    val isOver = item.remainingInCycle < 0.0
                    val barColor = when {
                        isOver -> Rose400
                        pct >= 0.8f -> Amber400
                        else -> Emerald400
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = item.category,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Zinc100,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (rolloverEnabled && kotlin.math.abs(item.rolloverDelta) >= 1.0) {
                                    val pos = item.rolloverDelta >= 0.0
                                    Text(
                                        text = "${FormatUtils.formatSignedCurrency(item.rolloverDelta, false)} roll",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (pos) Emerald400 else Rose400,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(if (pos) EmeraldSurface else RoseSurface)
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            MoneyText(
                                text = "${FormatUtils.formatCurrency(item.remainingInCycle, false)} left",
                                color = if (isOver) Rose400 else Emerald400,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        FinTrackProgressBar(progress = pct, color = barColor)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Spent ${FormatUtils.formatCurrency(item.currentCycleSpent, false)} of ${FormatUtils.formatCurrency(item.effectiveCycleLimit, false)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc500
                            )
                            Text(
                                text = "Base ${FormatUtils.formatCurrency(item.cycleBaseLimit, false)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc500
                            )
                        }
                    }

                    if (idx < rollovers.lastIndex) {
                        HorizontalDivider(color = GlassBorder)
                    }
                }
            }
        }
    }
}
