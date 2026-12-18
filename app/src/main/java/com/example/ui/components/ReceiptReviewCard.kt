package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountType
import com.example.data.model.CreditCard
import com.example.domain.Categories
import com.example.domain.FormatUtils
import com.example.domain.ParsedReceipt
import com.example.domain.ReceiptConfidence
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseBorder
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc950

/**
 * Editable confirmation form populated from on-device OCR extraction before saving to the ledger.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReceiptReviewForm(
    parsed: ParsedReceipt,
    creditCards: List<CreditCard>,
    onScanAgain: () -> Unit,
    onSaveToLedger: (
        merchant: String,
        amount: Double,
        category: String,
        date: String,
        accountId: String,
        accountName: String,
        accountType: AccountType,
        notes: String
    ) -> Unit
) {
    var merchant by remember(parsed) { mutableStateOf(parsed.merchantName) }
    var amountText by remember(parsed) {
        mutableStateOf(parsed.totalAmount?.let { "%.2f".format(it) }.orEmpty())
    }
    var dateText by remember(parsed) { mutableStateOf(parsed.date) }
    var category by remember(parsed) { mutableStateOf(parsed.category) }
    var accountId by remember(parsed) { mutableStateOf(parsed.accountId) }
    var accountName by remember(parsed) { mutableStateOf(parsed.accountName) }
    var accountType by remember(parsed) { mutableStateOf(parsed.accountType) }
    var notes by remember(parsed) { mutableStateOf(parsed.notes) }
    var showRawText by remember { mutableStateOf(false) }

    val amountVal = amountText.toDoubleOrNull()
    val validDate = FormatUtils.parseDateOrNull(dateText.trim()) != null
    val canSave = merchant.isNotBlank() && amountVal != null && amountVal > 0.0 && validDate

    val (confFg, confBg, confBrd) = when (parsed.confidence) {
        ReceiptConfidence.HIGH -> Triple(Emerald400, EmeraldSurface, EmeraldBorder)
        ReceiptConfidence.MEDIUM -> Triple(Amber400, AmberSurface, AmberBorder)
        ReceiptConfidence.LOW -> Triple(Rose400, RoseSurface, RoseBorder)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        StaggeredEntryContainer(index = 0) {
            GlassPanel(
                modifier = Modifier.fillMaxWidth(),
                borderColor = confBrd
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
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(confBg)
                                .border(1.dp, confBrd, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ReceiptLong,
                                contentDescription = "Scanned receipt",
                                tint = confFg,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text("OCR EXTRACTION", style = MaterialTheme.typography.labelSmall, color = Zinc500)
                            Text("Review Receipt Details", style = MaterialTheme.typography.titleMedium, color = Zinc100)
                        }
                    }
                    Text(
                        text = parsed.confidence.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = confFg,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(confBg)
                            .border(1.dp, confBrd, RoundedCornerShape(999.dp))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                if (parsed.subtotalAmount != null || parsed.taxAmount != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Zinc950.copy(alpha = 0.7f))
                            .border(1.dp, GlassBorder, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        parsed.subtotalAmount?.let { sub ->
                            Text(
                                text = "Subtotal ${FormatUtils.formatCurrency(sub)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = Zinc400
                            )
                        }
                        parsed.taxAmount?.let { tax ->
                            Text(
                                text = "Tax ${FormatUtils.formatCurrency(tax)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = Zinc400
                            )
                        }
                    }
                }
            }
        }

        StaggeredEntryContainer(index = 1) {
            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = merchant,
                        onValueChange = { merchant = it },
                        label = { Text("Merchant / Description") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("receipt_merchant_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { next ->
                                if (next.isEmpty() || next.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                    amountText = next
                                }
                            },
                            label = { Text("Total ($)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("receipt_amount_input")
                        )
                        OutlinedTextField(
                            value = dateText,
                            onValueChange = { dateText = it },
                            label = { Text("Date (YYYY-MM-DD)") },
                            singleLine = true,
                            isError = !validDate,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("receipt_date_input")
                        )
                    }

                    Text("Category", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Categories.EXPENSE_CATEGORIES.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat) }
                            )
                        }
                    }

                    Text("Paid With", style = MaterialTheme.typography.labelMedium, color = Zinc400)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = accountType == AccountType.CHECKING,
                            onClick = {
                                accountId = "checking"
                                accountName = "Primary Checking"
                                accountType = AccountType.CHECKING
                            },
                            label = { Text("Primary Checking") }
                        )
                        creditCards.forEach { card ->
                            FilterChip(
                                selected = accountType == AccountType.CREDIT_CARD && accountId == card.id,
                                onClick = {
                                    accountId = card.id
                                    accountName = card.name
                                    accountType = AccountType.CREDIT_CARD
                                },
                                label = { Text(card.name) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("receipt_notes_input")
                    )
                }
            }
        }

        // Expandable Raw OCR Text Inspection
        if (parsed.rawText.isNotBlank()) {
            StaggeredEntryContainer(index = 2) {
                GlassPanel(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showRawText = !showRawText }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("receipt_toggle_raw_ocr"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "View Extracted OCR Text",
                            style = MaterialTheme.typography.labelLarge,
                            color = Zinc400
                        )
                        Icon(
                            imageVector = if (showRawText) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (showRawText) "Hide extracted text" else "Show extracted text",
                            tint = Zinc400
                        )
                    }
                    AnimatedVisibility(visible = showRawText) {
                        Column {
                            Spacer(Modifier.height(6.dp))
                            HorizontalDivider(color = GlassBorder)
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Zinc850)
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = parsed.rawText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    color = Zinc400
                                )
                            }
                        }
                    }
                }
            }
        }

        // Primary Action Bar
        StaggeredEntryContainer(index = 3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryActionButton(
                    text = "Scan Again",
                    icon = Icons.Outlined.DocumentScanner,
                    onClick = onScanAgain,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    testTag = "receipt_scan_again_button"
                )
                PrimaryActionButton(
                    text = "Save to Ledger",
                    icon = Icons.Outlined.Check,
                    enabled = canSave,
                    onClick = {
                        onSaveToLedger(
                            merchant.trim(),
                            amountVal ?: 0.0,
                            category,
                            dateText.trim(),
                            accountId,
                            accountName,
                            accountType,
                            notes.trim()
                        )
                    },
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = 48.dp),
                    testTag = "receipt_save_ledger_button"
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
