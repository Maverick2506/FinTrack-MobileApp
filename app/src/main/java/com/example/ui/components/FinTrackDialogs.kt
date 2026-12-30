package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.CreditCard
import com.example.data.model.Debt
import com.example.data.model.Recurrence
import com.example.data.model.SavingsGoal
import com.example.data.model.Transaction
import com.example.data.model.TransactionType
import com.example.domain.Categories
import com.example.domain.FormatUtils
import com.example.domain.PaymentNotificationParser
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToLong

data class TransactionFormSubmission(
    val existingId: String?,
    val name: String,
    val amount: Double,
    val type: TransactionType,
    val category: String,
    val date: String,
    val accountId: String,
    val accountName: String,
    val accountType: AccountType,
    val toAccountId: String? = null,
    val toAccountName: String? = null,
    val isPaid: Boolean,
    val recurrence: Recurrence,
    val notes: String,
    val tags: List<String>,
    val applyToBalance: Boolean? = null,
    val alreadyInCardBalance: Boolean = false,
    val isTaxExclusive: Boolean? = null,
    val taxRate: Double? = null,
    val baseAmount: Double? = null
)

private enum class PayTargetKind { DEBT, CREDIT_CARD }

private data class PayTargetOption(
    val id: String,
    val name: String,
    val balance: Double,
    val kind: PayTargetKind
)

