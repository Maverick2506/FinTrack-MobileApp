package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoMode
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AllocationMode
import com.example.data.model.RegisteredAccountType
import com.example.data.model.SavingsAllocationRule
import com.example.data.model.SavingsGoal
import com.example.data.remote.LinkableBillOption
import com.example.ui.components.DatePickerField
import com.example.domain.FormatUtils
import com.example.domain.PacingStatus
import com.example.domain.SavingsMilestoneEngine
import com.example.domain.SavingsPacing
import com.example.ui.components.AllocationRuleEditorDialog
import com.example.ui.components.AmountActionDialog
import com.example.ui.components.AnimatedCurrencyText
import com.example.ui.components.CompactSummaryBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassPanel
import com.example.ui.components.MilestoneBadgesSection
import com.example.ui.components.MilestoneProgressTrack
import com.example.ui.components.PortfolioMilestonesBanner
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SavingsAllocationSection
import com.example.ui.components.SavingsGoalProgressRing
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.StaggeredEntryContainer
import com.example.ui.components.SummaryMetric
import com.example.ui.components.savingsGoalAccentColor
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
import com.example.ui.theme.Sky400
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Violet400
import com.example.ui.theme.VioletSurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AccountCloseDialog
import com.example.ui.components.CloseAccountKind
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel
import kotlin.math.max

private enum class SavingsTab(val title: String) {
    GOALS("Goals"),
    AUTO_ALLOCATE("Auto-Allocate")
}

