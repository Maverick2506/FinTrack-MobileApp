package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.data.remote.FinTrackParityParsers
import com.example.domain.Categories
import com.example.domain.FormatUtils
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.GlassPanel
import com.example.ui.components.MoneyText
import com.example.ui.components.PrimaryActionButton
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc900
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewQueueScreen(
    uiState: FinTrackUiState,
    viewModel: FinTrackViewModel,
    onOpenEditTransaction: (Transaction) -> Unit
) {
    LaunchedEffect(Unit) {
        viewModel.loadReviewQueue()
    }

    val reviewRows = remember(uiState.reviewTransactions) {
        uiState.reviewTransactions.filter { it.needsReview }
    }
    var ruleTargetRow by remember { mutableStateOf<Transaction?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Review",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Zinc100,
                    modifier = Modifier.weight(1f)
                )
                if (reviewRows.isNotEmpty()) {
                    PrimaryActionButton(
                        text = "Confirm all",
                        icon = Icons.Outlined.DoneAll,
                        onClick = { viewModel.confirmAllReviewRows() },
                        testTag = "review_confirm_all_button"
                    )
                }
            }
        }

        item {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Rows from your bank imports. They already count in your balances; confirm each once it looks right.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Zinc300
                )
            }
        }

        if (uiState.isLoadingReview && reviewRows.isEmpty()) {
            item {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = Emerald400
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Loading imported rows…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Zinc400
                        )
                    }
                }
            }
        } else if (reviewRows.isEmpty()) {
            item {
                GlassPanel(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("review_empty_state")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = Emerald400,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "Nothing to review.",
                            style = MaterialTheme.typography.titleMedium,
                            color = Zinc100
                        )
                    }
                }
            }
        } else {
            items(reviewRows, key = { it.id }) { row ->
                ReviewQueueRowCard(
                    row = row,
                    onConfirm = { viewModel.confirmReviewRow(row.id) },
                    onEdit = { onOpenEditTransaction(row) },
                    onMakeRule = { ruleTargetRow = row }
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    ruleTargetRow?.let { sourceRow ->
        val suggestedMatch = remember(sourceRow.id, sourceRow.name) {
            FinTrackParityParsers.suggestRuleMatch(sourceRow.name)
        }
        val initialCategory = remember(sourceRow.id, sourceRow.category) {
            Categories.EXPENSE_CATEGORIES.firstOrNull { it.equals(sourceRow.category, ignoreCase = true) }
                ?: "Other"
        }
        var matchText by remember(sourceRow.id) { mutableStateOf(suggestedMatch) }
        var category by remember(sourceRow.id) { mutableStateOf(initialCategory) }
        var accountName by remember(sourceRow.id) { mutableStateOf("") }
        val canSave = matchText.isNotBlank()

        AlertDialog(
            onDismissRequest = { ruleTargetRow = null },
            containerColor = Zinc900,
            titleContentColor = Zinc100,
            title = { Text("Make a Rule", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = matchText,
                        onValueChange = { matchText = it },
                        label = { Text("If title contains") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("review_rule_match_input")
                    )
                    Text("Assign Category", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Categories.EXPENSE_CATEGORIES.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                    if (uiState.snapshot.creditCards.isNotEmpty()) {
                        Text("Default Card (optional)", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = accountName.isEmpty(),
                                onClick = { accountName = "" },
                                label = { Text("None") }
                            )
                            uiState.snapshot.creditCards.forEach { card ->
                                FilterChip(
                                    selected = accountName == card.name,
                                    onClick = { accountName = card.name },
                                    label = { Text(card.name) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canSave,
                    onClick = {
                        viewModel.saveRuleFromReview(
                            matchText = matchText,
                            category = category,
                            accountName = accountName.ifBlank { null }
                        )
                        ruleTargetRow = null
                    },
                    modifier = Modifier.testTag("review_rule_save_button")
                ) {
                    Text("Save", color = if (canSave) Emerald400 else Zinc400)
                }
            },
            dismissButton = {
                TextButton(onClick = { ruleTargetRow = null }) {
                    Text("Cancel", color = Zinc400)
                }
            }
        )
    }
}

@Composable
private fun ReviewQueueRowCard(
    row: Transaction,
    onConfirm: () -> Unit,
    onEdit: () -> Unit,
    onMakeRule: () -> Unit
) {
    val isRefund = row.type == TransactionType.EXPENSE && row.amount < 0.0
    val amountText = when {
        row.type == TransactionType.INCOME -> "+${FormatUtils.formatCurrency(abs(row.amount))}"
        row.type == TransactionType.TRANSFER -> "⇄ ${FormatUtils.formatCurrency(abs(row.amount))}"
        isRefund -> "+${FormatUtils.formatCurrency(abs(row.amount))}"
        else -> "-${FormatUtils.formatCurrency(row.amount)}"
    }
    val amountColor = when {
        row.type == TransactionType.INCOME -> Emerald400
        isRefund -> Emerald400
        row.type == TransactionType.TRANSFER -> Zinc300
        else -> Zinc100
    }

    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_row_${row.id}")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryIconBadge(category = row.category, type = row.type, size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = row.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = Zinc100,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isRefund) {
                            Text(
                                text = "Refund",
                                style = MaterialTheme.typography.labelSmall,
                                color = Emerald400,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(EmeraldSurface)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = "${FormatUtils.formatShortDate(row.date)} · ${row.accountName} · ${row.category}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc400,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                MoneyText(
                    text = amountText,
                    color = amountColor,
                    style = MaterialTheme.typography.titleSmall
                )
            }

            HorizontalDivider(color = GlassBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onConfirm,
                    modifier = Modifier.testTag("review_confirm_${row.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = Emerald400,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Confirm", color = Emerald400)
                }
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("review_edit_${row.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = Zinc300,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Edit", color = Zinc300)
                }
                TextButton(
                    onClick = onMakeRule,
                    modifier = Modifier.testTag("review_make_rule_${row.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoFixHigh,
                        contentDescription = null,
                        tint = Zinc300,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Make a rule", color = Zinc300)
                }
            }
        }
    }
}
