package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PendingPaymentPrompt
import com.example.domain.FormatUtils
import com.example.domain.PaymentNotificationParser
import com.example.ui.theme.Amber400
import com.example.ui.theme.AmberBorder
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950

@Composable
fun PaymentPromptsOverviewCard(
    prompts: List<PendingPaymentPrompt>,
    onRecord: (PendingPaymentPrompt) -> Unit,
    onIgnore: (String) -> Unit,
    onIgnoreAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (prompts.isEmpty()) return

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, EmeraldBorder, RoundedCornerShape(16.dp))
            .testTag("overview_payment_prompts_card"),
        color = Zinc900,
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Receipt,
                        contentDescription = null,
                        tint = Emerald400,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Payments to record",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Zinc100
                    )
                    Text(
                        text = "${prompts.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Emerald400,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(EmeraldSurface)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                TextButton(
                    onClick = onIgnoreAll,
                    modifier = Modifier.testTag("payment_prompts_ignore_all_button")
                ) {
                    Text(
                        text = "Ignore all",
                        style = MaterialTheme.typography.labelMedium,
                        color = Zinc400
                    )
                }
            }

            prompts.forEachIndexed { idx, prompt ->
                if (idx > 0) {
                    HorizontalDivider(color = GlassBorder)
                }
                val dateLabel = FormatUtils.formatShortDate(
                    PaymentNotificationParser.epochMillisToTorontoDate(prompt.arrivedAtMillis)
                )
                val headline = prompt.merchant?.takeIf { it.isNotBlank() } ?: "Payment alert"
                val amountLabel = when {
                    prompt.amount != null && prompt.amount > 0.0 -> FormatUtils.formatCurrency(prompt.amount)
                    !prompt.originalForeignAmount.isNullOrBlank() -> prompt.originalForeignAmount
                    else -> "Amount needed"
                }
                val subtitleParts = buildList {
                    add(dateLabel)
                    prompt.cardHint?.takeIf { it.isNotBlank() }?.let { add(it) }
                    if (!prompt.originalForeignAmount.isNullOrBlank()) {
                        add("Foreign currency")
                    } else if (prompt.isIncomplete) {
                        add("Review details")
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = headline,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = Zinc100,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitleParts.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc400,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = amountLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                            color = if (prompt.amount != null) Zinc100 else Amber400
                        )
                    }

                    if (prompt.isIncomplete && prompt.rawText.isNotBlank()) {
                        Text(
                            text = prompt.rawText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Zinc400,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Zinc850)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onRecord(prompt) }
                                .testTag("payment_prompt_record_${prompt.id}"),
                            color = EmeraldSurface,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, EmeraldBorder)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Record",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Emerald400,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onIgnore(prompt.id) }
                                .testTag("payment_prompt_ignore_${prompt.id}"),
                            color = Zinc850,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Ignore",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Zinc300
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaymentPromptsSettingsSection(
    enabled: Boolean,
    notificationAccessEnabled: Boolean,
    hasNotificationPermission: Boolean,
    enabledPackages: Set<String>,
    observedPackages: Set<String>,
    pendingCount: Int,
    onToggleEnabled: (Boolean) -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onOpenAppInfoSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onTogglePackageEnabled: (String, Boolean) -> Unit,
    onAddPackage: (String) -> Unit,
    onSendTestPrompt: () -> Unit,
    onPastePaymentAlert: (String) -> Unit
) {
    var showAddPackageDialog by remember { mutableStateOf(false) }
    var showPasteAlertDialog by remember { mutableStateOf(false) }

    val builtInPackages = remember {
        listOf(
            PaymentNotificationParser.PKG_GOOGLE_WALLET to "Google Wallet",
            PaymentNotificationParser.PKG_SAMSUNG_PAY to "Samsung Wallet / Pay",
            PaymentNotificationParser.PKG_GOOGLE_PLAY_SERVICES to "Google Play services"
        )
    }
    val builtInKeys = remember(builtInPackages) { builtInPackages.map { it.first.lowercase() }.toSet() }
    val otherPackages = remember(enabledPackages, observedPackages, builtInKeys) {
        (enabledPackages + observedPackages)
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.lowercase() !in builtInKeys }
            .distinctBy { it.lowercase() }
            .sortedWith(
                compareByDescending<String> { pkg -> enabledPackages.any { it.equals(pkg, ignoreCase = true) } }
                    .thenBy { it.lowercase() }
            )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Payment prompts",
            style = MaterialTheme.typography.titleSmall,
            color = Zinc400,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, GlassBorder, RoundedCornerShape(14.dp))
                .testTag("settings_payment_prompts_section"),
            color = Zinc900,
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Payment prompts",
                            style = MaterialTheme.typography.titleSmall,
                            color = Zinc100
                        )
                        Text(
                            text = if (enabled) {
                                "On · asks before recording ($pendingCount pending)"
                            } else {
                                "Off by default · never saves transactions automatically"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (enabled) Emerald400 else Zinc400
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = enabled,
                        onCheckedChange = onToggleEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Zinc950,
                            checkedTrackColor = Emerald400,
                            uncheckedThumbColor = Zinc400,
                            uncheckedTrackColor = Zinc800
                        ),
                        modifier = Modifier.testTag("settings_payment_prompts_switch")
                    )
                }

                Text(
                    text = "When enabled, FinTrack checks each incoming notification's sender package first and drops non-enabled apps without reading, storing, or logging their text. For enabled apps (and shared or pasted alerts), FinTrack reads only the notification title, text, expanded text, and subtext locally on this device to prefill a prompt—never sent to the server, Gemini, backup, or logs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc400
                )

                // Notification listener access status & button
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (notificationAccessEnabled) EmeraldSurface else Zinc850,
                    border = BorderStroke(1.dp, if (notificationAccessEnabled) EmeraldBorder else GlassBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_payment_prompts_access_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Notification access",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Zinc100
                                )
                                Text(
                                    text = if (notificationAccessEnabled) {
                                        "Access granted · listens in background when Payment prompts is on"
                                    } else {
                                        "Access off · grant access to detect wallet & bank notifications"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (notificationAccessEnabled) Emerald400 else Amber400
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                onClick = onOpenNotificationAccessSettings,
                                modifier = Modifier.testTag("settings_payment_prompts_open_access_button")
                            ) {
                                Text(
                                    text = if (notificationAccessEnabled) "Manage" else "Open",
                                    color = Emerald400
                                )
                            }
                        }

                        if (!notificationAccessEnabled) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = AmberSurface,
                                border = BorderStroke(1.dp, AmberBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Blocked or grayed out? On Android 13+, sideloaded apps require \"Allow restricted settings\": open Settings > Apps > FinTrack, tap the ⋮ menu in the top-right corner, tap \"Allow restricted settings\", then return to Notification access.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Amber400
                                    )
                                    TextButton(
                                        onClick = onOpenAppInfoSettings,
                                        modifier = Modifier.testTag("settings_payment_prompts_app_info_button")
                                    ) {
                                        Text("Open FinTrack App info", color = Zinc100)
                                    }
                                }
                            }
                        }
                    }
                }

                // Notification posting permission status
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Prompt notifications",
                            style = MaterialTheme.typography.labelLarge,
                            color = Zinc100
                        )
                        Text(
                            text = if (hasNotificationPermission) {
                                "Allowed · amount & merchant hidden on lock screen"
                            } else {
                                "Notifications blocked · enable to receive Record/Ignore prompts"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasNotificationPermission) Emerald400 else Amber400
                        )
                    }
                    if (!hasNotificationPermission) {
                        Spacer(Modifier.width(8.dp))
                        TextButton(
                            onClick = onRequestNotificationPermission,
                            modifier = Modifier.testTag("settings_payment_prompts_enable_notif_button")
                        ) {
                            Text("Allow", color = Emerald400)
                        }
                    }
                }

                HorizontalDivider(color = GlassBorder)

                // Allowed & observed app package list
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Apps to watch",
                                style = MaterialTheme.typography.labelLarge,
                                color = Zinc100
                            )
                            Text(
                                text = "Stores package names only. Other apps are dropped without reading.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc400
                            )
                        }
                        IconButton(
                            onClick = { showAddPackageDialog = true },
                            modifier = Modifier.testTag("settings_payment_prompts_add_app_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = "Add app package",
                                tint = Emerald400
                            )
                        }
                    }

                    builtInPackages.forEach { (pkg, label) ->
                        val isOn = enabledPackages.any { it.equals(pkg, ignoreCase = true) }
                        PaymentPromptPackageToggleRow(
                            title = label,
                            packageName = pkg,
                            checked = isOn,
                            onCheckedChange = { checked -> onTogglePackageEnabled(pkg, checked) },
                            testTagName = "settings_payment_app_${pkg.replace('.', '_')}"
                        )
                    }

                    if (otherPackages.isNotEmpty()) {
                        Text(
                            text = "Apps seen since access was enabled",
                            style = MaterialTheme.typography.labelMedium,
                            color = Zinc400,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        otherPackages.forEach { pkg ->
                            val isOn = enabledPackages.any { it.equals(pkg, ignoreCase = true) }
                            PaymentPromptPackageToggleRow(
                                title = pkg,
                                packageName = if (isOn) "Enabled" else "Seen notification · off",
                                checked = isOn,
                                onCheckedChange = { checked -> onTogglePackageEnabled(pkg, checked) },
                                testTagName = "settings_payment_app_${pkg.replace('.', '_')}"
                            )
                        }
                    } else if (notificationAccessEnabled && enabled) {
                        Text(
                            text = "Other apps (like your bank) will appear here after they send a notification so you can turn them on.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Zinc500
                        )
                    }
                }

                HorizontalDivider(color = GlassBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showPasteAlertDialog = true }
                            .testTag("settings_payment_prompts_paste_button"),
                        color = Zinc850,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 13.dp, horizontal = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentPaste,
                                contentDescription = null,
                                tint = Zinc100,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Paste alert",
                                style = MaterialTheme.typography.labelLarge,
                                color = Zinc100
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSendTestPrompt() }
                            .testTag("settings_payment_prompts_test_button"),
                        color = EmeraldSurface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, EmeraldBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 13.dp, horizontal = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                tint = Emerald400,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Send test prompt",
                                style = MaterialTheme.typography.labelLarge,
                                color = Emerald400
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddPackageDialog) {
        var pkgInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddPackageDialog = false },
            containerColor = Zinc900,
            titleContentColor = Zinc100,
            title = { Text("Add payment app package", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter an app package name (for example, your bank app's package ID). Only the package name is stored.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc400
                    )
                    OutlinedTextField(
                        value = pkgInput,
                        onValueChange = { pkgInput = it },
                        label = { Text("Package name") },
                        placeholder = { Text("com.example.bank") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_payment_app_package_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = pkgInput.trim().contains("."),
                    onClick = {
                        onAddPackage(pkgInput.trim())
                        showAddPackageDialog = false
                    },
                    modifier = Modifier.testTag("confirm_add_payment_app_package_button")
                ) {
                    Text("Add", color = if (pkgInput.trim().contains(".")) Emerald400 else Zinc500)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddPackageDialog = false }) {
                    Text("Cancel", color = Zinc400)
                }
            }
        )
    }

    if (showPasteAlertDialog) {
        var alertInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteAlertDialog = false },
            containerColor = Zinc900,
            titleContentColor = Zinc100,
            title = { Text("Paste payment alert", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste a Google Wallet, Samsung Wallet, or bank payment alert to parse it locally and queue a prompt.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc400
                    )
                    OutlinedTextField(
                        value = alertInput,
                        onValueChange = { alertInput = it },
                        label = { Text("Payment alert text") },
                        placeholder = { Text("CA$12.50 at Tim Hortons with Visa •••• 1234") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paste_payment_alert_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = alertInput.trim().isNotEmpty(),
                    onClick = {
                        onPastePaymentAlert(alertInput.trim())
                        showPasteAlertDialog = false
                    },
                    modifier = Modifier.testTag("confirm_paste_payment_alert_button")
                ) {
                    Text("Parse & prompt", color = if (alertInput.trim().isNotEmpty()) Emerald400 else Zinc500)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteAlertDialog = false }) {
                    Text("Cancel", color = Zinc400)
                }
            }
        )
    }
}

@Composable
private fun PaymentPromptPackageToggleRow(
    title: String,
    packageName: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTagName: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Zinc850)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = Zinc100,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = packageName,
                style = MaterialTheme.typography.labelSmall,
                color = Zinc400,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Zinc950,
                checkedTrackColor = Emerald400,
                uncheckedThumbColor = Zinc400,
                uncheckedTrackColor = Zinc800
            ),
            modifier = Modifier.testTag(testTagName)
        )
    }
}
