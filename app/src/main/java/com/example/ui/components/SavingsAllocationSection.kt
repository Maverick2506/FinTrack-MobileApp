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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AllocationMode
import com.example.data.model.SavingsAllocationRule
import com.example.data.model.SavingsGoal
import com.example.domain.AllocationPlan
import com.example.domain.DepositAllocationEngine
import com.example.domain.FormatUtils
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Sky400
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc700
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavingsAllocationSection(
    goals: List<SavingsGoal>,
    rules: List<SavingsAllocationRule>,
    autoAllocateEnabled: Boolean,
    expectedPayAmount: Double?,
    onToggleAutoAllocate: (Boolean) -> Unit,
    onExecuteAllocation: (Double) -> Unit,
    onAddRuleClick: () -> Unit,
    onEditRuleClick: (SavingsAllocationRule) -> Unit,
    onToggleRule: (String, Boolean) -> Unit,
    onDeleteRule: (String) -> Unit
) {
    val goalIndexById = remember(goals) {
        goals.mapIndexed { idx, g -> g.id to idx }.toMap()
    }
    val defaultDeposit = remember(expectedPayAmount) {
        val seed = expectedPayAmount?.takeIf { it > 0.0 } ?: 2000.0
        "%.0f".format(seed)
    }
    var depositInput by remember(defaultDeposit) { mutableStateOf(defaultDeposit) }
    val depositAmount = depositInput.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

    val plan = remember(depositAmount, goals, rules) {
        DepositAllocationEngine.computePlan(
            depositAmount = depositAmount,
            goals = goals,
            rules = rules
        )
    }
    val enabledRulesCount = rules.count { it.enabled && it.goalId in goalIndexById }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Automated Income Split Toggle Card
        StaggeredEntryContainer(index = 0) {
            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                borderColor = if (autoAllocateEnabled && enabledRulesCount > 0) EmeraldBorder else GlassBorder
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (autoAllocateEnabled) EmeraldSurface else Zinc850)
                                .border(
                                    1.dp,
                                    if (autoAllocateEnabled) EmeraldBorder else GlassBorder,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoMode,
                                contentDescription = "Auto-allocate on income",
                                tint = if (autoAllocateEnabled) Emerald400 else Zinc400,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Auto-Split Income Deposits",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Zinc100
                                )
                                Text(
                                    text = if (autoAllocateEnabled) "ON" else "OFF",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (autoAllocateEnabled) Emerald400 else Zinc500,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(if (autoAllocateEnabled) EmeraldSurface else Zinc800)
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (enabledRulesCount > 0) {
                                    "Automatically applies $enabledRulesCount active rule${if (enabledRulesCount == 1) "" else "s"} whenever you log paid income."
                                } else {
                                    "Add an allocation rule below to automatically fund goals on every payday."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc400
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = autoAllocateEnabled,
                        onCheckedChange = onToggleAutoAllocate,
                        modifier = Modifier.testTag("auto_allocate_income_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Zinc950,
                            checkedTrackColor = Emerald400,
                            uncheckedThumbColor = Zinc400,
                            uncheckedTrackColor = Zinc800
                        )
                    )
                }
            }
        }

        // 2. Interactive Deposit / Paycheck Splitter Preview & One-Tap Executor
        if (goals.isNotEmpty()) {
            StaggeredEntryContainer(index = 1) {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("PAYCHECK & DEPOSIT SPLITTER", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                            Text("Run Allocation Preview", style = MaterialTheme.typography.titleMedium, color = Zinc100)
                        }
                        if (plan.totalAllocated > 0.0) {
                            Text(
                                text = "${"%.0f".format(plan.allocatedPercentOfDeposit)}% saved",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = Emerald400,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(EmeraldSurface)
                                    .border(1.dp, EmeraldBorder, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = depositInput,
                        onValueChange = { next ->
                            if (next.isEmpty() || next.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                depositInput = next
                            }
                        },
                        label = { Text("Deposit Amount ($)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("allocation_deposit_amount_input")
                    )

                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        expectedPayAmount?.takeIf { it > 0.0 }?.let { pay ->
                            FilterChip(
                                selected = depositAmount == pay,
                                onClick = { depositInput = "%.0f".format(pay) },
                                label = { Text("Paycheque ${FormatUtils.formatCurrency(pay, false)}") }
                            )
                        }
                        listOf(500.0, 1000.0, 2500.0).forEach { preset ->
                            FilterChip(
                                selected = depositAmount == preset,
                                onClick = { depositInput = "%.0f".format(preset) },
                                label = { Text(FormatUtils.formatCurrency(preset, false)) }
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    AllocationSplitCanvasBar(
                        plan = plan,
                        goalIndexById = goalIndexById
                    )

                    if (plan.splits.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            plan.splits.forEach { split ->
                                val accent = savingsGoalAccentColor(goalIndexById[split.goalId] ?: 0)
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
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(accent)
                                        )
                                        Column {
                                            Text(
                                                text = split.goalName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = Zinc100,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val ruleTag = if (split.mode == AllocationMode.PERCENTAGE) {
                                                "${formatRuleNum(split.ruleValue)}% of deposit"
                                            } else {
                                                "${FormatUtils.formatCurrency(split.ruleValue, false)} fixed"
                                            }
                                            val capSuffix = when {
                                                split.cappedByTarget && split.allocatedAmount <= 0.0 -> " · Goal already funded"
                                                split.cappedByTarget -> " · Capped at goal target"
                                                split.cappedByDeposit -> " · Capped at deposit"
                                                else -> ""
                                            }
                                            Text(
                                                text = "$ruleTag$capSuffix",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (split.cappedByTarget || split.cappedByDeposit) Amber400 else Zinc500
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    AnimatedCurrencyText(
                                        amount = split.allocatedAmount,
                                        color = if (split.allocatedAmount > 0.0) accent else Zinc500,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                }
                            }

                            HorizontalDivider(color = GlassBorder)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(Zinc700)
                                    )
                                    Text(
                                        text = "Stays in Primary Checking",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Zinc400
                                    )
                                }
                                AnimatedCurrencyText(
                                    amount = plan.remainingForChecking,
                                    color = Zinc100,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        PrimaryActionButton(
                            text = if (plan.totalAllocated > 0.0) {
                                "Allocate ${FormatUtils.formatCurrency(plan.totalAllocated)} Now"
                            } else {
                                "All Targeted Goals Funded"
                            },
                            icon = Icons.Outlined.Bolt,
                            enabled = plan.totalAllocated > 0.0,
                            onClick = { onExecuteAllocation(depositAmount) },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "savings_execute_allocation_button"
                        )
                    } else {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Enable or create an allocation rule below to preview how each deposit splits into your goals.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Zinc500
                        )
                    }
                }
            }
        }

        // 3. Configured Allocation Rules List
        StaggeredEntryContainer(index = 2) {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ALLOCATION RULES", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                        Text(
                            text = "${rules.size} Configured Rule${if (rules.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.titleMedium,
                            color = Zinc100
                        )
                    }
                    PrimaryActionButton(
                        text = "Add Rule",
                        icon = Icons.Outlined.Add,
                        enabled = goals.isNotEmpty(),
                        onClick = onAddRuleClick,
                        testTag = "savings_add_rule_button"
                    )
                }

                Spacer(Modifier.height(12.dp))
                if (goals.isEmpty()) {
                    Text(
                        text = "Create at least one savings goal first to configure automated deposit rules.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc500
                    )
                } else if (rules.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Zinc950.copy(alpha = 0.65f))
                            .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
                            .padding(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Savings,
                                contentDescription = null,
                                tint = Zinc400,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Set percentage splits (e.g., 10% Emergency Fund) or fixed amounts (e.g., $200 FHSA) to automate saving.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc400
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        rules.forEach { rule ->
                            val goal = goals.firstOrNull { it.id == rule.goalId }
                            if (goal != null) {
                                val accent = savingsGoalAccentColor(goalIndexById[goal.id] ?: 0)
                                AllocationRuleRow(
                                    rule = rule,
                                    goal = goal,
                                    accentColor = accent,
                                    onToggle = { onToggleRule(rule.id, it) },
                                    onEdit = { onEditRuleClick(rule) },
                                    onDelete = { onDeleteRule(rule.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AllocationSplitCanvasBar(
    plan: AllocationPlan,
    goalIndexById: Map<String, Int>
) {
    val activeSplits = plan.splits.filter { it.allocatedAmount > 0.0 }
    val total = plan.depositAmount.coerceAtLeast(1.0)
    val animatedScale by animateFloatAsState(
        targetValue = if (activeSplits.isNotEmpty()) 1f else 0f,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "allocation_strip_anim"
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(RoundedCornerShape(999.dp))
    ) {
        // Full Checking remainder base
        drawRoundRect(
            color = Zinc800,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
        )

        var startX = 0f
        val gapPx = 2.dp.toPx()
        activeSplits.forEach { split ->
            val frac = (split.allocatedAmount / total).toFloat().coerceIn(0f, 1f) * animatedScale
            val segWidth = (size.width * frac).coerceAtLeast(0f)
            if (segWidth > 1f) {
                val color = savingsGoalAccentColor(goalIndexById[split.goalId] ?: 0)
                drawRect(
                    color = color,
                    topLeft = Offset(startX, 0f),
                    size = Size((segWidth - gapPx).coerceAtLeast(1f), size.height)
                )
                startX += segWidth
            }
        }
    }
}

@Composable
private fun AllocationRuleRow(
    rule: SavingsAllocationRule,
    goal: SavingsGoal,
    accentColor: Color,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val badgeText = when (rule.mode) {
        AllocationMode.PERCENTAGE -> "${formatRuleNum(rule.value)}%"
        AllocationMode.FIXED -> FormatUtils.formatCurrency(rule.value, false)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Zinc950.copy(alpha = 0.72f))
            .border(
                1.dp,
                if (rule.enabled) accentColor.copy(alpha = 0.28f) else GlassBorder,
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (rule.enabled) accentColor else Zinc500)
                    )
                    Column {
                        Text(
                            text = goal.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (rule.enabled) Zinc100 else Zinc400,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$badgeText per deposit",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = if (rule.enabled) accentColor else Zinc500
                            )
                            if (rule.stopAtTarget) {
                                Text(
                                    text = "· Stop at target",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Zinc500
                                )
                            }
                        }
                    }
                }
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier.testTag("allocation_rule_toggle_${rule.id}"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Zinc950,
                        checkedTrackColor = accentColor,
                        uncheckedThumbColor = Zinc400,
                        uncheckedTrackColor = Zinc800
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val (chipFg, chipBg) = if (rule.mode == AllocationMode.PERCENTAGE) {
                    Sky400 to SkySurface
                } else {
                    Amber400 to AmberSurface
                }
                Text(
                    text = rule.mode.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = chipFg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(chipBg)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit allocation rule for ${goal.name}",
                            tint = Zinc400,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete allocation rule for ${goal.name}",
                            tint = Zinc500,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AllocationRuleEditorDialog(
    goals: List<SavingsGoal>,
    existing: SavingsAllocationRule?,
    onDismiss: () -> Unit,
    onSave: (id: String?, goalId: String, mode: AllocationMode, value: Double, enabled: Boolean, stopAtTarget: Boolean) -> Unit
) {
    var selectedGoalId by remember {
        mutableStateOf(existing?.goalId ?: goals.firstOrNull()?.id.orEmpty())
    }
    var mode by remember { mutableStateOf(existing?.mode ?: AllocationMode.PERCENTAGE) }
    var valueText by remember {
        mutableStateOf(existing?.value?.let { formatRuleNum(it) } ?: "10")
    }
    var stopAtTarget by remember { mutableStateOf(existing?.stopAtTarget ?: true) }
    val enabled = existing?.enabled ?: true

    val numericValue = valueText.toDoubleOrNull()
    val validValue = numericValue != null &&
        numericValue > 0.0 &&
        (mode != AllocationMode.PERCENTAGE || numericValue <= 100.0)
    val canSave = selectedGoalId.isNotBlank() && validValue

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        title = {
            Text(
                text = if (existing == null) "Add Allocation Rule" else "Edit Allocation Rule",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Target Savings Goal", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    goals.forEach { goal ->
                        FilterChip(
                            selected = selectedGoalId == goal.id,
                            onClick = { selectedGoalId = goal.id },
                            label = { Text(goal.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                Text("Split Type", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AllocationMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = {
                                mode = m
                                if (existing == null) {
                                    valueText = if (m == AllocationMode.PERCENTAGE) "10" else "100"
                                }
                            },
                            label = { Text(m.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = valueText,
                    onValueChange = { next ->
                        if (next.isEmpty() || next.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            valueText = next
                        }
                    },
                    label = {
                        Text(
                            if (mode == AllocationMode.PERCENTAGE) "Percent of Deposit (1–100%)"
                            else "Fixed Amount per Deposit ($)"
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("allocation_rule_value_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val presets = if (mode == AllocationMode.PERCENTAGE) {
                        listOf("5" to "5%", "10" to "10%", "15" to "15%", "20" to "20%")
                    } else {
                        listOf("50" to "$50", "100" to "$100", "250" to "$250", "500" to "$500")
                    }
                    presets.forEach { (raw, label) ->
                        FilterChip(
                            selected = valueText == raw,
                            onClick = { valueText = raw },
                            label = { Text(label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Stop when goal reaches target", style = MaterialTheme.typography.bodyMedium, color = Zinc100)
                        Text(
                            text = "Caps split so you never over-fund past 100%.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Zinc500
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = stopAtTarget,
                        onCheckedChange = { stopAtTarget = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Zinc950,
                            checkedTrackColor = Emerald400,
                            uncheckedThumbColor = Zinc400,
                            uncheckedTrackColor = Zinc800
                        )
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        existing?.id,
                        selectedGoalId,
                        mode,
                        numericValue ?: 0.0,
                        enabled,
                        stopAtTarget
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("allocation_rule_save_button")
            ) {
                Text("Save Rule", color = if (canSave) Emerald400 else Zinc400)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Zinc400)
            }
        }
    )
}

private fun formatRuleNum(v: Double): String =
    if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)
