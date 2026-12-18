package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Contactless
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CreditCard
import com.example.data.remote.PayCardFundBillSelection
import com.example.domain.FormatUtils
import com.example.ui.components.AccountCloseDialog
import com.example.ui.components.AmountActionDialog
import com.example.ui.components.AnimatedCurrencyText
import com.example.ui.components.CloseAccountKind
import com.example.ui.components.CompactSummaryBar
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FinTrackProgressBar
import com.example.ui.components.MoneyText
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.SecondaryActionButton
import com.example.ui.components.SummaryMetric
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderStrong
import com.example.ui.theme.IsLightTheme
import com.example.ui.theme.Rose400
import com.example.ui.theme.Sky400
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc700
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.FinTrackUiState
import com.example.ui.viewmodel.FinTrackViewModel
import kotlin.math.abs
import kotlin.math.max

@Composable
fun CreditCardsScreen(
    uiState: FinTrackUiState,
    viewModel: FinTrackViewModel
) {
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val isSignedIn = connectionState.authMode == AuthMode.CONNECTED
    val cards = uiState.snapshot.creditCards
    var showEditor by remember { mutableStateOf(false) }
    var editingCard by remember { mutableStateOf<CreditCard?>(null) }
    var payingCard by remember { mutableStateOf<CreditCard?>(null) }
    var syncingCard by remember { mutableStateOf<CreditCard?>(null) }
    var closingCard by remember { mutableStateOf<CreditCard?>(null) }

    val totalBalance = cards.sumOf { max(0.0, it.currentBalance) }
    val totalLimit = cards.sumOf { it.creditLimit }
    val totalAvailable = max(0.0, totalLimit - totalBalance)
    val utilization = if (totalLimit > 0.0) (totalBalance / totalLimit) * 100.0 else 0.0
    val utilColor = when {
        utilization > 70.0 -> Rose400
        utilization > 30.0 -> Amber400
        else -> Emerald400
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Credit Cards",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Zinc100
                    )
                    PrimaryActionButton(
                        text = "Add Card",
                        icon = Icons.Outlined.Add,
                        onClick = {
                            editingCard = null
                            showEditor = true
                        },
                        testTag = "cards_add_button"
                    )
                }

                if (cards.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Total card balance",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Zinc400
                    )
                    Spacer(Modifier.height(2.dp))
                    AnimatedCurrencyText(
                        amount = totalBalance,
                        showCents = false,
                        color = Zinc100,
                        style = MaterialTheme.typography.displaySmall
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${FormatUtils.formatCurrency(totalAvailable, false)} available  ·  ${"%.1f".format(utilization)}% utilization",
                        style = MaterialTheme.typography.bodySmall,
                        color = utilColor
                    )
                }
            }
        }

        if (cards.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Outlined.CreditCard,
                    title = "No credit cards tracked yet",
                    description = "Add your cards to monitor statement balances, limits, and utilization ratios.",
                    actionLabel = "Add First Card",
                    onAction = {
                        editingCard = null
                        showEditor = true
                    },
                    testTag = "cards_empty_add_button"
                )
            }
        } else {
            items(cards, key = { it.id }) { card ->
                val displayBalance = max(0.0, card.currentBalance)
                val avail = max(0.0, card.creditLimit - displayBalance)
                val util = if (card.creditLimit > 0.0) (displayBalance / card.creditLimit) * 100.0 else 0.0
                val barColor = when {
                    util > 70.0 -> Rose400
                    util > 30.0 -> Amber400
                    else -> Emerald400
                }
                val isLight = IsLightTheme

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = Zinc900,
                    shadowElevation = if (isLight) 0.5.dp else 0.dp,
                    border = BorderStroke(if (isLight) 0.75.dp else 1.dp, if (isLight) GlassBorder else GlassBorderStrong)
                ) {
                    Column(
                        modifier = Modifier
                            .then(
                                if (!isLight) {
                                    Modifier.background(
                                        Brush.verticalGradient(
                                            colors = listOf(Zinc800.copy(alpha = 0.55f), Zinc950)
                                        )
                                    )
                                } else Modifier
                            )
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Matte metallic EMV chip
                                Box(
                                    modifier = Modifier
                                        .size(width = 38.dp, height = 28.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(Zinc700, Zinc800)
                                            )
                                        )
                                        .border(1.dp, GlassBorderStrong, RoundedCornerShape(6.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Outlined.Contactless,
                                        contentDescription = null,
                                        tint = Zinc300,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(card.name, style = MaterialTheme.typography.titleMedium, color = Zinc100)
                                    Text(
                                        text = card.dueDate?.let { "Due ${FormatUtils.formatShortDate(it)}" }
                                            ?: "No statement due date",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Zinc400
                                    )
                                }
                            }
                            Row {
                                IconButton(onClick = {
                                    editingCard = card
                                    showEditor = true
                                }) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Edit ${card.name}", tint = Zinc400, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        if (isSignedIn) closingCard = card
                                        else viewModel.deleteCreditCard(card.id)
                                    },
                                    modifier = Modifier.testTag("delete_card_${card.id}")
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete ${card.name}", tint = Zinc500, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("CURRENT BALANCE", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                            Text("${FormatUtils.formatCurrency(avail, false)} available", style = MaterialTheme.typography.labelSmall, color = Zinc400)
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            MoneyText(
                                text = FormatUtils.formatCurrency(displayBalance),
                                style = MaterialTheme.typography.headlineSmall,
                                color = Zinc100
                            )
                            Text(
                                text = "of ${FormatUtils.formatCurrency(card.creditLimit, false)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc500
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        FinTrackProgressBar(progress = (util / 100.0).toFloat(), color = barColor)

                        val statement = card.statement
                        if (statement != null) {
                            Spacer(Modifier.height(12.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Zinc950.copy(alpha = 0.65f))
                                    .border(1.dp, GlassBorder, RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                                    .testTag("card_statement_panel_${card.id}"),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val stBal = statement.statementBalance
                                if (stBal > 0.0 || !statement.dueDate.isNullOrBlank()) {
                                    Text(
                                        text = buildString {
                                            append("Statement balance: ${FormatUtils.formatCurrency(stBal)}")
                                            statement.dueDate?.let { append(" · Due ${FormatUtils.formatShortDate(it)}") }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Zinc300
                                    )
                                }
                                val sp = statement.scheduledPayment
                                if (sp != null) {
                                    Text(
                                        text = buildString {
                                            append("Scheduled payment: ${FormatUtils.formatCurrency(sp.amount)}")
                                            sp.date?.let { append(" on ${FormatUtils.formatShortDate(it)}") }
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Sky400,
                                        modifier = Modifier.testTag("card_scheduled_payment_${card.id}")
                                    )
                                    if (isSignedIn) {
                                        val fullTarget = sp.projectedBalance ?: displayBalance
                                        val canSetStatement = abs(sp.amount - stBal) > 0.01 && stBal > 0.0
                                        val canSetFull = abs(sp.amount - fullTarget) > 0.01 && fullTarget > 0.0
                                        if (canSetStatement || canSetFull) {
                                            FlowRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (canSetStatement) {
                                                    SecondaryActionButton(
                                                        text = "Pay statement (${FormatUtils.formatCurrency(stBal)})",
                                                        onClick = {
                                                            viewModel.adjustScheduledCardPayment(
                                                                cardId = card.id,
                                                                transactionId = sp.id,
                                                                payMode = "statement"
                                                            )
                                                        },
                                                        modifier = Modifier.testTag("card_sched_statement_${card.id}")
                                                    )
                                                }
                                                if (canSetFull) {
                                                    SecondaryActionButton(
                                                        text = "Pay full (${FormatUtils.formatCurrency(fullTarget)})",
                                                        onClick = {
                                                            viewModel.adjustScheduledCardPayment(
                                                                cardId = card.id,
                                                                transactionId = sp.id,
                                                                payMode = "full"
                                                            )
                                                        },
                                                        modifier = Modifier.testTag("card_sched_full_${card.id}")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (isSignedIn && card.fundBills.isNotEmpty()) {
                            val totalFundAvailable = card.fundBills.sumOf { it.use }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "${card.fundBills.size} funded ${if (card.fundBills.size == 1) "bill" else "bills"} on this card (${FormatUtils.formatCurrency(totalFundAvailable)} ready in funds)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Sky400,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SkySurface)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider(color = GlassBorder)
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${util.toInt()}% utilization",
                                style = MaterialTheme.typography.labelMedium,
                                color = barColor
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SecondaryActionButton(
                                    text = "Sync",
                                    icon = Icons.Outlined.Refresh,
                                    onClick = { syncingCard = card }
                                )
                                PrimaryActionButton(
                                    text = "Pay Balance",
                                    onClick = { payingCard = card },
                                    testTag = "pay_card_${card.id}"
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showEditor) {
        CreditCardEditorDialog(
            existing = editingCard,
            onDismiss = { showEditor = false },
            onSave = { id, name, bal, limit, due, apr ->
                viewModel.saveCreditCard(id, name, bal, limit, due, apr)
            }
        )
    }

    payingCard?.let { card ->
        PayCreditCardDialog(
            card = card,
            isSignedIn = isSignedIn,
            onDismiss = { payingCard = null },
            onConfirm = { amount, fundBills ->
                viewModel.payCreditCard(card.id, amount, fundBills)
            }
        )
    }

    syncingCard?.let { card ->
        val displayBalance = max(0.0, card.currentBalance)
        AmountActionDialog(
            title = "Sync ${card.name}",
            subtitle = "Enter the balance shown on your card statement. FinTrack records an adjustment for the difference.",
            confirmLabel = "Sync Balance",
            initialAmount = "%.2f".format(displayBalance),
            allowZero = true,
            onDismiss = { syncingCard = null },
            onConfirm = { viewModel.syncCreditCard(card.id, it) }
        )
    }

    closingCard?.let { card ->
        AccountCloseDialog(
            accountId = card.id,
            accountName = card.name,
            currentBalance = card.currentBalance,
            kind = CloseAccountKind.CREDIT_CARD,
            viewModel = viewModel,
            onDismiss = { closingCard = null },
            onArchive = { viewModel.deleteCreditCard(card.id) }
        )
    }
}

@Composable
private fun CreditCardEditorDialog(
    existing: CreditCard?,
    onDismiss: () -> Unit,
    onSave: (String?, String, Double, Double, String?, Double) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var balanceText by remember { mutableStateOf(existing?.currentBalance?.let { "%.2f".format(it) } ?: "0") }
    var limitText by remember { mutableStateOf(existing?.creditLimit?.let { "%.0f".format(it) } ?: "") }
    var dueDate by remember { mutableStateOf(existing?.dueDate ?: "") }
    var aprText by remember { mutableStateOf(existing?.apr?.let { "%.2f".format(it) } ?: "19.99") }

    val balVal = balanceText.toDoubleOrNull() ?: 0.0
    val limVal = limitText.toDoubleOrNull()
    val canSave = name.isNotBlank() && limVal != null && limVal > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        title = { Text(if (existing == null) "Add Credit Card" else "Edit Credit Card", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Card Name (e.g. Amex Cobalt)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { balanceText = it },
                        label = { Text("Balance ($)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it },
                        label = { Text("Limit ($)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = aprText,
                    onValueChange = { aprText = it },
                    label = { Text("APR %") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                DatePickerField(
                    value = dueDate,
                    onValueChange = { dueDate = it },
                    label = "Due Date (optional)",
                    allowBlank = true,
                    inputTestTag = "card_due_date_input",
                    pickerButtonTestTag = "card_due_date_picker_button"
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
                        balVal,
                        limVal ?: 0.0,
                        dueDate.trim().ifBlank { null },
                        aprText.toDoubleOrNull() ?: 19.99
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PayCreditCardDialog(
    card: CreditCard,
    isSignedIn: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Double, List<PayCardFundBillSelection>?) -> Unit
) {
    val displayBalance = max(0.0, card.currentBalance)
    val statementBalance = card.statement?.statementBalance?.takeIf { it > 0.0 }
    var amountText by remember(card.id) {
        mutableStateOf("%.2f".format(displayBalance))
    }
    val showFundBills = isSignedIn && card.fundBills.isNotEmpty()
    val checkedBills = remember(card.id, card.fundBills) {
        mutableStateMapOf<String, Boolean>().apply {
            card.fundBills.forEach { bill ->
                put(bill.billId, bill.use > 0.0)
            }
        }
    }

    val amountVal = amountText.trim().toDoubleOrNull()
    val canPay = amountVal != null && amountVal > 0.0
    val selectedFundsTotal = if (showFundBills) {
        card.fundBills.filter { checkedBills[it.billId] == true }.sumOf { it.use }
    } else 0.0
    val fromFunds = if (amountVal != null) minOf(amountVal, selectedFundsTotal) else 0.0
    val fromChecking = if (amountVal != null) max(0.0, amountVal - fromFunds) else 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        title = { Text("Pay ${card.name}", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Current balance: ${FormatUtils.formatCurrency(displayBalance)}. Paid from Primary Checking.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc400
                )
                if (statementBalance != null && abs(statementBalance - displayBalance) > 0.01) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = amountVal != null && abs(amountVal - statementBalance) < 0.01,
                            onClick = { amountText = "%.2f".format(statementBalance) },
                            label = { Text("Statement (${FormatUtils.formatCurrency(statementBalance)})") }
                        )
                        FilterChip(
                            selected = amountVal != null && abs(amountVal - displayBalance) < 0.01,
                            onClick = { amountText = "%.2f".format(displayBalance) },
                            label = { Text("Full (${FormatUtils.formatCurrency(displayBalance)})") }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount ($)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pay_card_amount_input")
                )

                if (showFundBills) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Zinc950.copy(alpha = 0.7f))
                            .border(1.dp, GlassBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                            .testTag("pay_card_fund_bills_section"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Use savings funds for bills on this card",
                            style = MaterialTheme.typography.labelMedium,
                            color = Zinc100
                        )
                        card.fundBills.forEach { bill ->
                            val checked = checkedBills[bill.billId] == true
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { checkedBills[bill.billId] = it },
                                    colors = CheckboxDefaults.colors(checkedColor = Emerald400)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = buildString {
                                            append(bill.title)
                                            bill.date?.let { append(" · ${FormatUtils.formatShortDate(it)}") }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Zinc100
                                    )
                                    Text(
                                        text = "Use ${FormatUtils.formatCurrency(bill.use)} from ${bill.goalName} (saved ${FormatUtils.formatCurrency(bill.saved)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Zinc400
                                    )
                                }
                            }
                        }
                        if (amountVal != null && amountVal > 0.0) {
                            HorizontalDivider(color = GlassBorder)
                            Text(
                                text = "From funds: ${FormatUtils.formatCurrency(fromFunds)} · From checking: ${FormatUtils.formatCurrency(fromChecking)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Emerald400
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canPay,
                onClick = {
                    val amt = amountVal ?: return@TextButton
                    val selections = if (showFundBills) {
                        card.fundBills.map { bill ->
                            PayCardFundBillSelection(
                                billId = bill.billId,
                                useFund = checkedBills[bill.billId] == true
                            )
                        }
                    } else null
                    onConfirm(amt, selections)
                    onDismiss()
                },
                modifier = Modifier.testTag("pay_card_confirm_button")
            ) {
                Text("Record Payment", color = if (canPay) Emerald400 else Zinc400)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = Zinc400) }
        }
    )
}
