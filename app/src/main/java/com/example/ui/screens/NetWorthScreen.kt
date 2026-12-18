package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.InvestmentAccount
import com.example.data.model.InvestmentCategory
import com.example.data.model.NetWorthSnapshotPoint
import com.example.domain.FormatUtils
import com.example.domain.NetWorthEngine
import com.example.domain.NetWorthSummary
import com.example.domain.NetWorthTimeframe
import com.example.ui.components.AmountActionDialog
import com.example.ui.components.AnimatedCurrencyText
import com.example.ui.components.AssetAllocationCard
import com.example.ui.components.CompactSummaryBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassPanel
import com.example.ui.components.MoneyText
import com.example.ui.components.NetWorthHistoryChartCard
import com.example.ui.components.NetWorthHistoryTimelineCard
import com.example.ui.components.NetWorthSnapshotEditorDialog
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.StaggeredEntryContainer
import com.example.ui.components.SummaryMetric
import com.example.ui.components.assetSliceColor
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Sky400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel

private enum class NetWorthTab(val label: String) {
    NET_WORTH("Net Worth"),
    INVESTMENTS("Investments")
}

@Composable
fun NetWorthScreen(
    uiState: FinTrackUiState,
    viewModel: FinTrackViewModel
) {
    var activeTab by remember { mutableStateOf(NetWorthTab.NET_WORTH) }
    var timeframe by remember { mutableStateOf(NetWorthTimeframe.M6) }
    var selectedChartDate by remember { mutableStateOf<String?>(null) }
    var showAccountEditor by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<InvestmentAccount?>(null) }
    var quickUpdateAccount by remember { mutableStateOf<InvestmentAccount?>(null) }
    var showSnapshotEditor by remember { mutableStateOf(false) }
    var editingSnapshot by remember { mutableStateOf<NetWorthSnapshotPoint?>(null) }

    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val isSignedIn = connectionState.authMode == AuthMode.CONNECTED
    val serverHistoryNonEmpty = uiState.serverNetWorthHistory?.takeIf { it.isNotEmpty() }
    val usingServerHistory = isSignedIn && serverHistoryNonEmpty != null

    LaunchedEffect(isSignedIn) {
        if (isSignedIn) {
            viewModel.refreshNetWorthHistory()
        }
    }

    val summary = remember(uiState.snapshot, timeframe, isSignedIn, serverHistoryNonEmpty) {
        NetWorthEngine.analyze(
            snapshot = uiState.snapshot,
            timeframe = timeframe,
            overrideHistoryPoints = if (isSignedIn) serverHistoryNonEmpty else null
        )
    }
    val savedSnapshotDates = remember(uiState.snapshot.settings.netWorthHistory, usingServerHistory) {
        if (usingServerHistory) emptySet()
        else uiState.snapshot.settings.netWorthHistory.map { it.date }.toSet()
    }
    val investments = uiState.snapshot.settings.investmentAccounts

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Net Worth",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Zinc100,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                PrimaryActionButton(
                    text = "Add Asset",
                    icon = Icons.Outlined.Add,
                    onClick = {
                        editingAccount = null
                        showAccountEditor = true
                    },
                    testTag = "networth_add_investment_button"
                )
            }
        }

        // Capsule Two-Tab Switcher
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(Zinc850)
                    .border(0.75.dp, GlassBorder, RoundedCornerShape(999.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                NetWorthTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) Zinc100 else Color.Transparent)
                            .clickable { activeTab = tab }
                            .testTag("networth_tab_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        val badgeSuffix = if (tab == NetWorthTab.INVESTMENTS && investments.isNotEmpty()) {
                            " (${investments.size})"
                        } else ""
                        Text(
                            text = "${tab.label}$badgeSuffix",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Zinc950 else Zinc400
                        )
                    }
                }
            }
        }

        // Animated Tab Content
        if (activeTab == NetWorthTab.NET_WORTH) {
            item {
                StaggeredEntryContainer(index = 0) {
                    NetWorthHeroCard(
                        summary = summary,
                        snapshotCount = if (usingServerHistory) summary.historyPoints.size else uiState.snapshot.settings.netWorthHistory.size,
                        isServerHistory = usingServerHistory,
                        onLogSnapshot = { viewModel.captureNetWorthSnapshot() }
                    )
                }
            }

            item {
                StaggeredEntryContainer(index = 1) {
                    NetWorthHistoryChartCard(
                        summary = summary,
                        timeframe = timeframe,
                        onSelectTimeframe = { timeframe = it },
                        externalSelectedDate = selectedChartDate,
                        onSelectedDateChanged = { selectedChartDate = it }
                    )
                }
            }

            item {
                StaggeredEntryContainer(index = 2) {
                    NetWorthHistoryTimelineCard(
                        historyPoints = summary.historyPoints,
                        savedDates = savedSnapshotDates,
                        selectedDate = selectedChartDate,
                        onSelectDate = { date ->
                            selectedChartDate = if (selectedChartDate == date) null else date
                        },
                        onAddSnapshot = {
                            editingSnapshot = null
                            showSnapshotEditor = true
                        },
                        onEditSnapshot = { pt ->
                            editingSnapshot = pt
                            showSnapshotEditor = true
                        },
                        onDeleteSnapshot = { date ->
                            if (selectedChartDate == date) selectedChartDate = null
                            viewModel.deleteNetWorthSnapshot(date)
                        }
                    )
                }
            }

            item {
                StaggeredEntryContainer(index = 3) {
                    AssetAllocationCard(summary = summary)
                }
            }

            item {
                StaggeredEntryContainer(index = 4) {
                    BalanceSheetBreakdownCard(summary = summary)
                }
            }
        } else {
            // Investments Portfolio Tab
            item {
                val gainColor = if (summary.unrealizedGain >= 0.0) Emerald400 else Rose400
                val returnSign = if (summary.unrealizedGainPercent >= 0.0) "+" else ""
                StaggeredEntryContainer(index = 0) {
                    CompactSummaryBar(
                        items = listOf(
                            SummaryMetric(
                                label = "Portfolio",
                                value = FormatUtils.formatCurrency(summary.totalInvestments, false),
                                valueColor = Zinc100,
                                animatedAmount = summary.totalInvestments
                            ),
                            SummaryMetric(
                                label = "Gain / Loss",
                                value = FormatUtils.formatSignedCurrency(summary.unrealizedGain, false),
                                valueColor = gainColor
                            ),
                            SummaryMetric(
                                label = "Return",
                                value = "$returnSign${"%.1f".format(summary.unrealizedGainPercent)}%",
                                valueColor = gainColor
                            )
                        )
                    )
                }
            }

            if (investments.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Outlined.ShowChart,
                        title = "No investment accounts yet",
                        description = "Track your TFSA, RRSP, brokerage ETFs, crypto, or real estate equity to include them in your live net worth.",
                        actionLabel = "Add Investment",
                        onAction = {
                            editingAccount = null
                            showAccountEditor = true
                        },
                        testTag = "investments_empty_add_button"
                    )
                }
            } else {
                items(investments.sortedByDescending { it.currentValue }, key = { it.id }) { acct ->
                    InvestmentAccountCard(
                        account = acct,
                        portfolioTotal = summary.totalInvestments,
                        onQuickUpdate = { quickUpdateAccount = acct },
                        onEdit = {
                            editingAccount = acct
                            showAccountEditor = true
                        },
                        onDelete = { viewModel.deleteInvestmentAccount(acct.id) }
                    )
                }
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }

    if (showAccountEditor) {
        InvestmentAccountEditorDialog(
            existing = editingAccount,
            onDismiss = { showAccountEditor = false },
            onSave = { existingId, name, institution, category, currentValue, costBasis, notes ->
                viewModel.saveInvestmentAccount(
                    existingId = existingId,
                    name = name,
                    institution = institution,
                    category = category,
                    currentValue = currentValue,
                    costBasis = costBasis,
                    tickerOrNotes = notes
                )
            }
        )
    }

    quickUpdateAccount?.let { acct ->
        AmountActionDialog(
            title = "Update ${acct.name}",
            subtitle = "Enter the latest market value. Your net worth history for today will update automatically.",
            confirmLabel = "Update Value",
            initialAmount = "%.2f".format(acct.currentValue),
            allowZero = true,
            onDismiss = { quickUpdateAccount = null },
            onConfirm = { newVal -> viewModel.updateInvestmentValue(acct.id, newVal) }
        )
    }

    if (showSnapshotEditor) {
        NetWorthSnapshotEditorDialog(
            existing = editingSnapshot,
            currentSummary = summary,
            onDismiss = { showSnapshotEditor = false },
            onSave = { date, cashAndSavings, investmentsVal, liabilitiesVal ->
                viewModel.saveNetWorthSnapshot(
                    date = date,
                    cashAndSavings = cashAndSavings,
                    investmentsValue = investmentsVal,
                    totalLiabilities = liabilitiesVal
                )
            }
        )
    }
}

