package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.CreditCard
import com.example.data.model.Recurrence
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.domain.Categories
import com.example.domain.FormatUtils
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Rose400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorDialog(
    existing: Transaction?,
    creditCards: List<CreditCard>,
    defaultRecurrence: Recurrence = Recurrence.NONE,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        name: String,
        amount: Double,
        type: TransactionType,
        category: String,
        date: String,
        accountId: String,
        accountName: String,
        accountType: AccountType,
        isPaid: Boolean,
        recurrence: Recurrence,
        notes: String,
        tags: List<String>
    ) -> Unit
) {
    var type by remember { mutableStateOf(existing?.type ?: TransactionType.EXPENSE) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var amountText by remember {
        mutableStateOf(existing?.amount?.let { "%.2f".format(it) } ?: "")
    }
    var category by remember { mutableStateOf(existing?.category ?: "Food & Drink") }
    var date by remember { mutableStateOf(existing?.date ?: FormatUtils.torontoTodayStr()) }
    var selectedAccountId by remember { mutableStateOf(existing?.accountId ?: "checking") }
    var isPaid by remember { mutableStateOf(existing?.isPaid ?: true) }
    var recurrence by remember { mutableStateOf(existing?.recurrence ?: defaultRecurrence) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var tagsText by remember { mutableStateOf(existing?.tags?.joinToString(", ") ?: "") }

    val parsedAmount = amountText.toDoubleOrNull()
    val validDate = runCatching { LocalDate.parse(date.trim()) }.isSuccess
    val canSave = name.isNotBlank() && parsedAmount != null && parsedAmount > 0.0 && validDate

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        title = {
            Text(
                text = if (existing == null) "Add Transaction" else "Edit Transaction",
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        TransactionType.EXPENSE to "Expense",
                        TransactionType.INCOME to "Income",
                        TransactionType.TRANSFER to "Transfer"
                    ).forEach { (option, label) ->
                        FilterChip(
                            selected = type == option,
                            onClick = { type = option },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Zinc100,
                                selectedLabelColor = Zinc950,
                                containerColor = Zinc800,
                                labelColor = Zinc400
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Title / Merchant") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_name_input")
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount ($)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_amount_input")
                )

                DatePickerField(
                    value = date,
                    onValueChange = { date = it },
                    label = "Date",
                    inputTestTag = "tx_date_input",
                    pickerButtonTestTag = "tx_date_picker_button"
                )

                if (type == TransactionType.EXPENSE) {
                    Text("Category", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Categories.EXPENSE_CATEGORIES.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Emerald400,
                                    selectedLabelColor = Zinc950
                                )
                            )
                        }
                    }

                    if (creditCards.isNotEmpty()) {
                        Text("Account", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = selectedAccountId == "checking",
                                onClick = { selectedAccountId = "checking" },
                                label = { Text("Checking") }
                            )
                            creditCards.forEach { card ->
                                FilterChip(
                                    selected = selectedAccountId == card.id,
                                    onClick = { selectedAccountId = card.id },
                                    label = { Text(card.name) }
                                )
                            }
                        }
                    }
                }

                Text("Recurrence", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Recurrence.entries.forEach { rec ->
                        FilterChip(
                            selected = recurrence == rec,
                            onClick = { recurrence = rec },
                            label = { Text(rec.label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (type == TransactionType.INCOME) "Already received" else "Already paid / cleared",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Zinc100
                    )
                    Switch(checked = isPaid, onCheckedChange = { isPaid = it })
                }

                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Tags (comma-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    val card = creditCards.firstOrNull { it.id == selectedAccountId }
                    val acctId = if (type == TransactionType.EXPENSE && card != null) card.id else "checking"
                    val acctName = if (type == TransactionType.EXPENSE && card != null) card.name else "Primary Checking"
                    val acctType = if (type == TransactionType.EXPENSE && card != null) AccountType.CREDIT_CARD else AccountType.CHECKING
                    onSave(
                        existing?.id,
                        name,
                        parsedAmount ?: 0.0,
                        type,
                        if (type == TransactionType.INCOME) "Income" else category,
                        date.trim().ifBlank { FormatUtils.torontoTodayStr() },
                        acctId,
                        acctName,
                        acctType,
                        isPaid,
                        recurrence,
                        notes,
                        tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("save_transaction_button")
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

@Composable
fun AmountActionDialog(
    title: String,
    subtitle: String,
    confirmLabel: String,
    initialAmount: String = "",
    allowZero: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
    secondaryDestructiveLabel: String? = null,
    onSecondaryDestructive: (() -> Unit)? = null
) {
    var text by remember { mutableStateOf(initialAmount) }
    val parsed = text.toDoubleOrNull()
    val valid = parsed != null && (if (allowZero) parsed >= 0.0 else parsed > 0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Zinc400)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Amount ($)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("amount_dialog_input")
                )
                if (secondaryDestructiveLabel != null && onSecondaryDestructive != null) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(
                        onClick = {
                            onSecondaryDestructive()
                            onDismiss()
                        }
                    ) {
                        Text(secondaryDestructiveLabel, color = Rose400)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    parsed?.let { onConfirm(it) }
                    onDismiss()
                },
                modifier = Modifier.testTag("amount_dialog_confirm")
            ) {
                Text(confirmLabel, color = if (valid) Emerald400 else Zinc400)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Zinc400)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpectedPayDialog(
    currentAmount: Double?,
    currentCadence: Recurrence,
    currentNextDate: String?,
    onDismiss: () -> Unit,
    onSave: (Double?, Recurrence, String?) -> Unit
) {
    var amountText by remember { mutableStateOf(currentAmount?.let { "%.2f".format(it) } ?: "") }
    var cadence by remember { mutableStateOf(if (currentCadence == Recurrence.NONE) Recurrence.BI_WEEKLY else currentCadence) }
    var nextDate by remember {
        mutableStateOf(currentNextDate ?: FormatUtils.torontoToday().plusDays(14).toString())
    }
    val parsed = amountText.toDoubleOrNull()
    val validDate = runCatching { LocalDate.parse(nextDate.trim()) }.isSuccess
    val valid = parsed != null && parsed > 0.0 && validDate

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        title = { Text("Expected Paycheque", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Used to project your 60-day cash flow and Safe to Spend balance until payday.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Zinc400
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Take-home pay ($)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                DatePickerField(
                    value = nextDate,
                    onValueChange = { nextDate = it },
                    label = "Next Payday",
                    inputTestTag = "expected_pay_date_input",
                    pickerButtonTestTag = "expected_pay_date_picker_button"
                )
                Text("Cadence", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(Recurrence.WEEKLY, Recurrence.BI_WEEKLY, Recurrence.MONTHLY).forEach { rec ->
                        FilterChip(
                            selected = cadence == rec,
                            onClick = { cadence = rec },
                            label = { Text(rec.label) }
                        )
                    }
                }
                if (currentAmount != null) {
                    TextButton(
                        onClick = {
                            onSave(null, Recurrence.BI_WEEKLY, null)
                            onDismiss()
                        }
                    ) {
                        Text("Clear expected pay", color = Rose400)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(parsed, cadence, nextDate.trim())
                    onDismiss()
                }
            ) {
                Text("Save", color = if (valid) Emerald400 else Zinc400)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Zinc400)
            }
        }
    )
}
