package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.isAdjustment
import com.example.domain.Categories
import com.example.domain.FormatUtils
import com.example.ui.components.BudgetWarningBanner
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.CompactSummaryBar
import com.example.ui.components.CustomDateRangeDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassPanel
import com.example.ui.components.LedgerAdvancedFilterBar
import com.example.ui.components.LedgerDatePreset
import com.example.ui.components.MoneyText
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.SummaryMetric
import com.example.ui.components.resolveLedgerDateRange
import com.example.ui.theme.Amber300
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Sky300
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel

@Composable
fun LedgerScreen(
    uiState: FinTrackUiState,
    viewModel: FinTrackViewModel,
    onOpenAddTransaction: (Transaction?) -> Unit,
    onOpenReceiptScanner: () -> Unit,
    onOpenTrash: () -> Unit,
    onNavigateToBudgets: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var categoryFilter by remember { mutableStateOf<String?>(null) }
    var datePreset by remember { mutableStateOf(LedgerDatePreset.ALL) }
    var customStartDate by remember { mutableStateOf("") }
    var customEndDate by remember { mutableStateOf("") }
    var showCustomRangeDialog by remember { mutableStateOf(false) }
    var selectedTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    var hasNotesOnly by remember { mutableStateOf(false) }
    var upcomingExpanded by remember { mutableStateOf(false) }
    var filtersExpanded by remember { mutableStateOf(false) }

    val todayStr = FormatUtils.torontoTodayStr()
    val resolvedRange = remember(datePreset, customStartDate, customEndDate, todayStr) {
        resolveLedgerDateRange(datePreset, customStartDate, customEndDate)
    }

    // Aggregate available #tags and notes counts from all active transactions
    val availableTags = remember(uiState.activeTransactions) {
        uiState.activeTransactions
            .flatMap { it.tags }
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotBlank() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
            .map { it.key to it.value }
    }
    val notesCount = remember(uiState.activeTransactions) {
        uiState.activeTransactions.count { it.notes.isNotBlank() }
    }

    val filtered = remember(
        uiState.activeTransactions,
        search,
        typeFilter,
        categoryFilter,
        resolvedRange,
        selectedTags,
        hasNotesOnly
    ) {
        val rawQuery = search.trim().lowercase()
        val tagQuery = rawQuery.removePrefix("#")
        val selectedLower = selectedTags.map { it.lowercase() }.toSet()

        uiState.activeTransactions.filter { tx ->
            val matchesType = typeFilter == null || tx.type == typeFilter
            val matchesCategory = categoryFilter == null || tx.category == categoryFilter
            val matchesStart = resolvedRange.startDate == null || tx.date >= resolvedRange.startDate
            val matchesEnd = resolvedRange.endDate == null || tx.date <= resolvedRange.endDate
            val matchesNotesFlag = !hasNotesOnly || tx.notes.isNotBlank()
            val txTagsLower = tx.tags.map { it.trim().removePrefix("#").lowercase() }.toSet()
            val matchesSelectedTags = selectedLower.isEmpty() || selectedLower.all { it in txTagsLower }
            val matchesSearch = rawQuery.isEmpty() ||
                tx.name.lowercase().contains(rawQuery) ||
                tx.category.lowercase().contains(rawQuery) ||
                tx.accountName.lowercase().contains(rawQuery) ||
                tx.notes.lowercase().contains(rawQuery) ||
                (tagQuery.isNotEmpty() && txTagsLower.any { it.contains(tagQuery) })

            matchesType && matchesCategory && matchesStart && matchesEnd &&
                matchesNotesFlag && matchesSelectedTags && matchesSearch
        }
    }

    val advancedFilterCount = listOf(
        categoryFilter != null,
        datePreset != LedgerDatePreset.ALL,
        hasNotesOnly
    ).count { it } + selectedTags.size

    val activeFilterCount = listOf(
        search.isNotBlank(),
        typeFilter != null
    ).count { it } + advancedFilterCount

    fun clearAllFilters() {
        search = ""
        typeFilter = null
        categoryFilter = null
        datePreset = LedgerDatePreset.ALL
        selectedTags = emptySet()
        hasNotesOnly = false
    }

    fun toggleTag(tag: String) {
        selectedTags = if (tag in selectedTags) selectedTags - tag else selectedTags + tag
    }

    val clearedIncome = filtered.filter { it.type == TransactionType.INCOME && it.isPaid && !it.isAdjustment() }.sumOf { it.amount }
    val clearedExpense = filtered.filter { it.type == TransactionType.EXPENSE && it.isPaid && !it.isAdjustment() }.sumOf { it.amount }
    val clearedNet = clearedIncome - clearedExpense

    val upcomingRows = remember(filtered, todayStr) {
        filtered.filter { !it.isPaid && it.date > todayStr }.sortedBy { it.date }
    }
    val mainDayGroups = remember(filtered, todayStr) {
        filtered.filterNot { !it.isPaid && it.date > todayStr }
            .groupBy { it.date }
            .entries
            .sortedByDescending { it.key }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ledger",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Zinc100,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onOpenTrash,
                        modifier = Modifier.testTag("ledger_trash_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = if (uiState.trashedTransactions.isNotEmpty()) {
                                "Trash (${uiState.trashedTransactions.size})"
                            } else "Trash",
                            tint = if (uiState.trashedTransactions.isNotEmpty()) Rose400 else Zinc400
                        )
                    }
                    IconButton(
                        onClick = onOpenReceiptScanner,
                        modifier = Modifier.testTag("ledger_scan_receipt_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DocumentScanner,
                            contentDescription = "Scan Receipt",
                            tint = Zinc300
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    PrimaryActionButton(
                        text = "Add",
                        icon = Icons.Outlined.Add,
                        onClick = { onOpenAddTransaction(null) },
                        testTag = "ledger_add_button"
                    )
                }
            }
        }

        if (uiState.visibleBudgetAlerts.isNotEmpty()) {
            item {
                BudgetWarningBanner(
                    alerts = uiState.visibleBudgetAlerts,
                    warningThresholdPercent = uiState.budgetWarningThresholdPercent,
                    notificationsEnabled = uiState.budgetNotificationsEnabled,
                    hasNotificationPermission = uiState.hasNotificationPermission,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    onReviewBudgets = onNavigateToBudgets,
                    onDismiss = { viewModel.dismissCurrentBudgetBanner() },
                    compact = true
                )
            }
        }

        // Summary KPI Bar
        item {
            CompactSummaryBar(
                items = listOf(
                    SummaryMetric(
                        label = "Income",
                        value = "+${FormatUtils.formatCurrency(clearedIncome, false)}",
                        valueColor = Emerald400
                    ),
                    SummaryMetric(
                        label = "Expenses",
                        value = "-${FormatUtils.formatCurrency(clearedExpense, false)}",
                        valueColor = Rose400
                    ),
                    SummaryMetric(
                        label = "Net Cleared",
                        value = FormatUtils.formatSignedCurrency(clearedNet, false),
                        valueColor = if (clearedNet >= 0) Zinc100 else Rose400
                    )
                )
            )
        }

        // Search & Clean Collapsible Filter Controls
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search merchant, notes, #tag") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = Zinc500) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear search", tint = Zinc400)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ledger_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        null to "All",
                        TransactionType.EXPENSE to "Expense",
                        TransactionType.INCOME to "Income",
                        TransactionType.TRANSFER to "Transfer"
                    ).forEach { (typeOpt, label) ->
                        FilterChip(
                            selected = typeFilter == typeOpt,
                            onClick = { typeFilter = typeOpt },
                            label = { Text(label) },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Zinc100,
                                selectedLabelColor = Zinc950,
                                containerColor = Zinc850,
                                labelColor = Zinc400
                            )
                        )
                    }
                    FilterChip(
                        selected = filtersExpanded || advancedFilterCount > 0,
                        onClick = { filtersExpanded = !filtersExpanded },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        label = {
                            Text(
                                if (advancedFilterCount > 0) "Filters ($advancedFilterCount)" else "Filters"
                            )
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Emerald400,
                            selectedLabelColor = Zinc950,
                            selectedLeadingIconColor = Zinc950,
                            containerColor = Zinc850,
                            labelColor = Zinc300,
                            iconColor = Zinc400
                        ),
                        modifier = Modifier.testTag("ledger_toggle_filters_chip")
                    )
                }

                AnimatedVisibility(
                    visible = filtersExpanded || advancedFilterCount > 0,
                    enter = fadeIn(tween(180)) + expandVertically(),
                    exit = fadeOut(tween(140)) + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Categories.EXPENSE_CATEGORIES.forEach { cat ->
                                FilterChip(
                                    selected = categoryFilter == cat,
                                    onClick = { categoryFilter = if (categoryFilter == cat) null else cat },
                                    label = { Text(cat) },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Emerald400,
                                        selectedLabelColor = Zinc950,
                                        containerColor = Zinc850,
                                        labelColor = Zinc400
                                    )
                                )
                            }
                        }

                        LedgerAdvancedFilterBar(
                            datePreset = datePreset,
                            resolvedDateRange = resolvedRange,
                            onSelectDatePreset = { datePreset = it },
                            onOpenCustomDateRange = { showCustomRangeDialog = true },
                            hasNotesOnly = hasNotesOnly,
                            notesCount = notesCount,
                            onToggleHasNotes = { hasNotesOnly = !hasNotesOnly },
                            availableTags = availableTags,
                            selectedTags = selectedTags,
                            onToggleTag = ::toggleTag,
                            activeFilterCount = activeFilterCount,
                            filteredCount = filtered.size,
                            totalCount = uiState.activeTransactions.size,
                            onClearAllFilters = ::clearAllFilters
                        )
                    }
                }
            }
        }

        // Collapsible Upcoming Section
        if (upcomingRows.isNotEmpty()) {
            item {
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { upcomingExpanded = !upcomingExpanded }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (upcomingExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = Amber300,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("UPCOMING", style = MaterialTheme.typography.labelSmall, color = Amber300)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${upcomingRows.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Amber300,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(AmberSurface)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        val outSum = upcomingRows.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                        MoneyText(
                            text = "-${FormatUtils.formatCurrency(outSum)}",
                            color = Zinc300,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    if (upcomingExpanded) {
                        HorizontalDivider(color = GlassBorder)
                        upcomingRows.forEachIndexed { idx, row ->
                            LedgerRowItem(
                                row = row,
                                todayStr = todayStr,
                                searchQuery = search,
                                selectedTags = selectedTags,
                                onToggleTag = ::toggleTag,
                                onEdit = { onOpenAddTransaction(row) },
                                onMarkPaid = { viewModel.markTransactionPaid(row.id) },
                                onDelete = { viewModel.deleteTransaction(row.id) }
                            )
                            if (idx < upcomingRows.lastIndex) HorizontalDivider(color = GlassBorder)
                        }
                    }
                }
            }
        }

        // Main Day-Grouped Transactions or Empty State
        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.ReceiptLong,
                    title = if (uiState.activeTransactions.isEmpty()) "No transactions yet" else "No matching transactions",
                    description = if (uiState.activeTransactions.isEmpty()) {
                        "Record your income, bills, and everyday spending to track your cash flow."
                    } else {
                        "Try adjusting your search query, date range, or active tag filters."
                    },
                    actionLabel = if (uiState.activeTransactions.isEmpty()) "Add Transaction" else "Reset Filters",
                    onAction = {
                        if (uiState.activeTransactions.isEmpty()) {
                            onOpenAddTransaction(null)
                        } else {
                            clearAllFilters()
                        }
                    },
                    testTag = "ledger_empty_action"
                )
            }
        } else {
            items(mainDayGroups, key = { it.key }) { (dateStr, dayRows) ->
                val dayNet = dayRows.filterNot { it.isAdjustment() }.sumOf { tx ->
                    when (tx.type) {
                        TransactionType.INCOME -> tx.amount
                        TransactionType.EXPENSE -> -tx.amount
                        TransactionType.TRANSFER -> 0.0
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = FormatUtils.formatDayLabel(dateStr),
                            style = MaterialTheme.typography.labelLarge,
                            color = Zinc400
                        )
                        if (kotlin.math.abs(dayNet) > 0.004) {
                            MoneyText(
                                text = FormatUtils.formatSignedCurrency(dayNet),
                                color = if (dayNet > 0) Emerald400 else Zinc500,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    GlassPanel(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        dayRows.forEachIndexed { idx, row ->
                            LedgerRowItem(
                                row = row,
                                todayStr = todayStr,
                                searchQuery = search,
                                selectedTags = selectedTags,
                                onToggleTag = ::toggleTag,
                                onEdit = { onOpenAddTransaction(row) },
                                onMarkPaid = { viewModel.markTransactionPaid(row.id) },
                                onDelete = { viewModel.deleteTransaction(row.id) }
                            )
                            if (idx < dayRows.lastIndex) {
                                HorizontalDivider(
                                    color = GlassBorder,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showCustomRangeDialog) {
        CustomDateRangeDialog(
            initialStart = customStartDate,
            initialEnd = customEndDate,
            onDismiss = { showCustomRangeDialog = false },
            onApply = { start, end ->
                customStartDate = start
                customEndDate = end
                datePreset = LedgerDatePreset.CUSTOM
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LedgerRowItem(
    row: Transaction,
    todayStr: String,
    searchQuery: String,
    selectedTags: Set<String>,
    onToggleTag: (String) -> Unit,
    onEdit: () -> Unit,
    onMarkPaid: () -> Unit,
    onDelete: () -> Unit
) {
    val isOverdue = !row.isPaid && row.date < todayStr
    val isPending = !row.isPaid && row.date >= todayStr
    val amountText = when (row.type) {
        TransactionType.INCOME -> "+${FormatUtils.formatCurrency(row.amount)}"
        TransactionType.TRANSFER -> "⇄ ${FormatUtils.formatCurrency(row.amount)}"
        TransactionType.EXPENSE -> "-${FormatUtils.formatCurrency(row.amount)}"
    }
    val amountColor = when (row.type) {
        TransactionType.INCOME -> Emerald400
        TransactionType.TRANSFER -> Zinc400
        TransactionType.EXPENSE -> Zinc100
    }
    val q = searchQuery.trim().lowercase()
    val noteMatchesSearch = q.isNotEmpty() && row.notes.lowercase().contains(q)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit() }
            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryIconBadge(category = row.category, type = row.type, size = 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = Zinc100,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isOverdue) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Overdue",
                        style = MaterialTheme.typography.labelSmall,
                        color = Rose400,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(RoseSurface)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                } else if (isPending) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Unpaid",
                        style = MaterialTheme.typography.labelSmall,
                        color = Amber300,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(AmberSurface)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            val accountDesc = if (row.type == TransactionType.TRANSFER && !row.toAccountName.isNullOrBlank()) {
                "To ${row.toAccountName}"
            } else {
                "${row.category} · ${row.accountName}"
            }
            Text(
                text = accountDesc,
                style = MaterialTheme.typography.bodySmall,
                color = Zinc500,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (row.notes.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.StickyNote2,
                        contentDescription = null,
                        tint = if (noteMatchesSearch) Amber300 else Zinc500,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = row.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (noteMatchesSearch) Amber300 else Zinc400,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (row.tags.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    row.tags.forEach { rawTag ->
                        val cleanTag = rawTag.trim().removePrefix("#")
                        if (cleanTag.isNotBlank()) {
                            val isSelected = selectedTags.any { it.equals(cleanTag, ignoreCase = true) }
                            Text(
                                text = "#$cleanTag",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) Zinc950 else Sky300,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) Sky300 else SkySurface)
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) Sky300 else GlassBorder,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
        MoneyText(
            text = amountText,
            color = amountColor,
            style = MaterialTheme.typography.titleSmall
        )
        if (!row.isPaid) {
            IconButton(onClick = onMarkPaid) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = "Mark ${row.name} paid",
                    tint = Emerald400,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = "Delete ${row.name}",
                tint = Zinc500,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