@Composable
private fun NetWorthHeroCard(
    summary: NetWorthSummary,
    snapshotCount: Int,
    isServerHistory: Boolean = false,
    onLogSnapshot: () -> Unit
) {
    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        borderColor = if (summary.netWorth >= 0.0) EmeraldBorder else RoseBorder
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TOTAL NET WORTH",
                style = MaterialTheme.typography.labelSmall,
                color = Zinc400
            )
            Text(
                text = if (isServerHistory) {
                    "Server history ($snapshotCount mo)"
                } else {
                    "$snapshotCount saved snapshot${if (snapshotCount == 1) "" else "s"}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isServerHistory) Emerald400 else Zinc500
            )
        }
        Spacer(Modifier.height(6.dp))
        AnimatedCurrencyText(
            amount = summary.netWorth,
            color = if (summary.netWorth >= 0.0) Zinc100 else Rose400,
            style = MaterialTheme.typography.displaySmall,
            showCents = false
        )
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = GlassBorder)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column {
                    Text("Cash & Savings", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                    MoneyText(
                        text = FormatUtils.formatCurrency(summary.checkingBalance + summary.savingsBalance, false),
                        color = Sky400,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Column {
                    Text("Investments", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                    MoneyText(
                        text = FormatUtils.formatCurrency(summary.totalInvestments, false),
                        color = Emerald400,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            if (!isServerHistory) {
                SecondaryActionButton(
                    text = "Log Today",
                    icon = Icons.Outlined.BookmarkAdded,
                    onClick = onLogSnapshot,
                    contentColor = Emerald400,
                    testTag = "networth_log_snapshot_button"
                )
            }
        }
    }
}

@Composable
private fun BalanceSheetBreakdownCard(summary: NetWorthSummary) {
    GlassPanel(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "BALANCE SHEET BREAKDOWN",
            style = MaterialTheme.typography.labelSmall,
            color = Zinc400
        )
        Spacer(Modifier.height(12.dp))

        BalanceLineItem("Checking Balance", summary.checkingBalance, Emerald400)
        BalanceLineItem("Savings Goals", summary.savingsBalance, Emerald400)
        BalanceLineItem("Investment Portfolio", summary.totalInvestments, Emerald400)

        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = GlassBorder)
        Spacer(Modifier.height(6.dp))

        BalanceLineItem("Active Debts & Loans", -summary.totalActiveDebt, Rose400)
        BalanceLineItem("Credit Card Balances", -summary.totalCardBalances, Rose400)

        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = GlassBorder)
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Net Worth",
                style = MaterialTheme.typography.titleSmall,
                color = Zinc100,
                fontWeight = FontWeight.SemiBold
            )
            MoneyText(
                text = FormatUtils.formatCurrency(summary.netWorth),
                color = if (summary.netWorth >= 0.0) Emerald400 else Rose400,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

@Composable
private fun BalanceLineItem(label: String, value: Double, accent: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = Zinc300)
        MoneyText(
            text = if (value < 0) "-${FormatUtils.formatCurrency(-value)}" else FormatUtils.formatCurrency(value),
            color = if (value == 0.0) Zinc500 else accent,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun InvestmentAccountCard(
    account: InvestmentAccount,
    portfolioTotal: Double,
    onQuickUpdate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val gain = account.currentValue - account.costBasis
    val gainPct = if (account.costBasis > 0.0) (gain / account.costBasis) * 100.0 else null
    val isGainPositive = gain >= 0.0
    val gainColor = if (isGainPositive) Emerald400 else Rose400
    val weightPct = if (portfolioTotal > 0.0) (account.currentValue / portfolioTotal) * 100.0 else 0.0
    val catColor = assetSliceColor(account.category.name.lowercase())

    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("investment_card_${account.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = account.category.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = catColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(catColor.copy(alpha = 0.14f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                    if (weightPct > 0.5) {
                        Text(
                            text = "${"%.0f".format(weightPct)}% of portfolio",
                            style = MaterialTheme.typography.labelSmall,
                            color = Zinc500
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = Zinc100,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (account.institution.isNotBlank()) {
                    Text(
                        text = account.institution,
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc400,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                MoneyText(
                    text = FormatUtils.formatCurrency(account.currentValue),
                    color = Zinc100,
                    style = MaterialTheme.typography.titleMedium
                )
                if (account.costBasis > 0.0) {
                    Spacer(Modifier.height(4.dp))
                    val pctText = gainPct?.let {
                        val s = if (it >= 0) "+" else ""
                        " ($s${"%.1f".format(it)}%)"
                    } ?: ""
                    Text(
                        text = "${FormatUtils.formatSignedCurrency(gain, false)}$pctText",
                        style = MaterialTheme.typography.labelSmall,
                        color = gainColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isGainPositive) EmeraldSurface else RoseSurface)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        if (account.tickerOrNotes.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = account.tickerOrNotes,
                style = MaterialTheme.typography.bodySmall,
                color = Zinc400,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = GlassBorder)
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (account.costBasis > 0.0) {
                        "Cost basis ${FormatUtils.formatCurrency(account.costBasis, false)}"
                    } else {
                        "Updated ${FormatUtils.formatShortDate(account.lastUpdatedDate)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc500
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                SecondaryActionButton(
                    text = "Update",
                    icon = Icons.Outlined.Sync,
                    onClick = onQuickUpdate,
                    contentColor = Emerald400,
                    testTag = "investment_update_${account.id}"
                )
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("investment_edit_${account.id}")
                ) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = "Edit ${account.name}",
                        tint = Zinc400,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("investment_delete_${account.id}")
                ) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete ${account.name}",
                        tint = Zinc500,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InvestmentAccountEditorDialog(
    existing: InvestmentAccount?,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        name: String,
        institution: String,
        category: InvestmentCategory,
        currentValue: Double,
        costBasis: Double,
        tickerOrNotes: String
    ) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var institution by remember { mutableStateOf(existing?.institution ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: InvestmentCategory.STOCKS_ETFS) }
    var valueText by remember { mutableStateOf(existing?.currentValue?.let { "%.2f".format(it) } ?: "") }
    var costBasisText by remember { mutableStateOf(existing?.costBasis?.takeIf { it > 0.0 }?.let { "%.2f".format(it) } ?: "") }
    var tickerOrNotes by remember { mutableStateOf(existing?.tickerOrNotes ?: "") }

    val parsedValue = valueText.toDoubleOrNull()
    val parsedBasis = costBasisText.toDoubleOrNull() ?: 0.0
    val canSave = name.isNotBlank() && parsedValue != null && parsedValue >= 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        title = {
            Text(
                text = if (existing == null) "Add Investment Account" else "Edit Investment Account",
                style = MaterialTheme.typography.titleLarge
            )
        },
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
                    label = { Text("Account Name (e.g. TFSA ETFs)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("investment_name_input")
                )
                OutlinedTextField(
                    value = institution,
                    onValueChange = { institution = it },
                    label = { Text("Institution / Broker (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = valueText,
                        onValueChange = { valueText = it },
                        label = { Text("Current Value ($)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("investment_value_input")
                    )
                    OutlinedTextField(
                        value = costBasisText,
                        onValueChange = { costBasisText = it },
                        label = { Text("Cost Basis ($)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Asset Class", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    InvestmentCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Emerald400,
                                selectedLabelColor = Zinc950,
                                containerColor = Zinc800,
                                labelColor = Zinc400
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = tickerOrNotes,
                    onValueChange = { tickerOrNotes = it },
                    label = { Text("Holdings / Tickers / Notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        existing?.id,
                        name,
                        institution,
                        category,
                        parsedValue ?: 0.0,
                        parsedBasis.coerceAtLeast(0.0),
                        tickerOrNotes
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("investment_save_button")
            ) {
                Text("Save", color = if (canSave) Emerald400 else Zinc400)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Zinc400)
            }
        }
    )
}
