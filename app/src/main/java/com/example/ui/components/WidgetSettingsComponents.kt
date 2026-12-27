package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.Debt
import com.example.data.model.SavingsGoal
import com.example.domain.FormatUtils
import com.example.domain.SettingsStatus
import com.example.domain.SettingsStatusSummary
import com.example.ui.theme.Emerald400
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
import com.example.widget.WidgetBillOption
import com.example.widget.WidgetOverviewPreferences
import com.example.widget.WidgetSelectionEngine

private enum class ActiveWidgetPicker {
    BILLS,
    DEBT,
    GOAL
}

@Composable
fun WidgetSettingsSection(
    hideAmounts: Boolean,
    onToggleHideAmounts: (Boolean) -> Unit,
    overviewPreferences: WidgetOverviewPreferences,
    billOptions: List<WidgetBillOption>,
    debtOptions: List<Debt>,
    goalOptions: List<SavingsGoal>,
    onUpdateOverviewPreferences: (WidgetOverviewPreferences) -> Unit,
    expanded: Boolean = false,
    onToggleExpanded: () -> Unit = {},
    status: SettingsStatusSummary = SettingsStatus.widget(hideAmounts)
) {
    var activePicker by remember { mutableStateOf<ActiveWidgetPicker?>(null) }

    val billsSummary = remember(overviewPreferences, billOptions) {
        WidgetSelectionEngine.billsSummaryLabel(overviewPreferences, billOptions)
    }
    val debtSummary = remember(overviewPreferences, debtOptions) {
        WidgetSelectionEngine.debtSummaryLabel(overviewPreferences, debtOptions)
    }
    val goalSummary = remember(overviewPreferences, goalOptions) {
        WidgetSelectionEngine.goalSummaryLabel(overviewPreferences, goalOptions)
    }

    SettingsGroup(
        title = stringResource(R.string.settings_widget_section_title),
        status = status.text,
        isWarning = status.isWarning,
        expanded = expanded,
        onToggleExpanded = onToggleExpanded,
        contentPadding = PaddingValues(0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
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

            HorizontalDivider(color = GlassBorder)

            WidgetCompactChoiceRow(
                label = stringResource(R.string.settings_widget_bills_row),
                value = billsSummary,
                onClick = { activePicker = ActiveWidgetPicker.BILLS },
                testTag = "settings_widget_bills_row"
            )

            HorizontalDivider(color = GlassBorder)

            WidgetCompactChoiceRow(
                label = stringResource(R.string.settings_widget_debt_row),
                value = debtSummary,
                onClick = { activePicker = ActiveWidgetPicker.DEBT },
                testTag = "settings_widget_debt_row"
            )

            HorizontalDivider(color = GlassBorder)

            WidgetCompactChoiceRow(
                label = stringResource(R.string.settings_widget_goal_row),
                value = goalSummary,
                onClick = { activePicker = ActiveWidgetPicker.GOAL },
                testTag = "settings_widget_goal_row"
            )
        }
    }

    when (activePicker) {
        ActiveWidgetPicker.BILLS -> {
            WidgetBillsPickerDialog(
                selectedKeys = overviewPreferences.normalized().pickedBillKeys,
                options = billOptions,
                onDismiss = { activePicker = null },
                onConfirm = { newKeys ->
                    onUpdateOverviewPreferences(
                        overviewPreferences.copy(pickedBillKeys = newKeys).normalized()
                    )
                    activePicker = null
                }
            )
        }
        ActiveWidgetPicker.DEBT -> {
            WidgetDebtPickerDialog(
                selectedDebtId = overviewPreferences.normalized().pickedDebtId,
                options = debtOptions,
                onDismiss = { activePicker = null },
                onSelect = { newId ->
                    onUpdateOverviewPreferences(
                        overviewPreferences.copy(pickedDebtId = newId).normalized()
                    )
                    activePicker = null
                }
            )
        }
        ActiveWidgetPicker.GOAL -> {
            WidgetGoalPickerDialog(
                selectedGoalId = overviewPreferences.normalized().pickedGoalId,
                options = goalOptions,
                onDismiss = { activePicker = null },
                onSelect = { newId ->
                    onUpdateOverviewPreferences(
                        overviewPreferences.copy(pickedGoalId = newId).normalized()
                    )
                    activePicker = null
                }
            )
        }
        null -> Unit
    }
}