@Composable
fun SavingsScreen(
    uiState: FinTrackUiState,
    viewModel: FinTrackViewModel
) {
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val isSignedIn = connectionState.authMode == AuthMode.CONNECTED
    val goals = uiState.snapshot.savingsGoals
    val settings = uiState.snapshot.settings
    val rules = settings.allocationRules

    var selectedTab by remember { mutableStateOf(SavingsTab.GOALS) }
    var showEditor by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var contributingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var closingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var showRuleEditor by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<SavingsAllocationRule?>(null) }

    val totalSaved = goals.sumOf { it.currentAmount }
    val totalTarget = goals.sumOf { it.effectiveTargetAmount }
    val overallPct = if (totalTarget > 0.0) (totalSaved / totalTarget) * 100.0 else 0.0
    val portfolioMilestones = remember(goals) { SavingsMilestoneEngine.evaluatePortfolio(goals) }
    val activeRulesCount = remember(rules, goals) {
        val ids = goals.map { it.id }.toSet()
        rules.count { it.enabled && it.goalId in ids }
    }

    LaunchedEffect(showEditor, isSignedIn) {
        if (showEditor && isSignedIn) {
            viewModel.loadLinkableBills()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header + Borderless Hero Balance
        item(key = "savings_header") {
            StaggeredEntryContainer(index = 0) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Savings",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Zinc100,
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryActionButton(
                            text = "Add Goal",
                            icon = Icons.Outlined.Add,
                            onClick = {
                                editingGoal = null
                                showEditor = true
                            },
                            testTag = "savings_add_button"
                        )
                    }

                    if (goals.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "Total saved",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Zinc400
                        )
                        Spacer(Modifier.height(2.dp))
                        AnimatedCurrencyText(
                            amount = totalSaved,
                            showCents = false,
                            color = Emerald400,
                            style = MaterialTheme.typography.displaySmall
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Target ${FormatUtils.formatCurrency(totalTarget, false)}  ·  ${overallPct.toInt()}% funded  ·  ${goals.size} ${if (goals.size == 1) "goal" else "goals"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Zinc500
                        )
                    }
                }
            }
        }

        // Two-Tab Segmented Switcher (Goals vs Auto-Allocate)
        item(key = "savings_tab_bar") {
            StaggeredEntryContainer(index = 2) {
                SavingsTabSwitcher(
                    selectedTab = selectedTab,
                    activeRulesCount = activeRulesCount,
                    onSelectTab = { selectedTab = it }
                )
            }
        }

        // Animated Tab Body
        item(key = "savings_tab_body") {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val enter = slideInHorizontally(
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        initialOffsetX = { if (forward) it / 4 else -it / 4 }
                    ) + fadeIn(tween(220))
                    val exit = slideOutHorizontally(
                        animationSpec = tween(190, easing = FastOutSlowInEasing),
                        targetOffsetX = { if (forward) -it / 4 else it / 4 }
                    ) + fadeOut(tween(170))
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "savings_tab_transition"
            ) { tab ->
                when (tab) {
                    SavingsTab.GOALS -> {
                        if (goals.isEmpty()) {
                            EmptyStateCard(
                                icon = Icons.Outlined.Savings,
                                title = "No savings goals yet",
                                description = "Track your emergency fund, travel, or TFSA/RRSP/FHSA goals with milestone badges and automated deposit rules.",
                                actionLabel = "Create First Goal",
                                onAction = {
                                    editingGoal = null
                                    showEditor = true
                                },
                                testTag = "savings_empty_add_button"
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                StaggeredEntryContainer(index = 0) {
                                    PortfolioMilestonesBanner(portfolio = portfolioMilestones)
                                }
                                goals.forEachIndexed { idx, goal ->
                                    val goalRules = rules.filter { it.goalId == goal.id && it.enabled }
                                    StaggeredEntryContainer(index = (idx + 1).coerceAtMost(5)) {
                                        SavingsGoalTrackerCard(
                                            goal = goal,
                                            accentColor = savingsGoalAccentColor(idx),
                                            activeRules = goalRules,
                                            isSignedIn = isSignedIn,
                                            onEdit = {
                                                editingGoal = goal
                                                showEditor = true
                                            },
                                            onDelete = {
                                                if (isSignedIn) closingGoal = goal
                                                else viewModel.deleteSavingsGoal(goal.id)
                                            },
                                            onContribute = { contributingGoal = goal },
                                            onSetupMonthlyTransfer = { viewModel.setupGoalMonthlyTransfer(goal.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SavingsTab.AUTO_ALLOCATE -> {
                        SavingsAllocationSection(
                            goals = goals,
                            rules = rules,
                            autoAllocateEnabled = settings.autoAllocateIncomeEnabled,
                            expectedPayAmount = settings.expectedPayAmount,
                            onToggleAutoAllocate = { viewModel.updateAutoAllocateIncomeEnabled(it) },
                            onExecuteAllocation = { amount -> viewModel.executeDepositAllocation(amount) },
                            onAddRuleClick = {
                                editingRule = null
                                showRuleEditor = true
                            },
                            onEditRuleClick = { rule ->
                                editingRule = rule
                                showRuleEditor = true
                            },
                            onToggleRule = { id, enabled -> viewModel.toggleAllocationRule(id, enabled) },
                            onDeleteRule = { id -> viewModel.deleteAllocationRule(id) }
                        )
                    }
                }
            }
        }

        item(key = "savings_bottom_spacer") { Spacer(Modifier.height(16.dp)) }
    }

    if (showEditor) {
        SavingsGoalEditorDialog(
            existing = editingGoal,
            isSignedIn = isSignedIn,
            linkableRecurringBills = uiState.linkableRecurringBills,
            linkableOneOffBills = uiState.linkableOneOffBills,
            isLoadingLinkableBills = uiState.isLoadingLinkableBills,
            onDismiss = { showEditor = false },
            onSave = { form ->
                viewModel.saveSavingsGoal(
                    existingId = form.existingId,
                    name = form.name,
                    currentAmount = form.currentAmount,
                    targetAmount = form.targetAmount,
                    targetDate = form.targetDate,
                    registeredType = form.registeredType,
                    contributionRoom = form.contributionRoom,
                    roomYear = form.roomYear,
                    linkedRecurringGroupId = form.linkedRecurringGroupId,
                    linkedBillId = form.linkedBillId,
                    clearLinkedRecurringGroupId = form.clearLinkedRecurringGroupId,
                    clearTargetAmount = form.clearTargetAmount
                )
            }
        )
    }

    contributingGoal?.let { goal ->
        AmountActionDialog(
            title = "Contribute to ${goal.name}",
            subtitle = "Transfers money from Primary Checking into this savings goal.",
            confirmLabel = "Contribute",
            onDismiss = { contributingGoal = null },
            onConfirm = { viewModel.contributeToGoal(goal.id, it) }
        )
    }

    closingGoal?.let { goal ->
        AccountCloseDialog(
            accountId = goal.id,
            accountName = goal.name,
            currentBalance = goal.currentAmount,
            kind = CloseAccountKind.SAVINGS_GOAL,
            viewModel = viewModel,
            onDismiss = { closingGoal = null },
            onArchive = { viewModel.deleteSavingsGoal(goal.id) }
        )
    }

    if (showRuleEditor && goals.isNotEmpty()) {
        AllocationRuleEditorDialog(
            goals = goals,
            existing = editingRule,
            onDismiss = { showRuleEditor = false },
            onSave = { id, goalId, mode, value, enabled, stopAtTarget ->
                viewModel.saveAllocationRule(id, goalId, mode, value, enabled, stopAtTarget)
            }
        )
    }
}

@Composable
private fun SavingsTabSwitcher(
    selectedTab: SavingsTab,
    activeRulesCount: Int,
    onSelectTab: (SavingsTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(Zinc850)
            .border(0.75.dp, GlassBorder, RoundedCornerShape(999.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        SavingsTab.entries.forEach { tab ->
            val selected = selectedTab == tab
            Surface(
                onClick = { onSelectTab(tab) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("savings_tab_${tab.name.lowercase()}"),
                shape = RoundedCornerShape(999.dp),
                color = if (selected) Zinc100 else Color.Transparent
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tab.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) Zinc950 else Zinc400,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (tab == SavingsTab.AUTO_ALLOCATE && activeRulesCount > 0) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "$activeRulesCount",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = if (selected) Zinc950 else Emerald400,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) Zinc950.copy(alpha = 0.12f) else EmeraldSurface)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavingsGoalTrackerCard(
    goal: SavingsGoal,
    accentColor: Color,
    activeRules: List<SavingsAllocationRule>,
    isSignedIn: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onContribute: () -> Unit,
    onSetupMonthlyTransfer: () -> Unit
) {
    val pacing = remember(goal) { SavingsPacing.calculate(goal) }
    val milestoneSummary = remember(goal, pacing) { SavingsMilestoneEngine.evaluateGoal(goal, pacing) }
    val progress = milestoneSummary.progressFraction
    val effectiveTarget = goal.effectiveTargetAmount
    val remaining = max(0.0, effectiveTarget - goal.currentAmount)
    val sf = goal.sinkingFund

    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("savings_goal_card_${goal.id}"),
        borderColor = if (progress >= 1.0) AmberBorder else GlassBorder
    ) {
        // Card Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = goal.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = Zinc100,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    goal.registeredType?.let { reg ->
                        val (fg, bg) = when (reg) {
                            RegisteredAccountType.TFSA -> Emerald400 to EmeraldSurface
                            RegisteredAccountType.RRSP -> Sky400 to SkySurface
                            RegisteredAccountType.FHSA -> Violet400 to VioletSurface
                        }
                        Text(
                            text = reg.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = fg,
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(bg)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    goal.targetDate?.let { td ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.CalendarToday,
                                contentDescription = null,
                                tint = Zinc500,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Target ${FormatUtils.formatShortDateWithYear(td)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc500
                            )
                        }
                    }
                    if (activeRules.isNotEmpty()) {
                        val ruleLabel = activeRules.joinToString(" + ") { r ->
                            if (r.mode == AllocationMode.PERCENTAGE) {
                                "${if (r.value % 1.0 == 0.0) r.value.toInt() else "%.1f".format(r.value)}%"
                            } else {
                                FormatUtils.formatCurrency(r.value, false)
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(EmeraldSurface)
                                .border(1.dp, EmeraldBorder, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoMode,
                                contentDescription = "Auto-allocation rule active",
                                tint = Emerald400,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "Auto $ruleLabel",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = Emerald400
                            )
                        }
                    }
                }
            }

            Row {
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = "Edit ${goal.name}",
                        tint = Zinc400,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete ${goal.name}",
                        tint = Zinc500,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Progress Ring + Balance + Quick Contribute Action
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SavingsGoalProgressRing(
                progress = progress.toFloat(),
                accentColor = accentColor,
                size = 74.dp
            )

            Column(modifier = Modifier.weight(1f)) {
                Text("SAVED", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                AnimatedCurrencyText(
                    amount = goal.currentAmount,
                    color = if (progress >= 1.0) Amber400 else accentColor,
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "of ${FormatUtils.formatCurrency(effectiveTarget, false)} · ${FormatUtils.formatCurrency(remaining, false)} left",
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc500,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            PrimaryActionButton(
                text = "+ Add",
                onClick = onContribute,
                testTag = "contribute_goal_${goal.id}"
            )
        }

        // Sinking Fund Linked Bill & Monthly Transfer Box
        if (sf != null) {
            Spacer(Modifier.height(12.dp))
            val statusStyle = when {
                sf.done -> Triple(
                    "Paid${sf.paidOn?.let { " on ${FormatUtils.formatShortDate(it)}" } ?: ""}",
                    Emerald400,
                    EmeraldSurface
                )
                sf.overdue -> Triple("Overdue", Rose400, RoseSurface)
                sf.ready -> Triple("Ready to pay", Emerald400, EmeraldSurface)
                else -> Triple(
                    if (sf.monthly > 0.0) "Save ${FormatUtils.formatCurrency(sf.monthly)}/mo" else "Saving",
                    Sky400,
                    SkySurface
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Zinc950.copy(alpha = 0.7f))
                    .border(1.dp, GlassBorder, RoundedCornerShape(10.dp))
                    .padding(10.dp)
                    .testTag("sinking_fund_panel_${goal.id}"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = null,
                            tint = Sky400,
                            modifier = Modifier.size(14.dp)
                        )
                        val billTitle = sf.linkedBill?.title?.takeIf { it.isNotBlank() } ?: "Linked bill"
                        Text(
                            text = "Saving for $billTitle",
                            style = MaterialTheme.typography.labelMedium,
                            color = Zinc100,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = statusStyle.first,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusStyle.second,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(statusStyle.third)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }

                val detailParts = buildList {
                    sf.dueDate?.let { add("Due ${FormatUtils.formatShortDateWithYear(it)}") }
                    if (sf.linkedBill?.ended == true) add("Series ended")
                    if (sf.linkedBill?.oneOff == true) add("One-off bill")
                    if (sf.remaining > 0.0 && !sf.done) {
                        add("${FormatUtils.formatCurrency(sf.remaining)} left")
                    }
                }
                if (detailParts.isNotEmpty()) {
                    Text(
                        text = detailParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc400
                    )
                }

                val mt = sf.monthlyTransfer
                if (mt != null && (mt.amount > 0.0 || mt.count > 0)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.EventRepeat,
                            contentDescription = null,
                            tint = Emerald400,
                            modifier = Modifier.size(14.dp)
                        )
                        val transferText = buildString {
                            append("Monthly transfer: ${FormatUtils.formatCurrency(mt.amount)}/mo")
                            mt.until?.let { append(" until ${FormatUtils.formatShortDateWithYear(it)}") }
                            if (mt.count > 0) append(" (${mt.count} left)")
                        }
                        Text(
                            text = transferText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Emerald400
                        )
                    }
                } else if (isSignedIn && !sf.done && !sf.ready && sf.monthly > 0.0) {
                    SecondaryActionButton(
                        text = "Set up monthly transfer (${FormatUtils.formatCurrency(sf.monthly)}/mo)",
                        icon = Icons.Outlined.EventRepeat,
                        onClick = onSetupMonthlyTransfer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_monthly_transfer_${goal.id}")
                    )
                }
            }
        }

        // Registered Account Room Box
        if (goal.registeredType != null && goal.contributionRoom != null) {
            val roomLeft = goal.contributionRoom - goal.currentAmount
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Zinc950.copy(alpha = 0.7f))
                    .border(1.dp, GlassBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${goal.registeredType.label} Room${goal.roomYear?.let { " ($it)" } ?: ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Zinc400
                    )
                    Text(
                        text = "Left: ${FormatUtils.formatCurrency(roomLeft, false)} of ${FormatUtils.formatCurrency(goal.contributionRoom, false)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (roomLeft < 0) Rose400 else Emerald400
                    )
                }
            }
        }

        // Segmented Milestone Progress Track (25% / 50% / 75% / 100%)
        Spacer(Modifier.height(14.dp))
        MilestoneProgressTrack(
            progress = progress.toFloat(),
            accentColor = accentColor
        )

        // Milestone Badges Strip
        Spacer(Modifier.height(12.dp))
        MilestoneBadgesSection(summary = milestoneSummary)

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = GlassBorder)
        Spacer(Modifier.height(8.dp))

        // Pacing Footer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val paceCopy = when (pacing.status) {
                PacingStatus.REACHED -> "Goal reached!"
                PacingStatus.NO_TARGET_DATE -> "Add a target date for monthly pace"
                else -> "Save ${FormatUtils.formatCurrency(pacing.requiredPerMonth, false)}/mo (~${FormatUtils.formatCurrency(pacing.perPaycheque, false)}/pay)"
            }
            Text(
                text = paceCopy,
                style = MaterialTheme.typography.bodySmall,
                color = if (pacing.status == PacingStatus.REACHED) Emerald400 else Zinc400,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            val (fg, bg, brd) = when (pacing.status) {
                PacingStatus.REACHED, PacingStatus.ON_TRACK -> Triple(Emerald400, EmeraldSurface, EmeraldBorder)
                PacingStatus.SLIGHTLY_BEHIND -> Triple(Amber400, AmberSurface, AmberBorder)
                PacingStatus.BEHIND -> Triple(Rose400, RoseSurface, RoseBorder)
                PacingStatus.NO_TARGET_DATE -> Triple(Zinc400, Zinc800, GlassBorder)
            }
            Text(
                text = pacing.status.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(bg)
                    .border(1.dp, brd, RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

private data class SavingsGoalFormResult(
    val existingId: String?,
    val name: String,
    val currentAmount: Double,
    val targetAmount: Double?,
    val targetDate: String?,
    val registeredType: RegisteredAccountType?,
    val contributionRoom: Double?,
    val roomYear: Int?,
    val linkedRecurringGroupId: String?,
    val linkedBillId: String?,
    val clearLinkedRecurringGroupId: Boolean,
    val clearTargetAmount: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavingsGoalEditorDialog(
    existing: SavingsGoal?,
    isSignedIn: Boolean,
    linkableRecurringBills: List<LinkableBillOption>,
    linkableOneOffBills: List<LinkableBillOption>,
    isLoadingLinkableBills: Boolean,
    onDismiss: () -> Unit,
    onSave: (SavingsGoalFormResult) -> Unit
) {
    val defaultRoomYear = remember { FormatUtils.torontoToday().year }
    val initialLinkedGroupId = existing?.linkedRecurringGroupId
        ?: existing?.sinkingFund?.linkedBill?.recurringGroupId
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var currentText by remember { mutableStateOf(existing?.currentAmount?.let { "%.2f".format(it) } ?: "0") }
    var targetText by remember {
        mutableStateOf(
            existing?.targetAmount?.takeIf { it > 0.0 }?.let { "%.2f".format(it) } ?: ""
        )
    }
    var targetDate by remember { mutableStateOf(existing?.targetDate ?: "") }
    var regType by remember { mutableStateOf(existing?.registeredType) }
    var roomText by remember { mutableStateOf(existing?.contributionRoom?.let { "%.0f".format(it) } ?: "") }
    var roomYearText by remember { mutableStateOf((existing?.roomYear ?: defaultRoomYear).toString()) }
    var selectedRecurringGroupId by remember { mutableStateOf(initialLinkedGroupId) }
    var selectedOneOffBillId by remember { mutableStateOf<String?>(null) }

    val hasLinkedBill = !selectedRecurringGroupId.isNullOrBlank() || !selectedOneOffBillId.isNullOrBlank()
    val curVal = currentText.toDoubleOrNull() ?: 0.0
    val targetVal = targetText.trim().toDoubleOrNull()
    val canSave = name.isNotBlank() && (
        if (hasLinkedBill) (targetText.isBlank() || (targetVal != null && targetVal > 0.0))
        else (targetVal != null && targetVal > 0.0)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        title = { Text(if (existing == null) "Add Savings Goal" else "Edit Savings Goal", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Goal Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currentText,
                        onValueChange = { currentText = it },
                        label = { Text("Saved ($)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { targetText = it },
                        label = { Text(if (hasLinkedBill) "Target (auto)" else "Target ($)") },
                        placeholder = if (hasLinkedBill) ({ Text("From bill") }) else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (isSignedIn || !initialLinkedGroupId.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("savings_link_bill_picker"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Link to a bill (sinking fund)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Zinc400
                            )
                            if (isLoadingLinkableBills) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.5.dp,
                                    color = Emerald400
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = !hasLinkedBill,
                                onClick = {
                                    selectedRecurringGroupId = null
                                    selectedOneOffBillId = null
                                },
                                label = { Text("None") }
                            )
                            val existingBillTitle = existing?.sinkingFund?.linkedBill?.title
                            if (!initialLinkedGroupId.isNullOrBlank() &&
                                linkableRecurringBills.none { it.recurringGroupId == initialLinkedGroupId } &&
                                linkableOneOffBills.none { it.recurringGroupId == initialLinkedGroupId }
                            ) {
                                FilterChip(
                                    selected = selectedRecurringGroupId == initialLinkedGroupId && selectedOneOffBillId == null,
                                    onClick = {
                                        selectedRecurringGroupId = initialLinkedGroupId
                                        selectedOneOffBillId = null
                                    },
                                    label = { Text(existingBillTitle?.takeIf { it.isNotBlank() } ?: "Current linked bill") }
                                )
                            }
                        }

                        if (linkableRecurringBills.isNotEmpty()) {
                            Text(
                                text = "Repeating bills",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc500
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                linkableRecurringBills.forEach { bill ->
                                    val isSelected = selectedRecurringGroupId != null &&
                                        selectedRecurringGroupId == bill.recurringGroupId &&
                                        selectedOneOffBillId == null
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            selectedRecurringGroupId = bill.recurringGroupId
                                            selectedOneOffBillId = null
                                            if (name.isBlank()) name = "${bill.title} Fund"
                                        },
                                        label = {
                                            Text(
                                                text = bill.displayLabel,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        if (linkableOneOffBills.isNotEmpty()) {
                            Text(
                                text = "Upcoming one-off bills",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc500
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                linkableOneOffBills.forEach { bill ->
                                    val isSelected = if (bill.recurringGroupId != null) {
                                        selectedRecurringGroupId == bill.recurringGroupId && selectedOneOffBillId == null
                                    } else {
                                        selectedOneOffBillId != null && selectedOneOffBillId == bill.oneOffBillId
                                    }
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            selectedRecurringGroupId = bill.recurringGroupId
                                            selectedOneOffBillId = bill.oneOffBillId
                                            if (name.isBlank()) name = "${bill.title} Fund"
                                        },
                                        label = {
                                            Text(
                                                text = bill.displayLabel,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                DatePickerField(
                    value = targetDate,
                    onValueChange = { targetDate = it },
                    label = "Target Date (optional)",
                    allowBlank = true,
                    inputTestTag = "savings_target_date_input",
                    pickerButtonTestTag = "savings_target_date_picker_button"
                )
                Text("Registered Account Type (optional)", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = regType == null,
                        onClick = { regType = null },
                        label = { Text("Regular") }
                    )
                    RegisteredAccountType.entries.forEach { t ->
                        FilterChip(
                            selected = regType == t,
                            onClick = { regType = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                if (regType != null) {
                    OutlinedTextField(
                        value = roomText,
                        onValueChange = { roomText = it },
                        label = { Text("${regType?.label} Contribution Room ($)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = roomYearText,
                        onValueChange = { roomYearText = it },
                        label = { Text("Room year") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("savings_room_year_input")
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    val parsedTarget = targetVal?.takeIf { it > 0.0 }
                    val clearLinked = existing != null &&
                        !initialLinkedGroupId.isNullOrBlank() &&
                        selectedRecurringGroupId.isNullOrBlank() &&
                        selectedOneOffBillId.isNullOrBlank()
                    val clearTarget = existing != null &&
                        hasLinkedBill &&
                        parsedTarget == null &&
                        existing.targetAmount > 0.0
                    onSave(
                        SavingsGoalFormResult(
                            existingId = existing?.id,
                            name = name,
                            currentAmount = curVal,
                            targetAmount = parsedTarget,
                            targetDate = targetDate.trim().ifBlank { null },
                            registeredType = regType,
                            contributionRoom = roomText.toDoubleOrNull(),
                            roomYear = if (regType != null) (roomYearText.toIntOrNull() ?: defaultRoomYear) else null,
                            linkedRecurringGroupId = selectedRecurringGroupId,
                            linkedBillId = selectedOneOffBillId,
                            clearLinkedRecurringGroupId = clearLinked,
                            clearTargetAmount = clearTarget
                        )
                    )
                    onDismiss()
                }
            ) {
                Text("Save", color = if (canSave) Emerald400 else Zinc400)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = Zinc400) }
        }
    )
}
