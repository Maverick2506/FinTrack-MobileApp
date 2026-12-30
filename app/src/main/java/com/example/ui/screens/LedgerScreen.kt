package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.model.isAdjustment
import com.example.data.remote.EndRecurringPreview
import com.example.domain.Categories
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import com.example.domain.FormatUtils
import com.example.domain.UpcomingWindow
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
import com.example.ui.components.formatLedgerTotalsCaption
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
    onOpenReview: () -> Unit = {},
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
    var laterExpanded by remember { mutableStateOf(false) }
    var filtersExpanded by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isExportingCsv by remember { mutableStateOf(false) }
    var endSeriesTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val selectionMode = selectedIds.isNotEmpty()

    val today = FormatUtils.torontoToday()
    val todayStr = today.toString()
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

    val hasNonDateFilter = search.isNotBlank() ||
        typeFilter != null ||
        categoryFilter != null ||
        selectedTags.isNotEmpty() ||
        hasNotesOnly
    val totalsCaption = remember(datePreset, resolvedRange, hasNonDateFilter) {
        formatLedgerTotalsCaption(
            preset = datePreset,
            resolvedRange = resolvedRange,
            hasNonDateFilter = hasNonDateFilter
        )
    }

    val clearedIncome = filtered.filter { it.type == TransactionType.INCOME && it.isPaid && !it.isAdjustment() }.sumOf { it.amount }
    val clearedExpense = filtered.filter { it.type == TransactionType.EXPENSE && it.isPaid && !it.isAdjustment() }.sumOf { it.amount }
    val clearedNet = clearedIncome - clearedExpense

    val ledgerPartition = remember(filtered, today, uiState.forecast.nextPayday) {
        UpcomingWindow.partitionLedgerRows(
            filtered = filtered,
            today = today,
            nextPaydayIso = uiState.forecast.nextPayday
        )
    }
    val upcomingRows = ledgerPartition.upcomingRows
    val laterRows = ledgerPartition.laterRows
    val mainDayGroups = ledgerPartition.mainDayGroups
    val upcomingUntilLabel = remember(ledgerPartition.cutoffDate) {
        UpcomingWindow.formatUntilLabel(ledgerPartition.cutoffDate)
    }

    fun toggleRowSelection(txId: String) {
        selectedIds = if (txId in selectedIds) selectedIds - txId else selectedIds + txId
    }

    fun exportFilteredCsv() {
        if (isExportingCsv) return
        isExportingCsv = true
        val queryFilters = buildMap {
            search.trim().takeIf { it.isNotEmpty() }?.let { put("search", it) }
            typeFilter?.let {
                put(
                    "type",
                    when (it) {
                        TransactionType.INCOME -> "income"
                        TransactionType.TRANSFER -> "transfer"
                        TransactionType.EXPENSE -> "expense"
                    }
                )
            }
            categoryFilter?.let { put("category", it) }
            resolvedRange.startDate?.let { put("from", it) }
            resolvedRange.endDate?.let { put("to", it) }
            selectedTags.firstOrNull()?.let { firstTag ->
                put("tag", firstTag)
            }
        }
        if (selectedTags.size > 1 || hasNotesOnly) {
            viewModel.notifyMessage("The exported file is filtered by the first tag only.")
        }
        val rowsForOffline = filtered
        coroutineScope.launch {
            val result = viewModel.exportLedgerCsv(queryFilters, rowsForOffline)
            result.onSuccess { bytes ->
                runCatching {
                    val exportFile = withContext(Dispatchers.IO) {
                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                        val file = File(dir, "fintrack-ledger-$todayStr.csv")
                        file.writeBytes(bytes)
                        file
                    }
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        exportFile
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, "FinTrack Ledger Export ($todayStr)")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Export Ledger CSV"))
                }
            }
            isExportingCsv = false
        }
    }

    // Prune selection if items were deleted/filtered away
    LaunchedEffect(uiState.activeTransactions) {
        if (selectedIds.isNotEmpty()) {
            val activeSet = uiState.activeTransactions.map { it.id }.toSet()
            selectedIds = selectedIds.intersect(activeSet)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header or Multi-Select Action Bar
        item {
            if (selectionMode) {
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { selectedIds = emptySet() },
                                modifier = Modifier.testTag("ledger_clear_selection_button")
                            ) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "Exit selection",
                                    tint = Zinc300
                                )
                            }
                            Text(
                                text = "${selectedIds.size} selected",
                                style = MaterialTheme.typography.titleSmall,
                                color = Zinc100
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val allFilteredSelected = filtered.isNotEmpty() && filtered.all { it.id in selectedIds }
                            TextButton(
                                onClick = {
                                    selectedIds = if (allFilteredSelected) emptySet()
                                    else filtered.map { it.id }.toSet()
                                },
                                modifier = Modifier.testTag("ledger_select_all_button")
                            ) {
                                Text(
                                    text = if (allFilteredSelected) "Clear" else "Select all",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Zinc300
                                )
                            }
                            TextButton(
                                onClick = {
                                    val idsToDelete = selectedIds.toList()
                                    selectedIds = emptySet()
                                    viewModel.bulkDeleteTransactions(idsToDelete)
                                },
                                modifier = Modifier.testTag("ledger_bulk_delete_button")
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = Rose400,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Delete selected",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Rose400
                                )
                            }
                        }
                    }
                }
            } else {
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
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { exportFilteredCsv() },
                            enabled = !isExportingCsv,
                            modifier = Modifier.testTag("ledger_export_csv_button")
                        ) {
                            if (isExportingCsv) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Emerald400
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.FileDownload,
                                    contentDescription = "Export CSV",
                                    tint = Zinc300
                                )
                            }
                        }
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
                        Spacer(Modifier.width(2.dp))
                        PrimaryActionButton(
                            text = "Add",
                            icon = Icons.Outlined.Add,
                            onClick = { onOpenAddTransaction(null) },
                            testTag = "ledger_add_button"
                        )
                    }
                }
            }
        }

        if (uiState.reviewCount > 0) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start
                ) {
                    FilterChip(
                        selected = true,
                        onClick = onOpenReview,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.FactCheck,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "${uiState.reviewCount} to review",
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AmberSurface,
                            selectedLabelColor = Amber300,
                            selectedLeadingIconColor = Amber300
                        ),
                        modifier = Modifier.testTag("ledger_review_chip")
                    )
                }
            }
        }

        // Summary KPI Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = totalsCaption,
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc400,
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .testTag("ledger_totals_caption")
                )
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
                            label = stringResource(R.string.overview_label_net),
                            value = FormatUtils.formatSignedCurrency(clearedNet, false),
                            valueColor = if (clearedNet >= 0) Zinc100 else Rose400
                        )
                    )
                )
            }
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

        // Collapsible Upcoming Section (unpaid rows after today through next payday / fallback)
        if (upcomingRows.isNotEmpty()) {
            item {
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { upcomingExpanded = !upcomingExpanded }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("ledger_upcoming_header"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (upcomingExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = Amber300,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "UPCOMING · $upcomingUntilLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = Amber300,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${upcomingRows.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Amber300,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(AmberSurface)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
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
                                today = today,
                                todayStr = todayStr,
                                showDueDate = true,
                                searchQuery = search,
                                selectedTags = selectedTags,
                                selectionMode = selectionMode,
                                isSelected = row.id in selectedIds,
                                isWaitingToSync = row.id in uiState.pendingLocalTxIds,
                                onToggleSelect = { toggleRowSelection(row.id) },
                                onToggleTag = ::toggleTag,
                                onEdit = { onOpenAddTransaction(row) },
                                onMarkPaid = { viewModel.markTransactionPaid(row.id) },
                                onDelete = { viewModel.deleteTransaction(row.id) },
                                onEndSeries = row.recurringGroupId?.takeIf { it.isNotBlank() }?.let { groupId ->
                                    { endSeriesTarget = groupId to row.name }
                                }
                            )
                            if (idx < upcomingRows.lastIndex) HorizontalDivider(color = GlassBorder)
                        }
                    }
                }
            }
        }

        // Collapsible Later Section (unpaid rows dated after the next payday / fallback)
        if (laterRows.isNotEmpty()) {
            item {
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { laterExpanded = !laterExpanded }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("ledger_later_header"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (laterExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = Zinc400,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "LATER",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc400,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${laterRows.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc300,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Zinc850)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        val laterOutSum = laterRows.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
                        MoneyText(
                            text = "-${FormatUtils.formatCurrency(laterOutSum)}",
                            color = Zinc400,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    if (laterExpanded) {
                        HorizontalDivider(color = GlassBorder)
                        laterRows.forEachIndexed { idx, row ->
                            LedgerRowItem(
                                row = row,
                                today = today,
                                todayStr = todayStr,
                                showDueDate = true,
                                searchQuery = search,
                                selectedTags = selectedTags,
                                selectionMode = selectionMode,
                                isSelected = row.id in selectedIds,
                                isWaitingToSync = row.id in uiState.pendingLocalTxIds,
                                onToggleSelect = { toggleRowSelection(row.id) },
                                onToggleTag = ::toggleTag,
                                onEdit = { onOpenAddTransaction(row) },
                                onMarkPaid = { viewModel.markTransactionPaid(row.id) },
                                onDelete = { viewModel.deleteTransaction(row.id) },
                                onEndSeries = row.recurringGroupId?.takeIf { it.isNotBlank() }?.let { groupId ->
                                    { endSeriesTarget = groupId to row.name }
                                }
                            )
                            if (idx < laterRows.lastIndex) HorizontalDivider(color = GlassBorder)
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
            items(mainDayGroups, key = { it.first }) { (dateStr, dayRows) ->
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
                                today = today,
                                todayStr = todayStr,
                                showDueDate = false,
                                searchQuery = search,
                                selectedTags = selectedTags,
                                selectionMode = selectionMode,
                                isSelected = row.id in selectedIds,
                                isWaitingToSync = row.id in uiState.pendingLocalTxIds,
                                onToggleSelect = { toggleRowSelection(row.id) },
                                onToggleTag = ::toggleTag,
                                onEdit = { onOpenAddTransaction(row) },
                                onMarkPaid = { viewModel.markTransactionPaid(row.id) },
                                onDelete = { viewModel.deleteTransaction(row.id) },
                                onEndSeries = row.recurringGroupId?.takeIf { it.isNotBlank() }?.let { groupId ->
                                    { endSeriesTarget = groupId to row.name }
                                }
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

    endSeriesTarget?.let { (groupId, title) ->
        EndRecurringSeriesDialog(
            recurringGroupId = groupId,
            title = title,
            viewModel = viewModel,
            onDismiss = { endSeriesTarget = null },
            onConfirmed = {
                endSeriesTarget = null
                viewModel.confirmEndRecurringSeries(groupId, title)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun LedgerRowItem(
    row: Transaction,
    today: LocalDate,
    todayStr: String,
    showDueDate: Boolean = false,
    searchQuery: String,
    selectedTags: Set<String>,
    selectionMode: Boolean,
    isSelected: Boolean,
    isWaitingToSync: Boolean = false,
    onToggleSelect: () -> Unit,
    onToggleTag: (String) -> Unit,
    onEdit: () -> Unit,
    onMarkPaid: () -> Unit,
    onDelete: () -> Unit,
    onEndSeries: (() -> Unit)?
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
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) Emerald400.copy(alpha = 0.12f) else Zinc950.copy(alpha = 0f))
            .combinedClickable(
                onClick = { if (selectionMode) onToggleSelect() else onEdit() },
                onLongClick = { onToggleSelect() }
            )
            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
            .testTag("ledger_row_${row.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectionMode) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) Emerald400 else Zinc850)
                    .border(1.5.dp, if (isSelected) Emerald400 else Zinc500, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Selected",
                        tint = Zinc950,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
        } else {
            CategoryIconBadge(category = row.category, type = row.type, size = 38.dp)
            Spacer(Modifier.width(12.dp))
        }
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
            if (isWaitingToSync) {
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = "Waiting to sync",
                        tint = Amber300,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "Waiting to sync",
                        style = MaterialTheme.typography.labelSmall,
                        color = Amber300
                    )
                }
            }
            val accountDesc = when {
                row.type == TransactionType.TRANSFER && !row.toAccountName.isNullOrBlank() -> "To ${row.toAccountName}"
                row.accountName.isNotBlank() -> "${row.category} · ${row.accountName}"
                else -> row.category
            }
            if (showDueDate) {
                val dueDateLabel = UpcomingWindow.formatDueDate(row.date, today)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$dueDateLabel · ",
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc400,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = accountDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc500,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Text(
                    text = accountDesc,
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc500,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
                            val isTagSelected = selectedTags.any { it.equals(cleanTag, ignoreCase = true) }
                            Text(
                                text = "#$cleanTag",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isTagSelected) Zinc950 else Sky300,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isTagSelected) Sky300 else SkySurface)
                                    .border(
                                        width = 1.dp,
                                        color = if (isTagSelected) Sky300 else GlassBorder,
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        MoneyText(
            text = amountText,
            color = amountColor,
            style = MaterialTheme.typography.titleSmall
        )
        if (!selectionMode) {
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
            if (onEndSeries != null) {
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("ledger_row_menu_${row.id}")
                    ) {
                        Icon(
                            Icons.Outlined.MoreVert,
                            contentDescription = "More actions for ${row.name}",
                            tint = Zinc400,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = Zinc850
                    ) {
                        DropdownMenuItem(
                            text = { Text("End series", color = Amber300) },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.Repeat,
                                    contentDescription = null,
                                    tint = Amber300,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onEndSeries()
                            },
                            modifier = Modifier.testTag("end_series_menu_item_${row.id}")
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = Rose400) },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = Rose400,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                            modifier = Modifier.testTag("delete_menu_item_${row.id}")
                        )
                    }
                }
            } else {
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
    }
}

@Composable
private fun EndRecurringSeriesDialog(
    recurringGroupId: String,
    title: String,
    viewModel: FinTrackViewModel,
    onDismiss: () -> Unit,
    onConfirmed: () -> Unit
) {
    var isLoading by remember(recurringGroupId) { mutableStateOf(true) }
    var preview by remember(recurringGroupId) { mutableStateOf<EndRecurringPreview?>(null) }
    var errorMsg by remember(recurringGroupId) { mutableStateOf<String?>(null) }

    LaunchedEffect(recurringGroupId) {
        isLoading = true
        errorMsg = null
        viewModel.previewEndRecurringSeries(recurringGroupId, title)
            .onSuccess {
                preview = it
                isLoading = false
            }
            .onFailure { err ->
                errorMsg = viewModel.formatBackendError(err).ifBlank { "Could not check recurring series impact." }
                isLoading = false
            }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc850,
        titleContentColor = Zinc100,
        textContentColor = Zinc300,
        title = { Text("End repeating series?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    isLoading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Emerald400
                            )
                            Text("Checking upcoming occurrences...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    errorMsg != null -> {
                        Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = Rose400)
                    }
                    preview != null -> {
                        Text(preview!!.message, style = MaterialTheme.typography.bodyMedium, color = Zinc100)
                        if (preview!!.details.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                preview!!.details.forEach { line ->
                                    Text(
                                        text = "• $line",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Zinc400
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!isLoading && errorMsg == null) {
                TextButton(
                    onClick = onConfirmed,
                    modifier = Modifier.testTag("confirm_end_series_button")
                ) {
                    Text("End Series", color = Rose400, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Zinc400)
            }
        }
    )
}
