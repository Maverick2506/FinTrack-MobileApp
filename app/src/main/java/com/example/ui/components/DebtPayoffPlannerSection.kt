package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CreditCard
import com.example.data.model.Debt
import com.example.domain.DebtMath
import com.example.domain.DebtSimulationDetail
import com.example.domain.FormatUtils
import com.example.domain.PayoffStrategy
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Sky300
import com.example.ui.theme.Sky400
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc950
import kotlin.math.roundToInt

private val EXTRA_PRESETS = listOf(0.0, 100.0, 250.0, 500.0, 1000.0)
private val LUMP_SUM_PRESETS = listOf(0.0, 500.0, 1000.0, 2500.0)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebtPayoffPlannerSection(
    activeDebts: List<Debt>,
    creditCards: List<CreditCard>,
    strategy: PayoffStrategy,
    onSelectStrategy: (PayoffStrategy) -> Unit,
    modifier: Modifier = Modifier
) {
    var extraMonthly by remember { mutableDoubleStateOf(200.0) }
    var lumpSum by remember { mutableDoubleStateOf(0.0) }
    var includeCards by remember { mutableStateOf(activeDebts.isEmpty() && creditCards.any { it.currentBalance > 0.0 }) }
    var showCustomExtraDialog by remember { mutableStateOf(false) }
    var showCustomLumpDialog by remember { mutableStateOf(false) }
    var showSchedule by remember { mutableStateOf(false) }
    var showMilestonesOnly by remember { mutableStateOf(false) }

    val cardsWithBalance = remember(creditCards) { creditCards.filter { it.currentBalance > 0.0 } }
    val cardDebts = remember(cardsWithBalance) { DebtMath.creditCardsAsDebts(cardsWithBalance) }
    val plannedLiabilities = remember(activeDebts, cardDebts, includeCards) {
        val normalizedDebts = activeDebts.map { it.copy(totalRemaining = maxOf(0.0, it.totalRemaining)) }
        if (includeCards) normalizedDebts + cardDebts else normalizedDebts
    }

    val comparison = remember(plannedLiabilities, extraMonthly, lumpSum, strategy) {
        DebtMath.compareAllStrategies(
            debts = plannedLiabilities,
            extraPerMonth = extraMonthly,
            selectedStrategy = strategy,
            lumpSum = lumpSum
        )
    }

    val totalMinimums = remember(plannedLiabilities) {
        plannedLiabilities.sumOf { DebtMath.normalizeMonthlyPayment(it.monthlyPayment, it.paymentFrequency) }
    }
    val activeAccent = if (strategy == PayoffStrategy.AVALANCHE) Emerald400 else Sky400

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Head-to-Head Strategy Selector (Avalanche vs. Snowball)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StrategyComparisonCard(
                strategy = PayoffStrategy.AVALANCHE,
                icon = Icons.Outlined.Bolt,
                accentColor = Emerald400,
                accentSurface = EmeraldSurface,
                accentBorder = EmeraldBorder,
                selected = strategy == PayoffStrategy.AVALANCHE,
                debtFreeDate = comparison.avalanche.debtFreeDate?.let { FormatUtils.formatMonthYear(it) } ?: "30+ yrs",
                months = comparison.avalanche.debtFreeMonth,
                totalInterest = comparison.avalanche.totalInterest,
                badgeText = if (comparison.avalancheInterestAdvantage >= 5.0) {
                    "Saves ${FormatUtils.formatCurrency(comparison.avalancheInterestAdvantage, false)} less int."
                } else {
                    "Lowest interest"
                },
                onClick = { onSelectStrategy(PayoffStrategy.AVALANCHE) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("strategy_card_avalanche")
            )

            StrategyComparisonCard(
                strategy = PayoffStrategy.SNOWBALL,
                icon = Icons.Outlined.AcUnit,
                accentColor = Sky400,
                accentSurface = SkySurface,
                accentBorder = Sky400.copy(alpha = 0.4f),
                selected = strategy == PayoffStrategy.SNOWBALL,
                debtFreeDate = comparison.snowball.debtFreeDate?.let { FormatUtils.formatMonthYear(it) } ?: "30+ yrs",
                months = comparison.snowball.debtFreeMonth,
                totalInterest = comparison.snowball.totalInterest,
                badgeText = if (comparison.snowballFirstWinMonthsEarlier > 0) {
                    "1st win ${comparison.snowballFirstWinMonthsEarlier} mo sooner"
                } else if (comparison.snowball.firstPayoffMonth != null) {
                    "1st win in ${comparison.snowball.firstPayoffMonth} mo"
                } else {
                    "Quickest wins"
                },
                onClick = { onSelectStrategy(PayoffStrategy.SNOWBALL) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("strategy_card_snowball")
            )
        }

        // 2. Calculator Controls (Extra Monthly, One-Time Lump Sum, Include Cards)
        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("EXTRA MONTHLY PAYMENT", style = MaterialTheme.typography.labelSmall, color = Zinc400)
                    Text(
                        text = "Total budget ${FormatUtils.formatCurrency(totalMinimums + extraMonthly, false)}/mo",
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc500
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MoneyText(
                        text = "+${FormatUtils.formatCurrency(extraMonthly, false)}/mo",
                        color = activeAccent,
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(
                        onClick = { showCustomExtraDialog = true },
                        modifier = Modifier.testTag("planner_custom_extra_button")
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Set exact extra payment", tint = Zinc400, modifier = Modifier.size(15.dp))
                    }
                }
            }

            Slider(
                value = extraMonthly.toFloat().coerceIn(0f, 1500f),
                onValueChange = { extraMonthly = ((it / 25f).roundToInt() * 25).toDouble() },
                valueRange = 0f..1500f,
                colors = SliderDefaults.colors(
                    thumbColor = activeAccent,
                    activeTrackColor = activeAccent,
                    inactiveTrackColor = Zinc800
                ),
                modifier = Modifier.testTag("planner_extra_slider")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                EXTRA_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = extraMonthly == preset,
                        onClick = { extraMonthly = preset },
                        label = {
                            Text(
                                text = if (preset == 0.0) "$0" else "+$${preset.toInt()}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = activeAccent,
                            selectedLabelColor = Zinc950,
                            containerColor = Zinc850,
                            labelColor = Zinc300
                        ),
                        modifier = Modifier.testTag("extra_preset_${preset.toInt()}")
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = GlassBorder)
            Spacer(Modifier.height(10.dp))

            // One-Time Lump Sum Windfall
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("ONE-TIME LUMP SUM", style = MaterialTheme.typography.labelSmall, color = Zinc400)
                    Text("Applied immediately to #1 target", style = MaterialTheme.typography.bodySmall, color = Zinc500)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MoneyText(
                        text = FormatUtils.formatCurrency(lumpSum, false),
                        color = if (lumpSum > 0.0) Amber400 else Zinc400,
                        style = MaterialTheme.typography.titleSmall
                    )
                    TextButton(
                        onClick = { showCustomLumpDialog = true },
                        modifier = Modifier.testTag("planner_custom_lump_button")
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Set exact lump sum", tint = Zinc400, modifier = Modifier.size(15.dp))
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LUMP_SUM_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = lumpSum == preset,
                        onClick = { lumpSum = preset },
                        label = {
                            Text(
                                text = if (preset == 0.0) "None" else FormatUtils.formatCurrency(preset, false),
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Amber400,
                            selectedLabelColor = Zinc950,
                            containerColor = Zinc850,
                            labelColor = Zinc300
                        ),
                        modifier = Modifier.testTag("lump_preset_${preset.toInt()}")
                    )
                }
            }

            if (cardsWithBalance.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = GlassBorder)
                Spacer(Modifier.height(8.dp))
                val cardTotal = cardsWithBalance.sumOf { it.currentBalance }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.CreditCard, contentDescription = null, tint = Sky300, modifier = Modifier.size(18.dp))
                        Column {
                            Text("Include Credit Cards", style = MaterialTheme.typography.titleSmall, color = Zinc100)
                            Text(
                                text = "${cardsWithBalance.size} ${if (cardsWithBalance.size == 1) "card" else "cards"} · ${FormatUtils.formatCurrency(cardTotal, false)} balance",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc400
                            )
                        }
                    }
                    Switch(
                        checked = includeCards,
                        onCheckedChange = { includeCards = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Zinc950,
                            checkedTrackColor = Emerald400
                        ),
                        modifier = Modifier.testTag("planner_include_cards_switch")
                    )
                }
            }
        }

        // 3. Projection Impact + 3-Curve Interactive Canvas Chart
        GlassPanel(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "${strategy.shortName.uppercase()} PAYOFF PROJECTION",
                style = MaterialTheme.typography.labelSmall,
                color = activeAccent
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("DEBT-FREE", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                    Text(
                        text = comparison.selectedPlan.debtFreeDate?.let { FormatUtils.formatMonthYear(it) } ?: "30+ yrs",
                        style = MaterialTheme.typography.titleMedium,
                        color = Zinc100
                    )
                    comparison.selectedPlan.debtFreeMonth?.let { mo ->
                        Text("$mo months", style = MaterialTheme.typography.labelSmall, color = Zinc400)
                    }
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("TIME SAVED", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                    Text(
                        text = formatMonthsDuration(comparison.monthsSavedVsBaseline),
                        style = MaterialTheme.typography.titleMedium,
                        color = activeAccent
                    )
                    Text("vs minimums", style = MaterialTheme.typography.labelSmall, color = Zinc400)
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("INT. SAVED", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                    MoneyText(
                        text = FormatUtils.formatCurrency(comparison.interestSavedVsBaseline, false),
                        color = Emerald400,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${FormatUtils.formatCurrency(comparison.selectedPlan.totalInterest, false)} total",
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc400
                    )
                }
            }

            if (comparison.selectedPlan.hasInsolventDebt) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(RoseSurface)
                        .border(1.dp, RoseBorder, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = Rose400, modifier = Modifier.size(18.dp))
                    Text(
                        text = "One or more debts have minimums below monthly interest. Increase extra monthly payment to pay them off.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Rose400
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            DebtStrategyComparisonChart(
                series = comparison.chartSeries,
                selectedStrategy = strategy
            )
        }

        // 4. Prioritized Payoff Order Roadmap (#1, #2, #3...)
        if (comparison.selectedPlan.perDebt.isNotEmpty()) {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${strategy.shortName.uppercase()} PAYOFF ORDER",
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc400
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${strategy.tagline}. Freed minimums roll over automatically into the next debt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc500
                )
                Spacer(Modifier.height(12.dp))

                val horizonMonths = (comparison.selectedPlan.debtFreeMonth
                    ?: comparison.selectedPlan.perDebt.maxOfOrNull { it.payoffMonth ?: 12 }
                    ?: 12).coerceAtLeast(1)

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    comparison.selectedPlan.perDebt.forEachIndexed { idx, detail ->
                        PayoffOrderRow(
                            detail = detail,
                            isTopPriority = idx == 0,
                            extraMonthly = if (idx == 0) extraMonthly else 0.0,
                            horizonMonths = horizonMonths,
                            accentColor = activeAccent
                        )
                        if (idx < comparison.selectedPlan.perDebt.lastIndex) {
                            HorizontalDivider(color = GlassBorder)
                        }
                    }
                }
            }
        }

        // 5. Expandable Monthly Payoff & Milestone Schedule
        if (comparison.selectedPlan.schedule.isNotEmpty()) {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showSchedule = !showSchedule }
                        .padding(vertical = 4.dp)
                        .testTag("toggle_amortization_schedule_button"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, tint = activeAccent, modifier = Modifier.size(18.dp))
                        Column {
                            Text("PAYOFF SCHEDULE", style = MaterialTheme.typography.labelSmall, color = Zinc100)
                            Text(
                                text = "${comparison.selectedPlan.schedule.size} monthly steps · Principal vs. interest",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc400
                            )
                        }
                    }
                    Icon(
                        imageVector = if (showSchedule) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (showSchedule) "Collapse schedule" else "Expand schedule",
                        tint = Zinc400
                    )
                }

                AnimatedVisibility(
                    visible = showSchedule,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !showMilestonesOnly,
                                onClick = { showMilestonesOnly = false },
                                label = { Text("All Months") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Zinc100,
                                    selectedLabelColor = Zinc950,
                                    containerColor = Zinc850,
                                    labelColor = Zinc400
                                )
                            )
                            FilterChip(
                                selected = showMilestonesOnly,
                                onClick = { showMilestonesOnly = true },
                                label = { Text("Payoff Milestones") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = activeAccent,
                                    selectedLabelColor = Zinc950,
                                    containerColor = Zinc850,
                                    labelColor = Zinc400
                                )
                            )
                        }

                        val rows = remember(comparison.selectedPlan.schedule, showMilestonesOnly) {
                            val base = if (showMilestonesOnly) {
                                comparison.selectedPlan.schedule.filter { it.paidOffNames.isNotEmpty() }
                            } else {
                                comparison.selectedPlan.schedule.take(24)
                            }
                            base
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("MONTH", style = MaterialTheme.typography.labelSmall, color = Zinc500, modifier = Modifier.weight(1.1f))
                            Text("PRINCIPAL", style = MaterialTheme.typography.labelSmall, color = Zinc500, modifier = Modifier.weight(1f))
                            Text("INTEREST", style = MaterialTheme.typography.labelSmall, color = Zinc500, modifier = Modifier.weight(0.9f))
                            Text("LEFT", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                        }
                        HorizontalDivider(color = GlassBorder)

                        rows.forEach { step ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "M${step.month} · ${FormatUtils.formatMonthYear(step.date)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Zinc300,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.1f)
                                    )
                                    MoneyText(
                                        text = FormatUtils.formatCurrency(step.principalPaid, false),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Emerald400,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MoneyText(
                                        text = FormatUtils.formatCurrency(step.interestPaid, false),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Rose400,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    MoneyText(
                                        text = FormatUtils.formatCurrency(step.endingBalance, false),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Zinc100
                                    )
                                }
                                if (step.paidOffNames.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(EmeraldSurface)
                                            .border(1.dp, EmeraldBorder, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = Emerald400, modifier = Modifier.size(13.dp))
                                        Text(
                                            text = "Paid off: ${step.paidOffNames.joinToString(", ")}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Emerald400
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = GlassBorder)
                        }

                        if (!showMilestonesOnly && comparison.selectedPlan.schedule.size > 24) {
                            Text(
                                text = "Showing first 24 of ${comparison.selectedPlan.schedule.size} months. Switch to Payoff Milestones to jump to every debt completion date.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc500
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCustomExtraDialog) {
        AmountActionDialog(
            title = "Extra Monthly Payment",
            subtitle = "Additional amount applied every month above your combined minimum payments.",
            confirmLabel = "Apply",
            initialAmount = "%.0f".format(extraMonthly),
            allowZero = true,
            onDismiss = { showCustomExtraDialog = false },
            onConfirm = { extraMonthly = it }
        )
    }

    if (showCustomLumpDialog) {
        AmountActionDialog(
            title = "One-Time Lump Sum",
            subtitle = "Apply a one-time payment (tax refund, bonus, etc.) directly to your #1 priority debt in Month 1.",
            confirmLabel = "Apply",
            initialAmount = "%.0f".format(lumpSum),
            allowZero = true,
            onDismiss = { showCustomLumpDialog = false },
            onConfirm = { lumpSum = it }
        )
    }
}

@Composable
private fun StrategyComparisonCard(
    strategy: PayoffStrategy,
    icon: ImageVector,
    accentColor: Color,
    accentSurface: Color,
    accentBorder: Color,
    selected: Boolean,
    debtFreeDate: String,
    months: Int?,
    totalInterest: Double,
    badgeText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassPanel(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        contentPadding = PaddingValues(14.dp),
        borderColor = if (selected) accentBorder else GlassBorder
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) accentSurface else Zinc850),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) accentColor else Zinc400,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = strategy.shortName,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) Zinc100 else Zinc300,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Text("DEBT-FREE", style = MaterialTheme.typography.labelSmall, color = Zinc500)
        Text(
            text = debtFreeDate,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) accentColor else Zinc100
        )
        Text(
            text = months?.let { "$it mo · ${FormatUtils.formatCurrency(totalInterest, false)} int." }
                ?: "${FormatUtils.formatCurrency(totalInterest, false)} int.",
            style = MaterialTheme.typography.labelSmall,
            color = Zinc400,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(8.dp))
        Text(
            text = badgeText,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) accentColor else Zinc400,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(if (selected) accentSurface else Zinc850)
                .padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun PayoffOrderRow(
    detail: DebtSimulationDetail,
    isTopPriority: Boolean,
    extraMonthly: Double,
    horizonMonths: Int,
    accentColor: Color
) {
    val timelineFraction = if (detail.payoffMonth != null && horizonMonths > 0) {
        (detail.payoffMonth.toFloat() / horizonMonths.toFloat()).coerceIn(0.05f, 1f)
    } else 1f

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isTopPriority) accentColor.copy(alpha = 0.16f) else Zinc850)
                    .border(
                        width = 1.dp,
                        color = if (isTopPriority) accentColor.copy(alpha = 0.45f) else GlassBorder,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (isTopPriority) "#1 FOCUS" else "#${detail.priorityRank}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isTopPriority) accentColor else Zinc400,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = detail.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = Zinc100,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(FormatUtils.formatCurrency(detail.originalBalance, false))
                        if (detail.hasApr || detail.apr > 0.0) {
                            append(" · %.2f%% APR".format(detail.apr))
                        }
                        append(" · Min ${FormatUtils.formatCurrency(detail.minPayment, false)}/mo")
                        if (extraMonthly > 0.0) {
                            append(" (+${FormatUtils.formatCurrency(extraMonthly, false)})")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc400,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = detail.payoffDate?.let { FormatUtils.formatMonthYear(it) } ?: "30+ yrs",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isTopPriority) accentColor else Zinc100
                )
                Text(
                    text = detail.payoffMonth?.let { "Mo $it · ${FormatUtils.formatCurrency(detail.totalInterest, false)} int" }
                        ?: "Unresolved",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (detail.payoffMonth == null) Rose400 else Zinc500
                )
            }
        }
        FinTrackProgressBar(
            progress = timelineFraction,
            color = if (isTopPriority) accentColor else Zinc500,
            height = 5.dp
        )
    }
}

private fun formatMonthsDuration(months: Int): String {
    if (months <= 0) return "0 mo"
    val yrs = months / 12
    val rem = months % 12
    return when {
        yrs == 0 -> "$rem mo"
        rem == 0 -> "${yrs}y"
        else -> "${yrs}y ${rem}m"
    }
}
