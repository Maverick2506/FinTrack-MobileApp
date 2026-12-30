package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Transaction
import com.example.domain.Categories
import com.example.domain.FormatUtils
import com.example.domain.NetWorthEngine
import com.example.domain.NetWorthTimeframe
import com.example.ui.components.AmountActionDialog
import com.example.ui.components.AnimatedCurrencyText
import com.example.ui.components.AnimatedMonthLabel
import com.example.ui.components.BudgetAlertSettingsCard
import com.example.ui.components.BudgetWarningBanner
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.CompactSummaryBar
import com.example.ui.components.ExpenseCategoryBreakdownCard
import com.example.ui.components.FinTrackProgressBar
import com.example.ui.components.GlassPanel
import com.example.ui.components.MoneyText
import com.example.ui.components.MonthlyTrendsBarChart
import com.example.ui.components.NetWorthHistoryChartCard
import com.example.ui.components.StaggeredEntryContainer
import com.example.ui.components.SummaryMetric
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel

private enum class AnalyticsTab(val label: String) {
    SPENDING("Spending"),
    BUDGETS("Budgets"),
    TRENDS("Trends")
}

@Composable
fun ReportsScreen(
    uiState: FinTrackUiState,
    viewModel: FinTrackViewModel,
    openBudgetsTabRequested: Boolean = false,
    onConsumedBudgetsTabRequest: () -> Unit = {},
    openSpendingTabRequested: Boolean = false,
    onConsumedSpendingTabRequest: () -> Unit = {},
    onOpenAddTransaction: (Transaction?) -> Unit = {},
    onNavigateToNetWorth: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {}
) {
    var activeTab by remember { mutableStateOf(AnalyticsTab.SPENDING) }
    var editingBudgetCategory by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(openBudgetsTabRequested) {
        if (openBudgetsTabRequested) {
            activeTab = AnalyticsTab.BUDGETS
            onConsumedBudgetsTabRequest()
        }
    }

    LaunchedEffect(openSpendingTabRequested) {
        if (openSpendingTabRequested) {
            activeTab = AnalyticsTab.SPENDING
            onConsumedSpendingTabRequest()
        }
    }

    val displayIncome = uiState.analyticsIncome
    val displayExpenses = uiState.analyticsExpenses
    val savingsRate: Double? = if (displayIncome != null && displayExpenses != null) {
        if (displayIncome > 0.0) {
            ((displayIncome - displayExpenses) / displayIncome) * 100.0
        } else 0.0
    } else null

    val budgetMap = remember(uiState.snapshot.budgets) {
        uiState.snapshot.budgets.associate { it.category to it.monthlyLimit }
    }
    val spendingMap = remember(uiState.spendingByCategory) {
        uiState.spendingByCategory.associate { it.category to it.amount }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header + Month Switcher
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Analytics",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Zinc100
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.prevMonth() }) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month", tint = Zinc400)
                    }
                    AnimatedMonthLabel(
                        yearMonth = uiState.selectedMonth,
                        labelProvider = { FormatUtils.formatYearMonthShort(it) },
                        style = MaterialTheme.typography.titleSmall,
                        color = Zinc100
                    )
                    IconButton(onClick = { viewModel.nextMonth() }) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month", tint = Zinc400)
                    }
                }
            }
        }

        // Summary Bar with staggered entry + rolling numbers
        item {
            StaggeredEntryContainer(index = 0) {
                CompactSummaryBar(
                    items = listOf(
                        SummaryMetric(
                            label = "Income",
                            value = displayIncome?.let { FormatUtils.formatCurrency(it, false) } ?: "—",
                            valueColor = if (displayIncome != null) Emerald400 else Zinc400,
                            animatedAmount = displayIncome
                        ),
                        SummaryMetric(
                            label = "Spending",
                            value = displayExpenses?.let { FormatUtils.formatCurrency(it, false) } ?: "—",
                            valueColor = if (displayExpenses != null) Rose400 else Zinc400,
                            animatedAmount = displayExpenses
                        ),
                        SummaryMetric(
                            label = "Save Rate",
                            value = savingsRate?.let { "${it.toInt()}%" } ?: "—",
                            valueColor = when {
                                savingsRate == null -> Zinc400
                                savingsRate >= 20.0 -> Emerald400
                                savingsRate >= 0 -> Zinc100
                                else -> Rose400
                            },
                            animatedPercent = savingsRate
                        )
                    )
                )
            }
        }

        // Capsule Segmented Tab Switcher + Animated Budget Banner
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                        .background(Zinc850)
                        .border(0.75.dp, GlassBorder, RoundedCornerShape(999.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AnalyticsTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (selected) Zinc100 else Color.Transparent)
                                .clickable { activeTab = tab }
                                .testTag("analytics_tab_${tab.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) Zinc950 else Zinc400
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = uiState.visibleBudgetAlerts.isNotEmpty(),
                    enter = fadeIn(tween(220)) + expandVertically(),
                    exit = fadeOut(tween(180)) + shrinkVertically()
                ) {
                    if (uiState.visibleBudgetAlerts.isNotEmpty()) {
                        Box(modifier = Modifier.padding(top = 14.dp)) {
                            BudgetWarningBanner(
                                alerts = uiState.visibleBudgetAlerts,
                                warningThresholdPercent = uiState.budgetWarningThresholdPercent,
                                notificationsEnabled = uiState.budgetNotificationsEnabled,
                                hasNotificationPermission = uiState.hasNotificationPermission,
                                onRequestNotificationPermission = onRequestNotificationPermission,
                                onReviewBudgets = if (activeTab != AnalyticsTab.BUDGETS) ({ activeTab = AnalyticsTab.BUDGETS }) else null,
                                onDismiss = { viewModel.dismissCurrentBudgetBanner() }
                            )
                        }
                    }
                }
            }
        }

        // Smooth directional tab transitions across Spending, Budgets, and Trends
        item {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val enter = slideInHorizontally(
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        initialOffsetX = { if (forward) it / 5 else -it / 5 }
                    ) + fadeIn(tween(240))
                    val exit = slideOutHorizontally(
                        animationSpec = tween(190, easing = FastOutSlowInEasing),
                        targetOffsetX = { if (forward) -it / 5 else it / 5 }
                    ) + fadeOut(tween(160))
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "analytics_tab_transition"
            ) { tab ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (tab) {
                        AnalyticsTab.SPENDING -> {
                            StaggeredEntryContainer(index = 1) {
                                ExpenseCategoryBreakdownCard(
                                    items = uiState.spendingByCategory,
                                    totalExpenses = uiState.monthExpenses,
                                    monthLabel = FormatUtils.formatYearMonthShort(uiState.selectedMonth),
                                    warningThresholdPercent = uiState.budgetWarningThresholdPercent,
                                    compact = false,
                                    onEditTransaction = { onOpenAddTransaction(it) },
                                    onAddExpense = { onOpenAddTransaction(null) }
                                )
                            }
                        }

                        AnalyticsTab.BUDGETS -> {
                            StaggeredEntryContainer(index = 0) {
                                BudgetAlertSettingsCard(
                                    warningThresholdPercent = uiState.budgetWarningThresholdPercent,
                                    notificationsEnabled = uiState.budgetNotificationsEnabled,
                                    hasNotificationPermission = uiState.hasNotificationPermission,
                                    onSelectThreshold = { viewModel.updateBudgetWarningThreshold(it) },
                                    onToggleNotifications = { enabled ->
                                        if (enabled && !uiState.hasNotificationPermission) {
                                            onRequestNotificationPermission()
                                        } else {
                                            viewModel.updateBudgetNotificationsEnabled(enabled)
                                        }
                                    },
                                    onRequestPermission = onRequestNotificationPermission
                                )
                            }
                            StaggeredEntryContainer(index = 1) {
                                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                    Text("MONTHLY CATEGORY BUDGETS", style = MaterialTheme.typography.labelSmall, color = Zinc400)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Tap any category to set or update its monthly limit.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Zinc500
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Categories.EXPENSE_CATEGORIES.forEachIndexed { idx, cat ->
                                        val spent = spendingMap[cat] ?: 0.0
                                        val limit = budgetMap[cat]
                                        val pct = if (limit != null && limit > 0.0) (spent / limit) * 100.0 else 0.0
                                        val isExceeded = limit != null && limit > 0.0 && pct >= 100.0
                                        val isApproaching = limit != null && limit > 0.0 && !isExceeded && pct >= uiState.budgetWarningThresholdPercent
                                        val barColor = when {
                                            limit == null -> Zinc500
                                            isExceeded -> Rose400
                                            isApproaching -> Amber400
                                            else -> Emerald400
                                        }
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { editingBudgetCategory = cat }
                                                .padding(vertical = 10.dp)
                                                .testTag("budget_row_${cat.lowercase().replace(" ", "_")}"),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                CategoryIconBadge(category = cat, size = 34.dp)
                                                Spacer(Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(cat, style = MaterialTheme.typography.titleSmall, color = Zinc100)
                                                        if (isExceeded) {
                                                            Text(
                                                                text = "OVER LIMIT",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = Rose400,
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(4.dp))
                                                                    .background(RoseSurface)
                                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                                            )
                                                        } else if (isApproaching) {
                                                            Text(
                                                                text = "${pct.toInt()}% USED",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = Amber400,
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(4.dp))
                                                                    .background(AmberSurface)
                                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = if (limit != null) {
                                                            "${FormatUtils.formatCurrency(spent, false)} of ${FormatUtils.formatCurrency(limit, false)}"
                                                        } else {
                                                            "${FormatUtils.formatCurrency(spent, false)} spent · No limit"
                                                        },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (limit != null) barColor else Zinc500
                                                    )
                                                }
                                                Icon(
                                                    Icons.Outlined.Edit,
                                                    contentDescription = "Edit $cat budget",
                                                    tint = Zinc400,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            if (limit != null && limit > 0.0) {
                                                FinTrackProgressBar(progress = (pct / 100.0).toFloat(), color = barColor)
                                            }
                                        }
                                        if (idx < Categories.EXPENSE_CATEGORIES.lastIndex) {
                                            HorizontalDivider(color = GlassBorder)
                                        }
                                    }
                                }
                            }
                        }

                        AnalyticsTab.TRENDS -> {
                            StaggeredEntryContainer(index = 0) {
                                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("6-MONTH INCOME VS SPENDING", style = MaterialTheme.typography.labelSmall, color = Zinc400)
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            LegendDot("Income", Emerald400)
                                            LegendDot("Expenses", Rose400)
                                        }
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    MonthlyTrendsBarChart(trends = uiState.sixMonthTrends)
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceAround
                                    ) {
                                        uiState.sixMonthTrends.forEach { pt ->
                                            Text(pt.label, style = MaterialTheme.typography.labelSmall, color = Zinc400)
                                        }
                                    }
                                }
                            }

                            StaggeredEntryContainer(index = 1) {
                                var nwTimeframe by remember { mutableStateOf(NetWorthTimeframe.M6) }
                                val nwSummary = remember(uiState.snapshot, nwTimeframe) {
                                    NetWorthEngine.analyze(uiState.snapshot, nwTimeframe)
                                }
                                NetWorthHistoryChartCard(
                                    summary = nwSummary,
                                    timeframe = nwTimeframe,
                                    onSelectTimeframe = { nwTimeframe = it }
                                )
                            }

                            StaggeredEntryContainer(index = 2) {
                                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("NET WORTH SNAPSHOT", style = MaterialTheme.typography.labelSmall, color = Zinc400)
                                        TextButton(
                                            onClick = onNavigateToNetWorth,
                                            modifier = Modifier.testTag("reports_open_networth_button")
                                        ) {
                                            Text("Open Tracker", style = MaterialTheme.typography.labelMedium, color = Emerald400)
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    AnimatedCurrencyText(
                                        amount = uiState.netWorth,
                                        color = if (uiState.netWorth >= 0) Emerald400 else Rose400,
                                        style = MaterialTheme.typography.headlineMedium
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    HorizontalDivider(color = GlassBorder)
                                    Spacer(Modifier.height(10.dp))
                                    NetWorthBreakdownRow("Primary Checking", uiState.checkingBalance, Zinc100)
                                    NetWorthBreakdownRow("Savings Goals", uiState.totalSavings, Emerald400)
                                    NetWorthBreakdownRow("Investments", uiState.totalInvestments, Emerald400)
                                    NetWorthBreakdownRow("Credit Cards", -uiState.totalCardBalances, Rose400)
                                    NetWorthBreakdownRow("Active Debts", -uiState.totalActiveDebt, Rose400)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    editingBudgetCategory?.let { cat ->
        val existingLimit = budgetMap[cat]
        AmountActionDialog(
            title = "$cat Budget",
            subtitle = "Set a monthly spending limit for $cat.",
            confirmLabel = "Save Limit",
            initialAmount = existingLimit?.let { "%.0f".format(it) } ?: "",
            onDismiss = { editingBudgetCategory = null },
            onConfirm = { viewModel.saveBudget(cat, it) },
            secondaryDestructiveLabel = if (existingLimit != null) "Remove limit" else null,
            onSecondaryDestructive = if (existingLimit != null) {
                { viewModel.deleteBudget(cat) }
            } else null
        )
    }
}

@Composable
private fun LegendDot(label: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = Zinc400)
    }
}

@Composable
private fun NetWorthBreakdownRow(label: String, amount: Double, color: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Zinc300)
        MoneyText(
            text = FormatUtils.formatSignedCurrency(amount),
            color = color,
            style = MaterialTheme.typography.titleSmall
        )
    }
}
