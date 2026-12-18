package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.AccountDeleteImpact
import com.example.domain.FormatUtils
import com.example.ui.theme.Amber300
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.FinTrackViewModel

enum class CloseAccountKind(val label: String, val finalPaymentHint: String) {
    CREDIT_CARD("Credit Card", "Pays card balance to $0 from Checking"),
    DEBT("Debt", "Pays remaining debt to $0 from Checking"),
    SAVINGS_GOAL("Savings Goal", "Moves saved balance back to Checking")
}

private val ADJUST_ZERO_REASONS = listOf(
    "written_off" to "Written off",
    "closed_by_bank" to "Closed by bank",
    "spent" to "Spent"
)

@Composable
fun AccountCloseDialog(
    accountId: String,
    accountName: String,
    currentBalance: Double,
    kind: CloseAccountKind,
    viewModel: FinTrackViewModel,
    onDismiss: () -> Unit,
    onArchive: () -> Unit
) {
    var isLoading by remember(accountId) { mutableStateOf(true) }
    var impact by remember(accountId) { mutableStateOf<AccountDeleteImpact?>(null) }
    var errorMsg by remember(accountId) { mutableStateOf<String?>(null) }
    var showAdjustReasonPicker by remember(accountId) { mutableStateOf(false) }
    var selectedReason by remember(accountId) { mutableStateOf(ADJUST_ZERO_REASONS.first().first) }

    LaunchedEffect(accountId) {
        isLoading = true
        errorMsg = null
        viewModel.fetchAccountDeleteImpact(accountId, accountName, currentBalance)
            .onSuccess {
                impact = it
                isLoading = false
            }
            .onFailure { err ->
                errorMsg = viewModel.formatBackendError(err)
                    .ifBlank { "Could not load account close impact from server." }
                isLoading = false
            }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        textContentColor = Zinc300,
        title = {
            Text(
                text = "Close $accountName",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                            Text(
                                text = "Checking impact before closing...",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc400
                            )
                        }
                    }
                    errorMsg != null -> {
                        Text(
                            text = errorMsg!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = Rose400
                        )
                        Text(
                            text = "You can still choose how to close or archive this ${kind.label.lowercase()}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Zinc400
                        )
                    }
                    impact != null -> {
                        val imp = impact!!
                        imp.message?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.bodyMedium, color = Zinc100)
                        }
                        imp.warning?.let { warn ->
                            Text(
                                text = warn,
                                style = MaterialTheme.typography.bodySmall,
                                color = Amber300,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AmberSurface)
                                    .padding(10.dp)
                            )
                        }
                        val bal = imp.balance ?: currentBalance
                        Text(
                            text = "Balance: ${FormatUtils.formatCurrency(bal)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Zinc100
                        )
                        if (imp.unpaidCount > 0) {
                            val itemWord = if (imp.unpaidCount == 1) "unpaid item" else "unpaid items"
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AmberSurface)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "${imp.unpaidCount} $itemWord (total ${FormatUtils.formatCurrency(imp.unpaidTotal)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Amber300
                                )
                                imp.unpaidTitles.forEach { title ->
                                    Text(
                                        text = "• $title",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Zinc100
                                    )
                                }
                            }
                        }
                        if (imp.details.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                imp.details.forEach { detail ->
                                    Text(
                                        text = "• $detail",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Zinc400
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isLoading) {
                    HorizontalDivider(color = GlassBorder)

                    // Option 1: Make final payment
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(
                            onClick = {
                                onDismiss()
                                viewModel.executeAccountFinalPayment(accountId, accountName)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Emerald400,
                                contentColor = Zinc950
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("account_close_final_payment_button")
                        ) {
                            Text("Make final payment", fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = kind.finalPaymentHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = Zinc500
                        )
                    }

                    // Option 2: Adjust to $0 with reason selector
                    if (showAdjustReasonPicker) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Zinc850)
                                .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Select adjustment reason",
                                style = MaterialTheme.typography.labelMedium,
                                color = Zinc300
                            )
                            ADJUST_ZERO_REASONS.forEach { (key, label) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { selectedReason = key }
                                        .padding(vertical = 2.dp)
                                        .testTag("adjust_zero_reason_$key"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selectedReason == key,
                                        onClick = { selectedReason = key },
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = Emerald400,
                                            unselectedColor = Zinc500
                                        )
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Zinc100
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    viewModel.executeAccountAdjustToZero(accountId, accountName, selectedReason)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("account_close_confirm_adjust_zero_button")
                            ) {
                                Text("Confirm Adjust to $0", color = Amber300)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { showAdjustReasonPicker = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("account_close_adjust_zero_button")
                        ) {
                            Text("Adjust to $0", color = Zinc100)
                        }
                    }

                    // Option 3: Archive (existing delete behavior)
                    val canArchive = impact?.canRetire != false
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onArchive()
                            },
                            enabled = canArchive,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("account_close_archive_button")
                        ) {
                            Text("Archive", color = if (canArchive) Rose400 else Zinc500)
                        }
                        if (!canArchive) {
                            Text(
                                text = "Archive is available once the balance is $0.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc400
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Zinc400)
            }
        }
    )
}
