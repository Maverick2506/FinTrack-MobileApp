package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.Categories
import com.example.domain.FormatUtils
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GlassPanel
import com.example.ui.components.MoneyText
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecondaryActionButton
import com.example.ui.theme.Emerald400
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc900
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RulesScreen(
    uiState: FinTrackUiState,
    viewModel: FinTrackViewModel
) {
    val rules = uiState.snapshot.rules
    var showAddRule by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Rules",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Zinc100
                )
                PrimaryActionButton(
                    text = "Add Rule",
                    icon = Icons.Outlined.Add,
                    onClick = { showAddRule = true },
                    testTag = "rules_add_button"
                )
            }
        }

        if (rules.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.AutoFixHigh,
                    title = "No rules configured",
                    description = "Automatically assign a category and payment card whenever a Quick Add entry matches a merchant keyword.",
                    actionLabel = "Add First Rule",
                    onAction = { showAddRule = true },
                    testTag = "rules_empty_add"
                )
            }
        } else {
            item {
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    rules.forEachIndexed { idx, rule ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryIconBadge(category = rule.category, size = 38.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Matches \"${rule.matchText}\"", style = MaterialTheme.typography.titleSmall, color = Zinc100)
                                Text(
                                    text = buildString {
                                        append("→ ${rule.category}")
                                        rule.accountName?.let { append(" · $it") }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Zinc400
                                )
                            }
                            IconButton(onClick = { viewModel.deleteRule(rule.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete rule", tint = Zinc500, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (idx < rules.lastIndex) {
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

    if (showAddRule) {
        var matchText by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Food & Drink") }
        var accountName by remember { mutableStateOf("") }
        val canSave = matchText.isNotBlank()

        AlertDialog(
            onDismissRequest = { showAddRule = false },
            containerColor = Zinc900,
            titleContentColor = Zinc100,
            title = { Text("Add Category Rule", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = matchText,
                        onValueChange = { matchText = it },
                        label = { Text("If title contains (e.g. No Frills)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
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
                        viewModel.saveRule(null, matchText, category, accountName.ifBlank { null })
                        showAddRule = false
                    }
                ) {
                    Text("Save", color = if (canSave) Emerald400 else Zinc400)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddRule = false }) { Text("Cancel", color = Zinc400) }
            }
        )
    }
}

@Composable
fun TrashScreen(
    uiState: FinTrackUiState,
    viewModel: FinTrackViewModel
) {
    val trashed = uiState.trashedTransactions

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Trash",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Zinc100
                )
                if (trashed.isNotEmpty()) {
                    SecondaryActionButton(
                        text = "Empty Trash",
                        icon = Icons.Outlined.DeleteForever,
                        contentColor = Rose400,
                        onClick = { viewModel.emptyTrash() },
                        testTag = "empty_trash_button"
                    )
                }
            }
        }

        if (trashed.isEmpty()) {
            item {
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = Zinc500, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("Trash is empty", style = MaterialTheme.typography.titleMedium, color = Zinc100)
                        Text("Deleted transactions appear here so you can restore them anytime.", style = MaterialTheme.typography.bodySmall, color = Zinc400)
                    }
                }
            }
        } else {
            items(trashed, key = { it.id }) { tx ->
                GlassPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryIconBadge(category = tx.category, type = tx.type, size = 38.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tx.name, style = MaterialTheme.typography.titleSmall, color = Zinc100)
                            Text("${tx.category} · ${FormatUtils.formatShortDate(tx.date)}", style = MaterialTheme.typography.bodySmall, color = Zinc500)
                        }
                        MoneyText(text = FormatUtils.formatCurrency(tx.amount), color = Zinc400)
                        IconButton(onClick = { viewModel.restoreTransaction(tx.id) }) {
                            Icon(Icons.Outlined.RestoreFromTrash, contentDescription = "Restore ${tx.name}", tint = Emerald400, modifier = Modifier.size(19.dp))
                        }
                        IconButton(onClick = { viewModel.permanentlyDeleteTransaction(tx.id) }) {
                            Icon(Icons.Outlined.DeleteForever, contentDescription = "Permanently delete ${tx.name}", tint = Rose400, modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }
    }
}