data class PaymentPromptEditorContext(
    val promptId: String,
    val prefillName: String,
    val prefillAmount: Double?,
    val prefillCategory: String,
    val prefillDate: String,
    val prefillAccountId: String,
    val matchedCard: Boolean,
    val cardHint: String?,
    val cardLast4: String?,
    val originalForeignAmount: String?,
    val rawText: String,
    val isIncomplete: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorDialog(
    existing: Transaction?,
    creditCards: List<CreditCard>,
    debts: List<Debt> = emptyList(),
    savingsGoals: List<SavingsGoal> = emptyList(),
    payeeSuggestions: List<String> = emptyList(),
    defaultRecurrence: Recurrence = Recurrence.NONE,
    paymentPromptContext: PaymentPromptEditorContext? = null,
    existingTransactions: List<Transaction> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (TransactionFormSubmission) -> Unit
) {
    val payTargetOptions = remember(debts, creditCards, existing) {
        val debtOptions = debts
            .filter { it.totalRemaining > 0.0 || it.id == existing?.toAccountId }
            .map {
                PayTargetOption(
                    id = it.id,
                    name = it.name,
                    balance = max(0.0, it.totalRemaining),
                    kind = PayTargetKind.DEBT
                )
            }
        val cardOptions = creditCards.map {
            PayTargetOption(
                id = it.id,
                name = it.name,
                balance = max(0.0, it.currentBalance),
                kind = PayTargetKind.CREDIT_CARD
            )
        }
        debtOptions + cardOptions
    }

    val existingSavingsGoal = remember(existing, savingsGoals) {
        existing?.toAccountId?.let { tid -> savingsGoals.firstOrNull { it.id == tid } }
    }
    val initialTargetId = remember(existing, payTargetOptions) {
        existing?.toAccountId?.takeIf { tid -> payTargetOptions.any { it.id == tid } }
    }
    val isEditingDebtOrCardPayment = initialTargetId != null
    val isEditingSavingsTransfer = existing?.type == TransactionType.TRANSFER &&
        (existingSavingsGoal != null || existing.category.equals("Savings Transfer", ignoreCase = true))
    val isEditingLegacyTransfer = existing?.type == TransactionType.TRANSFER &&
        !isEditingDebtOrCardPayment && !isEditingSavingsTransfer

    var type by remember(existing, paymentPromptContext) {
        mutableStateOf(existing?.type ?: TransactionType.EXPENSE)
    }
    var name by remember(existing, paymentPromptContext) {
        mutableStateOf(existing?.name ?: paymentPromptContext?.prefillName ?: "")
    }
    var amountText by remember(existing, paymentPromptContext) {
        val initialAmt = when {
            existing != null && existing.isTaxExclusive == true && existing.baseAmount != null -> existing.baseAmount
            existing != null -> existing.amount
            paymentPromptContext != null -> paymentPromptContext.prefillAmount
            else -> null
        }
        mutableStateOf(initialAmt?.let { "%.2f".format(it) } ?: "")
    }
    var category by remember(existing, paymentPromptContext) {
        mutableStateOf(existing?.category ?: paymentPromptContext?.prefillCategory ?: "Food & Drink")
    }
    var date by remember(existing, paymentPromptContext) {
        mutableStateOf(existing?.date ?: paymentPromptContext?.prefillDate ?: FormatUtils.torontoTodayStr())
    }
    var selectedAccountId by remember(existing, paymentPromptContext) {
        mutableStateOf(existing?.accountId ?: paymentPromptContext?.prefillAccountId ?: "checking")
    }
    var selectedTargetId by remember(existing, paymentPromptContext) { mutableStateOf(initialTargetId) }
    var isPaid by remember(existing, paymentPromptContext) {
        mutableStateOf(existing?.isPaid ?: true)
    }
    var recurrence by remember(existing, paymentPromptContext) {
        mutableStateOf(existing?.recurrence ?: defaultRecurrence)
    }
    var notes by remember(existing, paymentPromptContext) { mutableStateOf(existing?.notes ?: "") }
    var tagsText by remember(existing, paymentPromptContext) {
        mutableStateOf(existing?.tags?.joinToString(", ") ?: "")
    }
    var alreadyInCardBalance by remember(existing, paymentPromptContext) { mutableStateOf(false) }
    var taxEnabled by remember(existing, paymentPromptContext) { mutableStateOf(existing?.isTaxExclusive == true) }
    var taxRateText by remember(existing, paymentPromptContext) {
        val initRate = existing?.taxRate?.let { rate ->
            if (rate % 1.0 == 0.0) rate.toInt().toString() else "%.2f".format(rate)
        } ?: "13"
        mutableStateOf(initRate)
    }
    var saveSubmitted by remember(existing, paymentPromptContext) { mutableStateOf(false) }

    val selectedTarget = payTargetOptions.firstOrNull { it.id == selectedTargetId }
    val parsedAmount = amountText.toDoubleOrNull()
    val parsedDate = FormatUtils.parseDateOrNull(date.trim())
    val validDate = parsedDate != null
    val isPastDate = parsedDate != null && parsedDate.isBefore(FormatUtils.torontoToday())
    val showPayTowardsPicker = !isEditingSavingsTransfer &&
        !isEditingLegacyTransfer &&
        type != TransactionType.INCOME &&
        (category == "Debt" || category == "Credit Card Payment" || selectedTarget != null || isEditingDebtOrCardPayment)
    val showAccountChips = !isEditingSavingsTransfer &&
        !isEditingLegacyTransfer &&
        type == TransactionType.EXPENSE &&
        selectedTarget == null &&
        creditCards.isNotEmpty()
    val isCardSelected = selectedTarget == null &&
        type == TransactionType.EXPENSE &&
        creditCards.any { it.id == selectedAccountId }
    val showAlreadyInCardBalance = existing == null && isCardSelected && isPastDate
    val showTaxOption = !isEditingSavingsTransfer &&
        !isEditingLegacyTransfer &&
        type == TransactionType.EXPENSE &&
        selectedTarget == null
    val effectiveTaxEnabled = showTaxOption && taxEnabled
    val parsedTaxRate = taxRateText.toDoubleOrNull()
    val totalWithTax = if (
        effectiveTaxEnabled &&
        parsedAmount != null &&
        parsedAmount > 0.0 &&
        parsedTaxRate != null &&
        parsedTaxRate >= 0.0
    ) {
        (parsedAmount * (1.0 + parsedTaxRate / 100.0) * 100.0).roundToLong() / 100.0
    } else {
        0.0
    }
    val taxValid = !effectiveTaxEnabled || (parsedTaxRate != null && parsedTaxRate >= 0.0 && parsedTaxRate <= 100.0)
    val effectiveAmountForDupCheck = if (effectiveTaxEnabled && totalWithTax > 0.0) totalWithTax else parsedAmount
    val possibleDuplicate = remember(paymentPromptContext, effectiveAmountForDupCheck, date, existingTransactions) {
        if (paymentPromptContext == null) {
            null
        } else {
            PaymentNotificationParser.findPossibleDuplicateTransaction(
                amount = effectiveAmountForDupCheck,
                dateStr = date.trim(),
                transactions = existingTransactions
            )
        }
    }
    val canSave = !saveSubmitted && name.isNotBlank() && parsedAmount != null && parsedAmount > 0.0 && validDate && taxValid

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        title = {
            Text(
                text = when {
                    paymentPromptContext != null -> "Record Payment"
                    existing == null -> "Add Transaction"
                    else -> "Edit Transaction"
                },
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
                if (possibleDuplicate != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AmberSurface,
                        border = BorderStroke(1.dp, AmberBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_duplicate_warning_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "This may already be recorded",
                                style = MaterialTheme.typography.labelLarge,
                                color = Amber400,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${possibleDuplicate.name} · ${FormatUtils.formatShortDateWithYear(possibleDuplicate.date)} (${if (possibleDuplicate.isPaid) "Paid" else "Unpaid"})",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc100
                            )
                        }
                    }
                }

                if (paymentPromptContext != null && (!paymentPromptContext.originalForeignAmount.isNullOrBlank() || paymentPromptContext.isIncomplete)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Zinc850,
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_payment_prompt_source_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!paymentPromptContext.originalForeignAmount.isNullOrBlank()) {
                                Text(
                                    text = "Original amount: ${paymentPromptContext.originalForeignAmount} (enter CAD amount below)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Amber400,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (paymentPromptContext.rawText.isNotBlank()) {
                                Text(
                                    text = paymentPromptContext.rawText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Zinc300
                                )
                            }
                        }
                    }
                }
                if (isEditingSavingsTransfer) {
                    val goalLabel = existingSavingsGoal?.name ?: existing?.toAccountName ?: "Savings Goal"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldSurface,
                        border = BorderStroke(1.dp, EmeraldBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Contributes to $goalLabel",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Emerald400,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                } else if (isEditingLegacyTransfer) {
                    val destLabel = existing?.toAccountName?.let { "Transfer to $it" } ?: "Transfer"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Zinc850,
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = destLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Zinc300,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                } else if (existing?.type != TransactionType.TRANSFER) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            TransactionType.EXPENSE to "Expense",
                            TransactionType.INCOME to "Income"
                        ).forEach { (option, label) ->
                            FilterChip(
                                selected = type == option,
                                onClick = {
                                    type = option
                                    if (option == TransactionType.INCOME) {
                                        selectedTargetId = null
                                        taxEnabled = false
                                    }
                                },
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

                val matchingPayees = remember(name, payeeSuggestions) {
                    val q = name.trim()
                    if (q.isEmpty() || payeeSuggestions.isEmpty()) {
                        emptyList()
                    } else {
                        payeeSuggestions
                            .filter { it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true) }
                            .take(5)
                    }
                }
                if (matchingPayees.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Zinc850,
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tx_payee_suggestions")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            matchingPayees.forEachIndexed { idx, suggestion ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clickable { name = suggestion }
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Zinc100,
                                        maxLines = 1
                                    )
                                }
                                if (idx < matchingPayees.lastIndex) {
                                    HorizontalDivider(color = GlassBorder)
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(if (effectiveTaxEnabled) "Pre-tax Amount ($)" else "Amount ($)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_amount_input")
                )

                if (selectedTarget != null && amountText.isBlank() && selectedTarget.balance > 0.0) {
                    OutlinedButton(
                        onClick = { amountText = "%.2f".format(selectedTarget.balance) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Pay full (${FormatUtils.formatCurrency(selectedTarget.balance)})", color = Emerald400)
                    }
                }

                if (showTaxOption) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("+ tax", style = MaterialTheme.typography.bodyMedium, color = Zinc100)
                        Switch(
                            checked = taxEnabled,
                            onCheckedChange = { taxEnabled = it },
                            modifier = Modifier.testTag("tax_switch")
                        )
                    }
                    if (taxEnabled) {
                        OutlinedTextField(
                            value = taxRateText,
                            onValueChange = { taxRateText = it },
                            label = { Text("Tax rate (%)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("5", "13", "15").forEach { preset ->
                                FilterChip(
                                    selected = taxRateText.trim() == preset,
                                    onClick = { taxRateText = preset },
                                    label = { Text("$preset%") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Emerald400,
                                        selectedLabelColor = Zinc950
                                    )
                                )
                            }
                        }
                        Text(
                            text = "Total with tax: ${FormatUtils.formatCurrency(totalWithTax)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Emerald400,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                DatePickerField(
                    value = date,
                    onValueChange = { date = it },
                    label = "Date",
                    inputTestTag = "tx_date_input",
                    pickerButtonTestTag = "tx_date_picker_button"
                )

                if (!isEditingSavingsTransfer && !isEditingLegacyTransfer && type != TransactionType.INCOME) {
                    val displayCategories = if (
                        category.isNotBlank() &&
                        category != "Income" &&
                        category !in Categories.EXPENSE_CATEGORIES
                    ) {
                        Categories.EXPENSE_CATEGORIES + category
                    } else {
                        Categories.EXPENSE_CATEGORIES
                    }
                    Text("Category", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        displayCategories.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = {
                                    category = cat
                                    if (cat != "Debt" && cat != "Credit Card Payment") {
                                        selectedTargetId = null
                                        if (type == TransactionType.TRANSFER) {
                                            type = TransactionType.EXPENSE
                                        }
                                    }
                                },
                                label = { Text(cat, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Emerald400,
                                    selectedLabelColor = Zinc950
                                )
                            )
                        }
                    }

                    if (showPayTowardsPicker) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pay_towards_picker"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Pay towards", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                            PayTowardsOptionRow(
                                title = "General debt expense",
                                subtitle = "No account linked · normal expense",
                                selected = selectedTargetId == null,
                                onClick = {
                                    selectedTargetId = null
                                    if (type == TransactionType.TRANSFER) {
                                        type = TransactionType.EXPENSE
                                    }
                                    if (category == "Credit Card Payment") {
                                        category = "Debt"
                                    }
                                }
                            )
                            payTargetOptions.forEach { option ->
                                val subtitle = if (option.kind == PayTargetKind.DEBT) {
                                    "${FormatUtils.formatCurrency(option.balance)} left"
                                } else {
                                    "${FormatUtils.formatCurrency(option.balance)} balance"
                                }
                                PayTowardsOptionRow(
                                    title = option.name,
                                    subtitle = subtitle,
                                    selected = selectedTargetId == option.id,
                                    onClick = {
                                        selectedTargetId = option.id
                                        selectedAccountId = "checking"
                                        taxEnabled = false
                                        category = if (option.kind == PayTargetKind.CREDIT_CARD) {
                                            "Credit Card Payment"
                                        } else {
                                            "Debt"
                                        }
                                        if (name.isBlank() || name.startsWith("Payment for ")) {
                                            name = "Payment for ${option.name}"
                                        }
                                    }
                                )
                            }
                            if (selectedTarget != null) {
                                val entered = parsedAmount ?: 0.0
                                val remainingAfter = max(0.0, selectedTarget.balance - entered)
                                val paidOff = remainingAfter <= 0.005
                                Text(
                                    text = "${FormatUtils.formatCurrency(remainingAfter)} left${if (paidOff) " 🎉" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (paidOff) Emerald400 else Zinc300,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    if (showAccountChips) {
                        Text("Account", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                        if (paymentPromptContext != null && !paymentPromptContext.matchedCard && !paymentPromptContext.cardHint.isNullOrBlank()) {
                            Text(
                                text = "Detected card \"${paymentPromptContext.cardHint}\" wasn't recognized. Pick an account below to remember it on this device.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Amber400,
                                modifier = Modifier.testTag("tx_unknown_card_hint")
                            )
                        }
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

                    if (showAlreadyInCardBalance) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Already in card balance",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Zinc100
                                )
                                Text(
                                    text = "Don't add this past charge to your card balance",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Zinc400
                                )
                            }
                            Switch(
                                checked = alreadyInCardBalance,
                                onCheckedChange = { alreadyInCardBalance = it },
                                modifier = Modifier.testTag("already_in_card_balance_switch")
                            )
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
                    if (saveSubmitted) return@TextButton
                    saveSubmitted = true
                    val enteredAmount = parsedAmount ?: 0.0
                    val applyTax = effectiveTaxEnabled && parsedTaxRate != null
                    val finalAmount = if (applyTax) totalWithTax else enteredAmount
                    val finalIsTaxExclusive = when {
                        applyTax -> true
                        existing?.isTaxExclusive == true -> false
                        else -> null
                    }
                    val finalTaxRate = if (applyTax) parsedTaxRate else null
                    val finalBaseAmount = if (applyTax) enteredAmount else null

                    val finalType: TransactionType
                    val finalCategory: String
                    val acctId: String
                    val acctName: String
                    val acctType: AccountType
                    val toAcctId: String?
                    val toAcctName: String?

                    when {
                        isEditingSavingsTransfer || isEditingLegacyTransfer -> {
                            finalType = TransactionType.TRANSFER
                            finalCategory = existing?.category ?: category
                            acctId = existing?.accountId ?: "checking"
                            acctName = existing?.accountName ?: "Primary Checking"
                            acctType = existing?.accountType ?: AccountType.CHECKING
                            toAcctId = existing?.toAccountId
                            toAcctName = existing?.toAccountName
                        }
                        selectedTarget != null -> {
                            finalType = TransactionType.TRANSFER
                            finalCategory = if (selectedTarget.kind == PayTargetKind.CREDIT_CARD) {
                                "Credit Card Payment"
                            } else {
                                "Debt"
                            }
                            acctId = "checking"
                            acctName = "Primary Checking"
                            acctType = AccountType.CHECKING
                            toAcctId = selectedTarget.id
                            toAcctName = selectedTarget.name
                        }
                        else -> {
                            finalType = if (type == TransactionType.INCOME) {
                                TransactionType.INCOME
                            } else {
                                TransactionType.EXPENSE
                            }
                            finalCategory = when {
                                finalType == TransactionType.INCOME -> "Income"
                                category == "Credit Card Payment" -> "Debt"
                                else -> category
                            }
                            val card = creditCards.firstOrNull { it.id == selectedAccountId }
                            acctId = if (finalType == TransactionType.EXPENSE && card != null) card.id else "checking"
                            acctName = if (finalType == TransactionType.EXPENSE && card != null) card.name else "Primary Checking"
                            acctType = if (finalType == TransactionType.EXPENSE && card != null) {
                                AccountType.CREDIT_CARD
                            } else {
                                AccountType.CHECKING
                            }
                            toAcctId = null
                            toAcctName = null
                        }
                    }

                    onSave(
                        TransactionFormSubmission(
                            existingId = existing?.id,
                            name = name,
                            amount = finalAmount,
                            type = finalType,
                            category = finalCategory,
                            date = date.trim().ifBlank { FormatUtils.torontoTodayStr() },
                            accountId = acctId,
                            accountName = acctName,
                            accountType = acctType,
                            toAccountId = toAcctId,
                            toAccountName = toAcctName,
                            isPaid = isPaid,
                            recurrence = recurrence,
                            notes = notes,
                            tags = tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() },
                            applyToBalance = if (showAlreadyInCardBalance && !alreadyInCardBalance) true else null,
                            alreadyInCardBalance = showAlreadyInCardBalance && alreadyInCardBalance,
                            isTaxExclusive = finalIsTaxExclusive,
                            taxRate = finalTaxRate,
                            baseAmount = finalBaseAmount
                        )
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
private fun PayTowardsOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) EmeraldSurface else Zinc850,
        border = BorderStroke(1.dp, if (selected) EmeraldBorder else GlassBorder),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selected) Emerald400 else Zinc100,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc400
                )
            }
            Icon(
                imageVector = if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (selected) "Selected" else "Not selected",
                tint = if (selected) Emerald400 else Zinc400,
                modifier = Modifier.size(18.dp)
            )
        }
    }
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
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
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
