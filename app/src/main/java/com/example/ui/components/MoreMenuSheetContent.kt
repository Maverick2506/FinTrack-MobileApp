package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ObservedAppRecord
import com.example.data.model.AppThemePreset
import com.example.data.remote.AiUsageStatus
import com.example.domain.FormatUtils
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderStrong
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.Rose400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.BackendConnectionState
import com.example.ui.viewmodel.BiometricLockState

data class MoreTileEntry(
    val route: Any,
    val label: String,
    val icon: ImageVector,
    val accent: Color = Zinc300,
    val badgeCount: Int = 0,
    val testTagKey: String = label.lowercase().replace(" ", "_"),
    val explicitTestTag: String? = null
)

private enum class MoreSheetTab(val label: String) {
    MENU("Menu"),
    SETTINGS("Settings")
}

@Composable
fun MoreMenuSheetContent(
    primaryTiles: List<MoreTileEntry>,
    utilityTiles: List<MoreTileEntry>,
    selectedTheme: AppThemePreset,
    initialTabSettings: Boolean = false,
    biometricLockState: BiometricLockState,
    connectionState: BackendConnectionState,
    forecastBuffer: Double = 200.0,
    forecastEstimateIncome: Boolean = true,
    debtInterestEnabled: Boolean = true,
    aiUsage: AiUsageStatus? = null,
    payTitle: String? = null,
    payIncomeNames: List<Pair<String, String>> = emptyList(),
    onUpdateForecastBuffer: (Double) -> Unit = {},
    onToggleForecastEstimateIncome: (Boolean) -> Unit = {},
    onToggleDebtInterest: (Boolean) -> Unit = {},
    onSelectPayTitle: (String?) -> Unit = {},
    onSaveAiDailyCap: (Int) -> Unit = {},
    onSelectTheme: (AppThemePreset) -> Unit,
    onNavigate: (Any) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onSelectRelockTimeout: (Int) -> Unit,
    onLockNow: () -> Unit,
    onOpenDeviceSecuritySettings: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onSignOutAllDevices: () -> Unit,
    onOpenBackendLogin: () -> Unit,
    paymentPromptsEnabled: Boolean = false,
    notificationAccessEnabled: Boolean = false,
    hasNotificationPermission: Boolean = true,
    paymentPromptPackages: Set<String> = emptySet(),
    observedPaymentPromptApps: List<ObservedAppRecord> = emptyList(),
    pendingPaymentPromptCount: Int = 0,
    onTogglePaymentPrompts: (Boolean) -> Unit = {},
    onOpenNotificationAccessSettings: () -> Unit = {},
    onOpenAppInfoSettings: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    onTogglePaymentPromptPackage: (String, Boolean) -> Unit = { _, _ -> },
    onAddPaymentPromptPackage: (String) -> Unit = {},
    onClearDisabledObservedPaymentPromptApps: () -> Unit = {},
    onSendTestPaymentPrompt: () -> Unit = {},
    onPastePaymentAlert: (String) -> Unit = {},
    widgetHideAmounts: Boolean = false,
    onToggleWidgetHideAmounts: (Boolean) -> Unit = {}
) {
    var activeTab by remember(initialTabSettings) {
        mutableStateOf(if (initialTabSettings) MoreSheetTab.SETTINGS else MoreSheetTab.MENU)
    }
    var showBufferDialog by remember { mutableStateOf(false) }
    val isConnected = connectionState.authMode == AuthMode.CONNECTED

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Clean capsule 2-tab pill switcher (Menu vs Settings)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(999.dp))
                .background(Zinc850)
                .border(0.75.dp, GlassBorder, RoundedCornerShape(999.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MoreSheetTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) Zinc100 else Color.Transparent)
                        .clickable { activeTab = tab }
                        .testTag("more_sheet_tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Zinc950 else Zinc400
                        )
                        if (tab == MoreSheetTab.SETTINGS) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isConnected) Emerald400 else Zinc500)
                            )
                        }
                    }
                }
            }
        }

        AnimatedContent(
            targetState = activeTab,
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
            label = "more_sheet_tab_content"
        ) { tab ->
            if (tab == MoreSheetTab.MENU) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Plan & track",
                        style = MaterialTheme.typography.titleSmall,
                        color = Zinc400,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    TwoColumnTileGrid(
                        tiles = primaryTiles,
                        onTileClick = onNavigate
                    )

                    Text(
                        text = "Tools",
                        style = MaterialTheme.typography.titleSmall,
                        color = Zinc400,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                    )
                    TwoColumnTileGrid(
                        tiles = utilityTiles,
                        onTileClick = onNavigate
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    ThemePickerSection(
                        selectedTheme = selectedTheme,
                        onSelectTheme = onSelectTheme
                    )

                    AppSecuritySection(
                        lockState = biometricLockState,
                        onToggleBiometricLock = onToggleBiometricLock,
                        onSelectRelockTimeout = onSelectRelockTimeout,
                        onLockNow = onLockNow,
                        onOpenDeviceSecuritySettings = onOpenDeviceSecuritySettings
                    )

                    WidgetPrivacySettingsSection(
                        hideAmounts = widgetHideAmounts,
                        onToggleHideAmounts = onToggleWidgetHideAmounts
                    )

                    PaymentPromptsSettingsSection(
                        enabled = paymentPromptsEnabled,
                        notificationAccessEnabled = notificationAccessEnabled,
                        hasNotificationPermission = hasNotificationPermission,
                        enabledPackages = paymentPromptPackages,
                        observedApps = observedPaymentPromptApps,
                        pendingCount = pendingPaymentPromptCount,
                        onToggleEnabled = onTogglePaymentPrompts,
                        onOpenNotificationAccessSettings = onOpenNotificationAccessSettings,
                        onOpenAppInfoSettings = onOpenAppInfoSettings,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onTogglePackageEnabled = onTogglePaymentPromptPackage,
                        onAddPackage = onAddPaymentPromptPackage,
                        onClearDisabledObservedApps = onClearDisabledObservedPaymentPromptApps,
                        onSendTestPrompt = onSendTestPaymentPrompt,
                        onPastePaymentAlert = onPastePaymentAlert
                    )

                    if (isConnected) {
                        Text(
                            text = "Forecast & account",
                            style = MaterialTheme.typography.titleSmall,
                            color = Zinc400,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        ServerParitySettingsPanel(
                            forecastBuffer = forecastBuffer,
                            forecastEstimateIncome = forecastEstimateIncome,
                            debtInterestEnabled = debtInterestEnabled,
                            aiUsage = aiUsage,
                            payTitle = payTitle,
                            payIncomeNames = payIncomeNames,
                            onEditForecastBuffer = { showBufferDialog = true },
                            onToggleForecastEstimateIncome = onToggleForecastEstimateIncome,
                            onToggleDebtInterest = onToggleDebtInterest,
                            onSelectPayTitle = onSelectPayTitle,
                            onSaveAiDailyCap = onSaveAiDailyCap
                        )
                    }

                    Text(
                        text = "Backend sync",
                        style = MaterialTheme.typography.titleSmall,
                        color = Zinc400,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    BackendConnectionPanel(
                        connectionState = connectionState,
                        onSyncNow = onSyncNow,
                        onSignOut = onSignOut,
                        onSignOutAllDevices = onSignOutAllDevices,
                        onOpenBackendLogin = onOpenBackendLogin
                    )
                }
            }
        }
    }

    if (showBufferDialog) {
        AmountActionDialog(
            title = "Forecast Safety Buffer",
            subtitle = "Minimum checking cushion subtracted from Safe to Spend on server and phone.",
            confirmLabel = "Save Buffer",
            initialAmount = "%.2f".format(forecastBuffer),
            allowZero = true,
            onDismiss = { showBufferDialog = false },
            onConfirm = { newBuffer ->
                onUpdateForecastBuffer(newBuffer)
            }
        )
    }
}

