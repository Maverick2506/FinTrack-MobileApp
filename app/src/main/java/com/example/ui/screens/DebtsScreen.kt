package com.example.ui.screens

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
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.example.data.model.Debt
import com.example.data.model.Recurrence
import com.example.domain.DebtMath
import com.example.domain.FormatUtils
import com.example.domain.PayoffStrategy
import com.example.ui.components.AmountActionDialog
import com.example.ui.components.AnimatedCurrencyText
import com.example.ui.components.CompactSummaryBar
import com.example.ui.components.DatePickerField
import com.example.ui.components.DebtPayoffPlannerSection
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FinTrackProgressBar
import com.example.ui.components.GlassPanel
import com.example.ui.components.MoneyText
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.SummaryMetric
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.Sky400
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.AccountCloseDialog
import com.example.ui.components.CloseAccountKind
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

private enum class DebtsTab(val label: String) {
    ACCOUNTS("Accounts"),
    PLANNER("Payoff Planner")
}

@Composable
fun DebtsScreen(
    uiState: FinTrackUiState,
    viewModel: FinTrackViewModel
) {
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val isSignedIn = connectionState.authMode == AuthMode.CONNECTED
    val allDebts = uiState.snapshot.debts
    val activeDebts = remember(allDebts) { allDebts.filter { it.isActive && it.totalRemaining > 0.0 } }
    val archivedDebts = remember(allDebts) { allDebts.filter { !it.isActive || it.totalRemaining <= 0.0 } }
    val hasCardBalances = remember(uiState.snapshot.creditCards) {
        uiState.snapshot.creditCards.any { it.currentBalance > 0.0 }
    }

    var activeTab by remember { mutableStateOf(DebtsTab.ACCOUNTS) }
    var strategy by remember { mutableStateOf(PayoffStrategy.AVALANCHE) }
    var showEditor by remember { mutableStateOf(false) }
    var editingDebt by remember { mutableStateOf<Debt?>(null) }
    var payingDebt by remember { mutableStateOf<Debt?>(null) }
    var syncingDebt by remember { mutableStateOf<Debt?>(null) }
    var closingDebt by remember { mutableStateOf<Debt?>(null) }
    var showArchived by remember { mutableStateOf(false) }

    val totalRemaining = activeDebts.sumOf { max(0.0, it.totalRemaining) }
    val totalPrincipal = allDebts.sumOf { it.totalAmount }
    val totalPaid = max(0.0, totalPrincipal - totalRemaining)
    val totalMonthly = activeDebts.sumOf { DebtMath.normalizeMonthlyPayment(it.monthlyPayment, it.paymentFrequency) }
    val avgApr = remember(activeDebts) { DebtMath.weightedAverageApr(activeDebts) }

    val priorityRankMap = remember(activeDebts, strategy) {
        DebtMath.simulate(activeDebts, 0.0, strategy).perDebt.associate { it.id to it.priorityRank }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Header + Borderless Hero Balance
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Debts",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Zinc100
                    )
                    PrimaryActionButton(
                        text = "Add Debt",
                        icon = Icons.Outlined.Add,
                        onClick = {
                            editingDebt = null
                            showEditor = true
                        },
                        testTag = "debts_add_button"
                    )
                }

                if (allDebts.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Total remaining",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Zinc400
                    )
                    Spacer(Modifier.height(2.dp))
                    AnimatedCurrencyText(
                        amount = totalRemaining,
                        showCents = false,
                        color = Zinc100,
                        style = MaterialTheme.typography.displaySmall
                    )
                    Spacer(Modifier.height(6.dp))
                    val caption = buildString {
                        append("Paid off ${FormatUtils.formatCurrency(totalPaid, false)}")
                        append("  ·  ${FormatUtils.formatCurrency(totalMonthly, false)}/mo")
                        if (avgApr > 0.0) append("  ·  %.1f%% avg APR".format(avgApr))
                    }
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc500
                    )
                }
            }
        }

        // Capsule Tab Switcher: Accounts vs Payoff Planner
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
                DebtsTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) Zinc100 else Color.Transparent)
                            .clickable { activeTab = tab }
                            .testTag("debts_tab_${tab.name.lowercase()}"),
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
        }

        when (activeTab) {
            DebtsTab.ACCOUNTS -> {
                if (allDebts.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.AccountBalance,
                            title = "No active debts recorded",
                            description = "Track loans, balances, APRs, and compare Snowball vs. Avalanche payoff schedules.",
                            actionLabel = "Add First Debt",
                            onAction = {
                                editingDebt = null
                                showEditor = true
                            },
                            secondaryActionLabel = if (hasCardBalances) "Open Planner" else null,
                            onSecondaryAction = if (hasCardBalances) ({ activeTab = DebtsTab.PLANNER }) else null,
                            testTag = "debts_empty_add_button"
                        )
                    }
                } else {
                    if (activeDebts.isEmpty()) {
                        item {
                            GlassPanel(modifier = Modifier.fillMaxWidth(), borderColor = EmeraldBorder) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = Emerald400, modifier = Modifier.size(28.dp))
                                    Column {
                                        Text("You are debt free!", style = MaterialTheme.typography.titleMedium, color = Zinc100)
                                        Text("All recorded debts have been paid in full.", style = MaterialTheme.typography.bodySmall, color = Zinc400)
                                    }
                                }
                            }
                        }
                    } else {
                        items(activeDebts, key = { it.id }) { debt ->
                            val singleSim = remember(debt) { DebtMath.simulate(listOf(debt), 0.0) }
                            val detail = singleSim.perDebt.firstOrNull()
                            val displayRemaining = max(0.0, debt.totalRemaining)
                            val progress = if (debt.totalAmount > 0.0) {
                                ((debt.totalAmount - displayRemaining) / debt.totalAmount).coerceIn(0.0, 1.0)
                            } else 0.0
                            val paidAmt = max(0.0, debt.totalAmount - displayRemaining)
                            val rank = priorityRankMap[debt.id]

                            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(debt.name, style = MaterialTheme.typography.titleMedium, color = Zinc100)
                                            if (rank != null && activeDebts.size > 1) {
                                                val isFirst = rank == 1
                                                val accent = if (strategy == PayoffStrategy.AVALANCHE) Emerald400 else Sky400
                                                val bg = if (strategy == PayoffStrategy.AVALANCHE) EmeraldSurface else SkySurface
                                                Text(
                                                    text = if (isFirst) "#1 ${strategy.shortName}" else "#$rank",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isFirst) accent else Zinc400,
                                                    fontWeight = if (isFirst) FontWeight.SemiBold else FontWeight.Normal,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (isFirst) bg else Zinc850)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = buildString {
                                                append("${FormatUtils.formatCurrency(debt.monthlyPayment)}/${debt.paymentFrequency.label.lowercase()}")
                                                debt.interestRate?.let { append(" · %.2f%% APR".format(it)) }
                                                if (debt.autoPay) append(" · Auto-Pay")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Zinc400
                                        )
                                        if (!debt.nextDueDate.isNullOrBlank()) {
                                            Text(
                                                text = "Next payment: ${FormatUtils.formatShortDateWithYear(debt.nextDueDate)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Emerald400
                                            )
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            editingDebt = debt
                                            showEditor = true
                                        }) {
                                            Icon(Icons.Outlined.Edit, contentDescription = "Edit ${debt.name}", tint = Zinc400, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                if (isSignedIn) closingDebt = debt
                                                else viewModel.deleteDebt(debt.id)
                                            },
                                            modifier = Modifier.testTag("delete_debt_${debt.id}")
                                        ) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete ${debt.name}", tint = Zinc500, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }

                                Spacer(Modifier.height(10.dp))
                                Text("Remaining", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                                MoneyText(
                                    text = FormatUtils.formatCurrency(displayRemaining),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Zinc100
                                )

                                Spacer(Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${FormatUtils.formatCurrency(paidAmt, false)} paid", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                                    Text("${(progress * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall, color = Zinc400)
                                }
                                Spacer(Modifier.height(5.dp))
                                FinTrackProgressBar(progress = progress.toFloat(), color = Rose400)

                                if (detail != null) {
                                    Spacer(Modifier.height(8.dp))
                                    if (!detail.isSolvent) {
                                        Text(
                                            text = "Payment does not cover monthly interest (${FormatUtils.formatCurrency(detail.solvencyInterest)}/mo)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Rose400
                                        )
                                    } else if (detail.payoffMonth != null) {
                                        Text(
                                            text = "Est. payoff in ~${detail.payoffMonth} mo (${FormatUtils.formatMonthYear(detail.payoffDate)}) · ${FormatUtils.formatCurrency(detail.totalInterest, false)} interest",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Zinc400
                                        )
                                    }
                                }

                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SecondaryActionButton(
                                        text = "Sync",
                                        icon = Icons.Outlined.Refresh,
                                        onClick = { syncingDebt = debt },
                                        modifier = Modifier.weight(1f)
                                    )
                                    PrimaryActionButton(
                                        text = "Pay",
                                        onClick = { payingDebt = debt },
                                        modifier = Modifier.weight(1f),
                                        testTag = "pay_debt_${debt.id}"
                                    )
                                }
                            }
                        }

                        // Shortcut banner into Payoff Planner
                        item {
                            GlassPanel(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { activeTab = DebtsTab.PLANNER }
                                    .testTag("accounts_open_planner_card"),
                                borderColor = EmeraldBorder
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(EmeraldSurface)
                                                .border(1.dp, EmeraldBorder, RoundedCornerShape(10.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Outlined.Calculate, contentDescription = null, tint = Emerald400, modifier = Modifier.size(19.dp))
                                        }
                                        Column {
                                            Text("Snowball vs. Avalanche Planner", style = MaterialTheme.typography.titleSmall, color = Zinc100)
                                            Text("Simulate extra payments, lump sums & payoff order", style = MaterialTheme.typography.bodySmall, color = Zinc400)
                                        }
                                    }
                                    Text("Open", style = MaterialTheme.typography.labelLarge, color = Emerald400)
                                }
                            }
                        }
                    }

                    // Debt Interest Accrual Tracking Switch
                    item {
                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.Percent, contentDescription = null, tint = Zinc400, modifier = Modifier.size(18.dp))
                                    Column {
                                        Text("Track Monthly Interest", style = MaterialTheme.typography.titleSmall, color = Zinc100)
                                        Text("Include APR interest charges on active loans", style = MaterialTheme.typography.bodySmall, color = Zinc400)
                                    }
                                }
                                Switch(
                                    checked = uiState.snapshot.settings.debtInterestEnabled,
                                    onCheckedChange = { viewModel.toggleDebtInterest(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Zinc950,
                                        checkedTrackColor = Emerald400
                                    ),
                                    modifier = Modifier.testTag("debts_interest_tracking_switch")
                                )
                            }
                        }
                    }

                    // Paid Off & Archived Section
                    if (archivedDebts.isNotEmpty()) {
                        item {
                            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clickable { showArchived = !showArchived },
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = Emerald400, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Paid Off & Archived (${archivedDebts.size})", style = MaterialTheme.typography.titleSmall, color = Zinc300)
                                    }
                                    Icon(
                                        if (showArchived) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                        contentDescription = if (showArchived) "Collapse archived" else "Expand archived",
                                        tint = Zinc400
                                    )
                                }
                                if (showArchived) {
                                    Spacer(Modifier.height(10.dp))
                                    archivedDebts.forEachIndexed { idx, d ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(d.name, style = MaterialTheme.typography.titleSmall, color = Zinc300)
                                                Text("${FormatUtils.formatCurrency(d.totalAmount, false)} paid in full", style = MaterialTheme.typography.labelSmall, color = Emerald400)
                                            }
                                            IconButton(onClick = {
                                                if (isSignedIn) closingDebt = d
                                                else viewModel.deleteDebt(d.id)
                                            }) {
                                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete ${d.name}", tint = Zinc500, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        if (idx < archivedDebts.lastIndex) HorizontalDivider(color = GlassBorder)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            DebtsTab.PLANNER -> {
                if (activeDebts.isEmpty() && !hasCardBalances) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Outlined.Calculate,
                            title = "Add a debt to simulate payoff plans",
                            description = "Add at least one active loan or credit card balance to compare Snowball and Avalanche payoff strategies.",
                            actionLabel = "Add Debt",
                            onAction = {
                                editingDebt = null
                                showEditor = true
                            },
                            testTag = "planner_empty_add_debt_button"
                        )
                    }
                } else {
                    item {
                        DebtPayoffPlannerSection(
                            activeDebts = activeDebts,
                            creditCards = uiState.snapshot.creditCards,
                            strategy = strategy,
                            onSelectStrategy = { strategy = it }
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showEditor) {
        DebtEditorDialog(
            existing = editingDebt,
            onDismiss = { showEditor = false },
            onSave = { id, name, total, rem, pay, freq, apr, autoPay, nextDueDate ->
                viewModel.saveDebt(id, name, total, rem, pay, freq, apr, autoPay, nextDueDate)
            }
        )
    }

    payingDebt?.let { debt ->
        val displayRemaining = max(0.0, debt.totalRemaining)
        AmountActionDialog(
            title = "Pay ${debt.name}",
            subtitle = "Remaining balance: ${FormatUtils.formatCurrency(displayRemaining)}. Deducts from Primary Checking.",
            confirmLabel = "Record Payment",
            initialAmount = "%.2f".format(debt.monthlyPayment.coerceAtMost(displayRemaining)),
            onDismiss = { payingDebt = null },
            onConfirm = { viewModel.payDebt(debt.id, it) }
        )
    }

    syncingDebt?.let { debt ->
        val displayRemaining = max(0.0, debt.totalRemaining)
        AmountActionDialog(
            title = "Sync ${debt.name}",
            subtitle = "Enter the exact remaining balance shown on your lender statement.",
            confirmLabel = "Sync Balance",
            initialAmount = "%.2f".format(displayRemaining),
            allowZero = true,
            onDismiss = { syncingDebt = null },
            onConfirm = { viewModel.syncDebt(debt.id, it) }
        )
    }

    closingDebt?.let { debt ->
        AccountCloseDialog(
            accountId = debt.id,
            accountName = debt.name,
            currentBalance = debt.totalRemaining,
            kind = CloseAccountKind.DEBT,
            viewModel = viewModel,
            onDismiss = { closingDebt = null },
            onArchive = { viewModel.deleteDebt(debt.id) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DebtEditorDialog(
    existing: Debt?,
    onDismiss: () -> Unit,
    onSave: (String?, String, Double, Double, Double, Recurrence, Double?, Boolean, String?) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var totalText by remember { mutableStateOf(existing?.totalAmount?.let { "%.2f".format(it) } ?: "") }
    var remText by remember { mutableStateOf(existing?.totalRemaining?.let { "%.2f".format(max(0.0, it)) } ?: "") }
    var payText by remember { mutableStateOf(existing?.monthlyPayment?.let { "%.2f".format(it) } ?: "") }
    var aprText by remember { mutableStateOf(existing?.interestRate?.let { "%.2f".format(it) } ?: "") }
    var frequency by remember { mutableStateOf(existing?.paymentFrequency ?: Recurrence.MONTHLY) }
    var autoPay by remember { mutableStateOf(existing?.autoPay ?: false) }
    var nextDueDate by remember { mutableStateOf(existing?.nextDueDate ?: "") }

    val remVal = remText.toDoubleOrNull()
    val totalVal = totalText.toDoubleOrNull() ?: remVal
    val payVal = payText.toDoubleOrNull()
    val dueDateValid = !autoPay || runCatching { LocalDate.parse(nextDueDate.trim()) }.isSuccess
    val canSave = name.isNotBlank() && remVal != null && remVal >= 0.0 && payVal != null && payVal > 0.0 && dueDateValid

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        title = { Text(if (existing == null) "Add Debt" else "Edit Debt", style = MaterialTheme.typography.titleLarge) },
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
                    label = { Text("Loan / Debt Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = remText,
                        onValueChange = { remText = it },
                        label = { Text("Remaining ($)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = totalText,
                        onValueChange = { totalText = it },
                        label = { Text("Original ($)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = payText,
                        onValueChange = { payText = it },
                        label = { Text("Payment ($)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = aprText,
                        onValueChange = { aprText = it },
                        label = { Text("APR (%)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Payment Cadence", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Recurrence.WEEKLY, Recurrence.BI_WEEKLY, Recurrence.MONTHLY).forEach { rec ->
                        FilterChip(
                            selected = frequency == rec,
                            onClick = { frequency = rec },
                            label = { Text(rec.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-Pay enabled", style = MaterialTheme.typography.bodyMedium, color = Zinc100)
                    Switch(checked = autoPay, onCheckedChange = { autoPay = it })
                }
                if (autoPay) {
                    DatePickerField(
                        value = nextDueDate,
                        onValueChange = { nextDueDate = it },
                        label = "Next due date",
                        inputTestTag = "debt_next_due_date_input",
                        pickerButtonTestTag = "debt_next_due_date_picker_button"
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
                        name,
                        totalVal ?: remVal ?: 0.0,
                        remVal ?: 0.0,
                        payVal ?: 0.0,
                        frequency,
                        aprText.toDoubleOrNull(),
                        autoPay,
                        if (autoPay) nextDueDate.trim() else null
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