@Composable
private fun WidgetCompactChoiceRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = Zinc100,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = Zinc400,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 140.dp)
        )
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = Zinc500,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun WidgetPickerDialogShell(
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    onDismiss: () -> Unit,
    footer: @Composable () -> Unit,
    content: @Composable (Modifier) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxDialogHeight = (maxHeight * 0.60f).coerceAtLeast(240.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .heightIn(max = maxDialogHeight)
                    .border(1.dp, GlassBorder, RoundedCornerShape(18.dp)),
                color = Zinc900,
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Zinc100
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Zinc400
                                )
                            }
                        }
                        if (!badgeText.isNullOrBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(EmeraldSurface)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Emerald400,
                                    modifier = Modifier.testTag("widget_picker_count_badge")
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = GlassBorder)

                    content(Modifier.weight(1f, fill = false))

                    HorizontalDivider(color = GlassBorder)

                    footer()
                }
            }
        }
    }
}

@Composable
private fun WidgetBillsPickerDialog(
    selectedKeys: List<String>,
    options: List<WidgetBillOption>,
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    var draftKeys by remember(selectedKeys) { mutableStateOf(selectedKeys.take(WidgetSelectionEngine.MAX_BILLS)) }
    val countLabel = if (draftKeys.isEmpty()) {
        stringResource(R.string.settings_widget_automatic)
    } else {
        stringResource(R.string.settings_widget_bills_selected_count, draftKeys.size, WidgetSelectionEngine.MAX_BILLS)
    }

    WidgetPickerDialogShell(
        title = stringResource(R.string.settings_widget_bills_row),
        subtitle = stringResource(R.string.settings_widget_bills_picker_subtitle),
        badgeText = countLabel,
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("widget_bills_picker_cancel_button")
                ) {
                    Text("Cancel", color = Zinc400)
                }
                Spacer(Modifier.width(4.dp))
                TextButton(
                    onClick = { onConfirm(draftKeys) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("widget_bills_picker_save_button")
                ) {
                    Text("Done", color = Emerald400, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    ) { listModifier ->
        LazyColumn(modifier = listModifier.fillMaxWidth()) {
            item(key = "__automatic__") {
                val isAuto = draftKeys.isEmpty()
                WidgetPickerSingleSelectRow(
                    title = stringResource(R.string.settings_widget_automatic),
                    subtitle = stringResource(R.string.settings_widget_bills_auto_subtitle),
                    selected = isAuto,
                    onClick = { draftKeys = emptyList() },
                    testTag = "widget_bills_option_automatic"
                )
            }

            if (options.isEmpty()) {
                item(key = "__empty__") {
                    Text(
                        text = stringResource(R.string.settings_widget_no_upcoming_bills),
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc500,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                    )
                }
            } else {
                items(options, key = { it.key }) { option ->
                    val isChecked = option.key in draftKeys
                    val isDisabled = !isChecked && draftKeys.size >= WidgetSelectionEngine.MAX_BILLS
                    val detailParts = buildList {
                        option.nextDate?.let { add(FormatUtils.formatShortDate(it)) }
                            ?: add("No upcoming due date")
                        option.amount?.let { add(FormatUtils.formatCurrency(it)) }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .alpha(if (isDisabled) 0.45f else 1f)
                            .clickable(enabled = !isDisabled) {
                                draftKeys = if (isChecked) {
                                    draftKeys.filterNot { it == option.key }
                                } else {
                                    (draftKeys + option.key).take(WidgetSelectionEngine.MAX_BILLS)
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 10.dp)
                            .testTag("widget_bill_option_${option.key}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (isChecked) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                            contentDescription = if (isChecked) "Selected" else "Not selected",
                            tint = if (isChecked) Emerald400 else Zinc400,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Normal,
                                color = Zinc100,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = detailParts.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = Zinc400,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetDebtPickerDialog(
    selectedDebtId: String?,
    options: List<Debt>,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit
) {
    WidgetPickerDialogShell(
        title = stringResource(R.string.settings_widget_debt_row),
        subtitle = stringResource(R.string.settings_widget_debt_picker_subtitle),
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("widget_debt_picker_cancel_button")
                ) {
                    Text("Cancel", color = Zinc400)
                }
            }
        }
    ) { listModifier ->
        LazyColumn(modifier = listModifier.fillMaxWidth()) {
            item(key = "__automatic__") {
                WidgetPickerSingleSelectRow(
                    title = stringResource(R.string.settings_widget_automatic),
                    subtitle = stringResource(R.string.settings_widget_debt_auto_subtitle),
                    selected = selectedDebtId == null,
                    onClick = { onSelect(null) },
                    testTag = "widget_debt_option_automatic"
                )
            }

            if (options.isEmpty()) {
                item(key = "__empty__") {
                    Text(
                        text = stringResource(R.string.settings_widget_no_active_debts),
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc500,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                    )
                }
            } else {
                items(options, key = { it.id }) { debt ->
                    WidgetPickerSingleSelectRow(
                        title = debt.name,
                        subtitle = "${FormatUtils.formatCurrency(debt.totalRemaining)} left",
                        selected = selectedDebtId == debt.id,
                        onClick = { onSelect(debt.id) },
                        monoSubtitle = true,
                        testTag = "widget_debt_option_${debt.id}"
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetGoalPickerDialog(
    selectedGoalId: String?,
    options: List<SavingsGoal>,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit
) {
    WidgetPickerDialogShell(
        title = stringResource(R.string.settings_widget_goal_row),
        subtitle = stringResource(R.string.settings_widget_goal_picker_subtitle),
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("widget_goal_picker_cancel_button")
                ) {
                    Text("Cancel", color = Zinc400)
                }
            }
        }
    ) { listModifier ->
        LazyColumn(modifier = listModifier.fillMaxWidth()) {
            item(key = "__automatic__") {
                WidgetPickerSingleSelectRow(
                    title = stringResource(R.string.settings_widget_automatic),
                    subtitle = stringResource(R.string.settings_widget_goal_auto_subtitle),
                    selected = selectedGoalId == null,
                    onClick = { onSelect(null) },
                    testTag = "widget_goal_option_automatic"
                )
            }

            if (options.isEmpty()) {
                item(key = "__empty__") {
                    Text(
                        text = stringResource(R.string.settings_widget_no_active_goals),
                        style = MaterialTheme.typography.bodySmall,
                        color = Zinc500,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                    )
                }
            } else {
                items(options, key = { it.id }) { goal ->
                    val amountSummary = WidgetSelectionEngine.formatGoalProgressAmount(
                        currentAmount = goal.currentAmount,
                        targetAmount = goal.effectiveTargetAmount
                    )
                    WidgetPickerSingleSelectRow(
                        title = goal.name,
                        subtitle = amountSummary,
                        selected = selectedGoalId == goal.id,
                        onClick = { onSelect(goal.id) },
                        monoSubtitle = true,
                        testTag = "widget_goal_option_${goal.id}"
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetPickerSingleSelectRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    monoSubtitle: Boolean = false,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .background(if (selected) Zinc850 else Zinc900)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) Emerald400 else Zinc100,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = if (monoSubtitle) {
                    MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
                } else {
                    MaterialTheme.typography.bodySmall
                },
                color = if (selected) Zinc300 else Zinc400,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = "Selected",
                tint = Emerald400,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