@Composable
private fun WidgetPrivacySettingsSection(
    hideAmounts: Boolean,
    onToggleHideAmounts: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Home screen widgets",
            style = MaterialTheme.typography.titleSmall,
            color = Zinc400,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, GlassBorder, RoundedCornerShape(14.dp)),
            color = Zinc900,
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_widget_hide_amounts_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = Zinc100
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_widget_hide_amounts_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc400
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = hideAmounts,
                    onCheckedChange = onToggleHideAmounts,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Zinc950,
                        checkedTrackColor = Emerald400,
                        uncheckedThumbColor = Zinc400,
                        uncheckedTrackColor = Zinc800
                    ),
                    modifier = Modifier.testTag("settings_widget_hide_amounts_switch")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerParitySettingsPanel(
    forecastBuffer: Double,
    forecastEstimateIncome: Boolean,
    debtInterestEnabled: Boolean,
    aiUsage: AiUsageStatus?,
    payTitle: String?,
    payIncomeNames: List<Pair<String, String>>,
    onEditForecastBuffer: () -> Unit,
    onToggleForecastEstimateIncome: (Boolean) -> Unit,
    onToggleDebtInterest: (Boolean) -> Unit,
    onSelectPayTitle: (String?) -> Unit,
    onSaveAiDailyCap: (Int) -> Unit
) {
    var aiCapText by remember { mutableStateOf(aiUsage?.limit?.toString().orEmpty()) }
    LaunchedEffect(aiUsage?.limit) {
        aiUsage?.limit?.let { aiCapText = it.toString() }
    }
    val parsedCap = aiCapText.trim().toIntOrNull()
    val canSaveCap = parsedCap != null && parsedCap >= 0
    val payTitleOptions = remember(payTitle, payIncomeNames) {
        val map = LinkedHashMap<String, Pair<String, String>>()
        payIncomeNames.forEach { (value, label) ->
            val trimmedValue = value.trim()
            if (trimmedValue.isNotEmpty()) {
                val trimmedLabel = label.trim().ifEmpty { trimmedValue }
                map.putIfAbsent(trimmedValue.lowercase(), trimmedValue to trimmedLabel)
            }
        }
        val current = payTitle?.trim()?.takeIf { it.isNotEmpty() }
        if (current != null) {
            map.putIfAbsent(current.lowercase(), current to current)
        }
        map.values.toList()
    }
    val selectedPayLabel = remember(payTitle, payTitleOptions) {
        val current = payTitle?.trim()?.takeIf { it.isNotEmpty() } ?: return@remember null
        payTitleOptions.firstOrNull { (value, _) -> value.equals(current, ignoreCase = true) }?.second ?: current
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, GlassBorder, RoundedCornerShape(14.dp)),
        color = Zinc900,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Forecast buffer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Forecast buffer",
                        style = MaterialTheme.typography.titleSmall,
                        color = Zinc100
                    )
                    Text(
                        text = "Current cushion: ${FormatUtils.formatCurrency(forecastBuffer)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                        color = Emerald400
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onEditForecastBuffer() }
                        .testTag("settings_forecast_buffer_button"),
                    color = Zinc850,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit forecast buffer",
                            tint = Emerald400,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Edit",
                            style = MaterialTheme.typography.labelLarge,
                            color = Zinc100
                        )
                    }
                }
            }

            HorizontalDivider(color = GlassBorder)

            // Estimate my income in the forecast switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Estimate my income in the forecast",
                        style = MaterialTheme.typography.titleSmall,
                        color = Zinc100
                    )
                    Text(
                        text = "Project upcoming paycheques automatically in Safe to Spend.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc400
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = forecastEstimateIncome,
                    onCheckedChange = onToggleForecastEstimateIncome,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Zinc950,
                        checkedTrackColor = Emerald400,
                        uncheckedThumbColor = Zinc400,
                        uncheckedTrackColor = Zinc800
                    ),
                    modifier = Modifier.testTag("settings_estimate_income_switch")
                )
            }

            HorizontalDivider(color = GlassBorder)

            // Debt interest tracking switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Debt interest tracking",
                        style = MaterialTheme.typography.titleSmall,
                        color = Zinc100
                    )
                    Text(
                        text = "Include monthly APR interest accrual on active debts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc400
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = debtInterestEnabled,
                    onCheckedChange = onToggleDebtInterest,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Zinc950,
                        checkedTrackColor = Emerald400,
                        uncheckedThumbColor = Zinc400,
                        uncheckedTrackColor = Zinc800
                    ),
                    modifier = Modifier.testTag("settings_debt_interest_switch")
                )
            }

            HorizontalDivider(color = GlassBorder)

            // AI usage today (read-only)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_ai_usage_row"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = Emerald400,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = "AI usage today",
                            style = MaterialTheme.typography.titleSmall,
                            color = Zinc100
                        )
                        aiUsage?.resetAt?.let { reset ->
                            Text(
                                text = "Resets $reset",
                                style = MaterialTheme.typography.labelSmall,
                                color = Zinc500
                            )
                        }
                    }
                }
                Text(
                    text = aiUsage?.formattedShort() ?: "Synced on demand",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                    color = if (aiUsage != null) Emerald400 else Zinc400
                )
            }

            HorizontalDivider(color = GlassBorder)

            // Part 4: Which income is your pay
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_pay_title_section"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Which income is your pay",
                    style = MaterialTheme.typography.titleSmall,
                    color = Zinc100
                )
                Text(
                    text = if (selectedPayLabel.isNullOrBlank()) {
                        "Currently: Detect automatically"
                    } else {
                        "Currently: $selectedPayLabel"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc400
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = payTitle.isNullOrBlank(),
                        onClick = { onSelectPayTitle(null) },
                        label = { Text("Detect automatically", style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Emerald400,
                            selectedLabelColor = Zinc950,
                            containerColor = Zinc850,
                            labelColor = Zinc300
                        ),
                        modifier = Modifier.testTag("settings_pay_title_auto_chip")
                    )
                    payTitleOptions.forEach { (value, label) ->
                        FilterChip(
                            selected = payTitle.equals(value, ignoreCase = true),
                            onClick = { onSelectPayTitle(value) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Emerald400,
                                selectedLabelColor = Zinc950,
                                containerColor = Zinc850,
                                labelColor = Zinc300
                            )
                        )
                    }
                }
            }

            HorizontalDivider(color = GlassBorder)

            // Part 4: Daily AI limit
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_ai_daily_cap_section"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Daily AI limit",
                    style = MaterialTheme.typography.titleSmall,
                    color = Zinc100
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = aiCapText,
                        onValueChange = { raw ->
                            aiCapText = raw.filter { it.isDigit() }
                        },
                        label = { Text("Calls per day") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_ai_daily_cap_input")
                    )
                    Surface(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(enabled = canSaveCap) {
                                parsedCap?.let { onSaveAiDailyCap(it) }
                            }
                            .testTag("settings_ai_daily_cap_save_button"),
                        color = if (canSaveCap) EmeraldSurface else Zinc850,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (canSaveCap) Emerald400 else Zinc500,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TwoColumnTileGrid(
    tiles: List<MoreTileEntry>,
    onTileClick: (Any) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { rowTiles ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowTiles.forEach { tile ->
                    MoreMenuTile(
                        tile = tile,
                        onClick = { onTileClick(tile.route) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (rowTiles.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MoreMenuTile(
    tile: MoreTileEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(60.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(0.75.dp, GlassBorder, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .testTag(tile.explicitTestTag ?: "more_menu_${tile.testTagKey}"),
        color = Zinc900,
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Zinc850),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = tile.icon,
                    contentDescription = null,
                    tint = tile.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = tile.label,
                style = MaterialTheme.typography.titleSmall,
                color = Zinc100,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (tile.badgeCount > 0) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "${tile.badgeCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Emerald400,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(EmeraldSurface)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun BackendConnectionPanel(
    connectionState: BackendConnectionState,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onSignOutAllDevices: () -> Unit,
    onOpenBackendLogin: () -> Unit
) {
    val isConnected = connectionState.authMode == AuthMode.CONNECTED
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, GlassBorder, RoundedCornerShape(14.dp)),
        color = Zinc900,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isConnected) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                    contentDescription = null,
                    tint = if (isConnected) Emerald400 else Zinc400,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isConnected) "Connected to FinTrack Backend" else "Offline (Local Device Only)",
                        style = MaterialTheme.typography.titleSmall,
                        color = Zinc100
                    )
                    Text(
                        text = connectionState.baseUrl.removeSuffix("/"),
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc400,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isConnected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSyncNow() }
                            .testTag("more_sync_now_button"),
                        color = EmeraldSurface,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 13.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Sync, contentDescription = null, tint = Emerald400, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Now", style = MaterialTheme.typography.labelLarge, color = Emerald400)
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onSignOut() }
                            .testTag("more_sign_out_button"),
                        color = Zinc850,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 13.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = Zinc300, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out", style = MaterialTheme.typography.labelLarge, color = Zinc300)
                        }
                    }
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onSignOutAllDevices() }
                        .testTag("more_sign_out_all_button"),
                    color = Zinc950,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "Sign Out All Devices",
                        style = MaterialTheme.typography.labelMedium,
                        color = Rose400,
                        modifier = Modifier.padding(vertical = 14.dp, horizontal = 14.dp)
                    )
                }
            } else {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onOpenBackendLogin() }
                        .testTag("more_connect_backend_button"),
                    color = EmeraldSurface,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.CloudDone, contentDescription = null, tint = Emerald400, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign In to FinTrack Backend", style = MaterialTheme.typography.labelLarge, color = Emerald400)
                    }
                }
            }
        }
    }
}
