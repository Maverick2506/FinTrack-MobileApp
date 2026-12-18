package com.example.ui.components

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import com.example.data.model.NetWorthSnapshotPoint
import com.example.domain.FormatUtils
import com.example.domain.NetWorthSummary
import com.example.ui.theme.Emerald400
import com.example.ui.theme.EmeraldBorder
import com.example.ui.theme.EmeraldSurface
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.RoseSurface
import com.example.ui.theme.Sky400
import com.example.ui.theme.SkySurface
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc300
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc800
import com.example.ui.theme.Zinc850
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.max

@Composable
fun NetWorthHistoryTimelineCard(
    historyPoints: List<NetWorthSnapshotPoint>,
    savedDates: Set<String>,
    selectedDate: String?,
    onSelectDate: (String) -> Unit,
    onAddSnapshot: () -> Unit,
    onEditSnapshot: (NetWorthSnapshotPoint) -> Unit,
    onDeleteSnapshot: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sortedAsc = remember(historyPoints) { historyPoints.sortedBy { it.date } }
    val displayDesc = remember(sortedAsc) { sortedAsc.reversed() }
    val deltaByDate = remember(sortedAsc) {
        buildMap {
            for (i in 1 until sortedAsc.size) {
                put(sortedAsc[i].date, sortedAsc[i].netWorth - sortedAsc[i - 1].netWorth)
            }
        }
    }
    val maxMagnitude = remember(sortedAsc) {
        sortedAsc.maxOfOrNull { max(it.totalAssets, it.totalLiabilities) }?.coerceAtLeast(1.0) ?: 1.0
    }

    GlassPanel(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SNAPSHOT TIMELINE",
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc400
                )
                Text(
                    text = "Tap any entry to inspect on chart",
                    style = MaterialTheme.typography.bodySmall,
                    color = Zinc500
                )
            }
            SecondaryActionButton(
                text = "Add Point",
                icon = Icons.Outlined.Add,
                onClick = onAddSnapshot,
                contentColor = Emerald400,
                testTag = "networth_add_snapshot_button"
            )
        }

        Spacer(Modifier.height(10.dp))

        if (displayDesc.isEmpty()) {
            Text(
                text = "No snapshots recorded yet. Tap Add Point to log today or backdate past balances.",
                style = MaterialTheme.typography.bodySmall,
                color = Zinc500
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                displayDesc.forEach { pt ->
                    val isSelected = selectedDate == pt.date
                    val isSaved = pt.date in savedDates
                    val delta = deltaByDate[pt.date]
                    val assetsFrac = (pt.totalAssets / maxMagnitude).toFloat().coerceIn(0f, 1f)
                    val liabFrac = (pt.totalLiabilities / maxMagnitude).toFloat().coerceIn(0f, 1f)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) Zinc850 else Zinc900)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) EmeraldBorder else GlassBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectDate(pt.date) }
                            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
                            .testTag("networth_snapshot_row_${pt.date}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = FormatUtils.formatShortDate(pt.date),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Zinc100
                                    )
                                    if (!isSaved) {
                                        Text(
                                            text = "LIVE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Sky400,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(SkySurface)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                    if (delta != null) {
                                        val positive = delta >= 0.0
                                        Text(
                                            text = FormatUtils.formatSignedCurrency(delta, false),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (positive) Emerald400 else Rose400,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(if (positive) EmeraldSurface else RoseSurface)
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                MoneyText(
                                    text = "Net ${FormatUtils.formatCurrency(pt.netWorth, false)}",
                                    color = if (pt.netWorth >= 0.0) Zinc100 else Rose400,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            IconButton(
                                onClick = { onEditSnapshot(pt) },
                                modifier = Modifier.testTag("networth_edit_snapshot_${pt.date}")
                            ) {
                                Icon(
                                    Icons.Outlined.Edit,
                                    contentDescription = "Edit snapshot for ${pt.date}",
                                    tint = Zinc400,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (isSaved) {
                                IconButton(
                                    onClick = { onDeleteSnapshot(pt.date) },
                                    modifier = Modifier.testTag("networth_delete_snapshot_${pt.date}")
                                ) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete snapshot for ${pt.date}",
                                        tint = Zinc500,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        // Mini proportional Assets vs Liabilities comparison bars
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Assets",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Zinc500,
                                    modifier = Modifier.width(56.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Zinc800)
                                ) {
                                    if (assetsFrac > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(assetsFrac.coerceAtLeast(0.03f))
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Emerald400)
                                        )
                                    }
                                }
                                MoneyText(
                                    text = FormatUtils.formatCurrency(pt.totalAssets, false),
                                    color = Emerald400,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Debt",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Zinc500,
                                    modifier = Modifier.width(56.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Zinc800)
                                ) {
                                    if (liabFrac > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(liabFrac.coerceAtLeast(0.03f))
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Rose400)
                                        )
                                    }
                                }
                                MoneyText(
                                    text = FormatUtils.formatCurrency(pt.totalLiabilities, false),
                                    color = Rose400,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NetWorthSnapshotEditorDialog(
    existing: NetWorthSnapshotPoint?,
    currentSummary: NetWorthSummary,
    onDismiss: () -> Unit,
    onSave: (
        date: String,
        cashAndSavings: Double,
        investmentsValue: Double,
        totalLiabilities: Double
    ) -> Unit
) {
    val today = remember { FormatUtils.torontoToday() }
    var dateText by remember { mutableStateOf(existing?.date ?: today.toString()) }
    var cashText by remember {
        val initVal = existing?.cashAndSavings ?: (currentSummary.checkingBalance.coerceAtLeast(0.0) + currentSummary.savingsBalance)
        mutableStateOf("%.2f".format(initVal))
    }
    var investmentsText by remember {
        val initVal = existing?.investmentsValue ?: currentSummary.totalInvestments
        mutableStateOf("%.2f".format(initVal))
    }
    var liabilitiesText by remember {
        val initVal = existing?.totalLiabilities ?: currentSummary.totalLiabilities
        mutableStateOf("%.2f".format(initVal))
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val parsedDate = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
    val parsedCash = cashText.toDoubleOrNull()
    val parsedInvestments = investmentsText.toDoubleOrNull()
    val parsedLiabilities = liabilitiesText.toDoubleOrNull()

    val computedAssets = (parsedCash ?: 0.0).coerceAtLeast(0.0) + (parsedInvestments ?: 0.0).coerceAtLeast(0.0)
    val computedLiabilities = (parsedLiabilities ?: 0.0).coerceAtLeast(0.0)
    val computedNetWorth = computedAssets - computedLiabilities
    val canSave = parsedDate != null && parsedCash != null && parsedInvestments != null && parsedLiabilities != null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        title = {
            Text(
                text = if (existing == null) "Log Historical Snapshot" else "Edit Snapshot",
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
                if (existing == null) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            "Today" to today,
                            "1m ago" to today.minusMonths(1),
                            "3m ago" to today.minusMonths(3),
                            "6m ago" to today.minusMonths(6)
                        ).forEach { (label, d) ->
                            FilterChip(
                                selected = dateText == d.toString(),
                                onClick = { dateText = d.toString() },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Emerald400,
                                    selectedLabelColor = Zinc950,
                                    containerColor = Zinc800,
                                    labelColor = Zinc300
                                )
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = dateText,
                        onValueChange = { dateText = it },
                        label = { Text("Snapshot Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("snapshot_date_input")
                    )
                    IconButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.testTag("snapshot_date_picker_button")
                    ) {
                        Icon(
                            Icons.Outlined.CalendarMonth,
                            contentDescription = "Choose snapshot date",
                            tint = Emerald400
                        )
                    }
                }

                OutlinedTextField(
                    value = cashText,
                    onValueChange = { cashText = it },
                    label = { Text("Cash & Savings ($)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("snapshot_cash_input")
                )

                OutlinedTextField(
                    value = investmentsText,
                    onValueChange = { investmentsText = it },
                    label = { Text("Investments ($)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("snapshot_investments_input")
                )

                OutlinedTextField(
                    value = liabilitiesText,
                    onValueChange = { liabilitiesText = it },
                    label = { Text("Total Liabilities / Debts ($)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("snapshot_liabilities_input")
                )

                // Live Preview
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Zinc850)
                        .border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Total Assets", style = MaterialTheme.typography.labelSmall, color = Zinc400)
                        MoneyText(
                            text = FormatUtils.formatCurrency(computedAssets),
                            color = Emerald400,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Total Liabilities", style = MaterialTheme.typography.labelSmall, color = Zinc400)
                        MoneyText(
                            text = "-${FormatUtils.formatCurrency(computedLiabilities)}",
                            color = Rose400,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    HorizontalDivider(color = GlassBorder)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Net Worth",
                            style = MaterialTheme.typography.labelMedium,
                            color = Zinc100,
                            fontWeight = FontWeight.SemiBold
                        )
                        MoneyText(
                            text = FormatUtils.formatCurrency(computedNetWorth),
                            color = if (computedNetWorth >= 0.0) Sky400 else Rose400,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        dateText.trim(),
                        (parsedCash ?: 0.0).coerceAtLeast(0.0),
                        (parsedInvestments ?: 0.0).coerceAtLeast(0.0),
                        (parsedLiabilities ?: 0.0).coerceAtLeast(0.0)
                    )
                    onDismiss()
                },
                modifier = Modifier.testTag("snapshot_save_button")
            ) {
                Text("Save", color = if (canSave) Emerald400 else Zinc500)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Zinc400)
            }
        }
    )

    if (showDatePicker) {
        val initialMillis = (parsedDate ?: today)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            colors = DatePickerDefaults.colors(containerColor = Zinc900),
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            dateText = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toString()
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Select", color = Emerald400)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = Zinc400)
                }
            }
        ) {
            DatePicker(
                state = pickerState,
                colors = DatePickerDefaults.colors(containerColor = Zinc900)
            )
        }
    }
}
