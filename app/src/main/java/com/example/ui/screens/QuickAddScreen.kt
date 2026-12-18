package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.model.TransactionType
import com.example.domain.FormatUtils
import com.example.domain.QuickAddParser
import com.example.ui.components.CategoryIconBadge
import com.example.ui.components.FinTrackDatePickerDialog
import com.example.ui.components.GlassPanel
import com.example.ui.components.MoneyText
import com.example.ui.components.PrimaryActionButton
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorderStrong
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc850
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickAddScreen(
    uiState: FinTrackUiState,
    viewModel: FinTrackViewModel
) {
    var input by remember { mutableStateOf("") }
    var selectedDateOverride by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val parsedDraft = remember(input, uiState.snapshot.creditCards, uiState.snapshot.rules) {
        QuickAddParser.parse(
            input = input,
            creditCards = uiState.snapshot.creditCards,
            rules = uiState.snapshot.rules
        )
    }
    val draft = remember(parsedDraft, selectedDateOverride) {
        val overrideLocal = selectedDateOverride?.let { FormatUtils.parseDateOrNull(it) }
        if (overrideLocal != null) {
            val today = FormatUtils.torontoToday()
            parsedDraft.copy(
                date = overrideLocal.toString(),
                isPaid = !overrideLocal.isAfter(today),
                applyToBalance = if (
                    parsedDraft.type == TransactionType.EXPENSE &&
                    parsedDraft.accountType == com.example.data.model.AccountType.CREDIT_CARD &&
                    overrideLocal.isBefore(today)
                ) true else null
            )
        } else {
            parsedDraft
        }
    }

    fun submit() {
        if (!draft.isValid) return
        viewModel.saveQuickAdd(draft, input)
        input = ""
        selectedDateOverride = null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(EmeraldSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.Bolt,
                            contentDescription = null,
                            tint = Emerald400,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Quick Add",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Zinc100
                    )
                }
                Text(
                    text = "Type naturally like \"23.40 lunch visa\" or \"120 hydro due fri\" to parse category, account, and due date live.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Zinc400
                )
            }
        }

        // Input Box + Save Action
        item {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("e.g. 24.50 coffee amex  or  +2100 paycheque") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    trailingIcon = {
                        IconButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.testTag("quick_add_date_picker_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = "Pick transaction date from calendar",
                                tint = if (selectedDateOverride != null) Emerald400 else Zinc400
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_add_input")
                )
                if (selectedDateOverride != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AssistChip(
                            onClick = { showDatePicker = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarToday,
                                    contentDescription = null,
                                    tint = Emerald400,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "Date: ${FormatUtils.formatShortDateWithYear(selectedDateOverride)}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = EmeraldSurface,
                                labelColor = Emerald400
                            ),
                            modifier = Modifier.testTag("quick_add_selected_date_chip")
                        )
                        IconButton(
                            onClick = { selectedDateOverride = null },
                            modifier = Modifier.testTag("quick_add_clear_date_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Reset selected date",
                                tint = Zinc400,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                PrimaryActionButton(
                    text = if (draft.isValid && draft.amount != null) {
                        "Save ${FormatUtils.formatCurrency(draft.amount)}"
                    } else {
                        "Save Entry"
                    },
                    icon = Icons.AutoMirrored.Outlined.ArrowForward,
                    enabled = draft.isValid,
                    onClick = { submit() },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "quick_add_submit_button"
                )
            }
        }

        // Live Parsed Preview
        if (input.isNotBlank()) {
            item {
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = if (draft.isValid) EmeraldBorder else GlassBorderStrong
                ) {
                    Text(
                        text = "LIVE PREVIEW",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (draft.isValid) Emerald400 else Zinc500
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryIconBadge(category = draft.category, type = draft.type, size = 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = draft.name.ifBlank { "Untitled" },
                                style = MaterialTheme.typography.titleMedium,
                                color = Zinc100
                            )
                            Text(
                                text = "${draft.category} · ${draft.accountName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc400
                            )
                        }
                        MoneyText(
                            text = draft.amount?.let {
                                if (draft.type == TransactionType.INCOME) "+${FormatUtils.formatCurrency(it)}"
                                else "-${FormatUtils.formatCurrency(it)}"
                            } ?: "--",
                            color = if (draft.type == TransactionType.INCOME) Emerald400 else Zinc100,
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssistChip(
                            onClick = { showDatePicker = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarMonth,
                                    contentDescription = null,
                                    tint = Emerald400,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = FormatUtils.formatShortDate(draft.date),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = Zinc850,
                                labelColor = Zinc100
                            ),
                            modifier = Modifier.testTag("quick_add_preview_date_chip")
                        )
                        PreviewBadge(
                            icon = Icons.Outlined.CreditCard,
                            text = draft.accountName
                        )
                        PreviewBadge(
                            icon = Icons.Outlined.CheckCircle,
                            text = if (draft.isPaid) "Cleared" else "Upcoming / Unpaid",
                            highlight = !draft.isPaid
                        )
                    }
                }
            }
        }

        // Recent Quick Adds
        val recents = uiState.snapshot.settings.recentQuickAdds
        if (recents.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.History, contentDescription = null, tint = Zinc500, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("RECENT", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        recents.forEach { sample ->
                            AssistChip(
                                onClick = { input = sample },
                                label = { Text(sample, style = MaterialTheme.typography.bodySmall) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = Zinc850,
                                    labelColor = Zinc300
                                )
                            )
                        }
                    }
                }
            }
        }

        // Try Examples
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = Amber400, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("TRY AN EXAMPLE", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QuickAddParser.EXAMPLE_CHIPS.forEach { example ->
                        AssistChip(
                            onClick = { input = example },
                            label = { Text(example, style = MaterialTheme.typography.bodySmall) },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = Zinc850,
                                labelColor = Zinc100
                            ),
                            modifier = Modifier.testTag("quick_add_example_${example.hashCode()}")
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialDate = FormatUtils.parseDateOrNull(draft.date) ?: FormatUtils.torontoToday()
        FinTrackDatePickerDialog(
            initialDate = initialDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = { picked -> selectedDateOverride = picked }
        )
    }
}

@Composable
private fun PreviewBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    highlight: Boolean = false
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Zinc850)
            .border(1.dp, GlassBorderStrong, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (highlight) Amber400 else Zinc400,
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlight) Amber400 else Zinc300,
            fontWeight = FontWeight.Medium
        )
    }
}
