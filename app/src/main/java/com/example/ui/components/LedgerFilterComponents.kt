package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.unit.dp
import com.example.domain.FormatUtils
import com.example.ui.theme.Amber300
import com.example.ui.theme.AmberSurface
import com.example.ui.theme.Emerald400
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.Rose400
import com.example.ui.theme.Sky300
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

enum class LedgerDatePreset(val label: String) {
    ALL("All Time"),
    THIS_MONTH("This Month"),
    LAST_30("30d"),
    LAST_90("90d"),
    CUSTOM("Custom")
}

data class ResolvedDateRange(
    val startDate: String?,
    val endDate: String?,
    val chipLabel: String
)

fun resolveLedgerDateRange(
    preset: LedgerDatePreset,
    customStart: String,
    customEnd: String,
    today: LocalDate = FormatUtils.torontoToday()
): ResolvedDateRange {
    return when (preset) {
        LedgerDatePreset.ALL -> ResolvedDateRange(null, null, "All Time")
        LedgerDatePreset.THIS_MONTH -> {
            val start = today.withDayOfMonth(1).toString()
            val end = today.withDayOfMonth(today.lengthOfMonth()).toString()
            ResolvedDateRange(start, end, "This Month")
        }
        LedgerDatePreset.LAST_30 -> {
            val start = today.minusDays(29).toString()
            val end = today.toString()
            ResolvedDateRange(start, end, "30d")
        }
        LedgerDatePreset.LAST_90 -> {
            val start = today.minusDays(89).toString()
            val end = today.toString()
            ResolvedDateRange(start, end, "90d")
        }
        LedgerDatePreset.CUSTOM -> {
            val validStart = customStart.trim().takeIf { parseIsoDateOrNull(it) != null }
            val validEnd = customEnd.trim().takeIf { parseIsoDateOrNull(it) != null }
            val label = when {
                validStart != null && validEnd != null ->
                    "${FormatUtils.formatShortDate(validStart)} – ${FormatUtils.formatShortDate(validEnd)}"
                validStart != null -> "From ${FormatUtils.formatShortDate(validStart)}"
                validEnd != null -> "Until ${FormatUtils.formatShortDate(validEnd)}"
                else -> "Custom"
            }
            ResolvedDateRange(validStart, validEnd, label)
        }
    }
}

fun formatLedgerTotalsCaption(
    preset: LedgerDatePreset,
    resolvedRange: ResolvedDateRange,
    hasNonDateFilter: Boolean
): String {
    val dateLabel = when (preset) {
        LedgerDatePreset.ALL -> "All time"
        LedgerDatePreset.THIS_MONTH -> "This Month"
        LedgerDatePreset.LAST_30 -> "Last 30 days"
        LedgerDatePreset.LAST_90 -> "Last 90 days"
        LedgerDatePreset.CUSTOM -> resolvedRange.chipLabel
    }
    return buildString {
        append(dateLabel)
        append(" · paid only")
        if (hasNonDateFilter) {
            append(" · filtered")
        }
    }
}

private fun parseIsoDateOrNull(raw: String): LocalDate? =
    runCatching { LocalDate.parse(raw.trim()) }.getOrNull()

@Composable
fun LedgerAdvancedFilterBar(
    datePreset: LedgerDatePreset,
    resolvedDateRange: ResolvedDateRange,
    onSelectDatePreset: (LedgerDatePreset) -> Unit,
    onOpenCustomDateRange: () -> Unit,
    hasNotesOnly: Boolean,
    notesCount: Int,
    onToggleHasNotes: () -> Unit,
    availableTags: List<Pair<String, Int>>,
    selectedTags: Set<String>,
    onToggleTag: (String) -> Unit,
    activeFilterCount: Int,
    filteredCount: Int,
    totalCount: Int,
    onClearAllFilters: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Row 1: Date Range Presets + Custom Picker
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LedgerDatePreset.entries.forEach { preset ->
                val isSelected = datePreset == preset
                val chipText = if (preset == LedgerDatePreset.CUSTOM && isSelected) {
                    resolvedDateRange.chipLabel
                } else {
                    preset.label
                }
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (preset == LedgerDatePreset.CUSTOM) {
                            onOpenCustomDateRange()
                        } else {
                            onSelectDatePreset(preset)
                        }
                    },
                    leadingIcon = if (preset == LedgerDatePreset.CUSTOM) {
                        {
                            Icon(
                                Icons.Outlined.DateRange,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    } else null,
                    label = { Text(chipText, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Sky400,
                        selectedLabelColor = Zinc950,
                        selectedLeadingIconColor = Zinc950,
                        containerColor = Zinc850,
                        labelColor = Zinc400,
                        iconColor = Zinc400
                    ),
                    modifier = Modifier.testTag("ledger_date_${preset.name.lowercase()}")
                )
            }
        }

        // Row 2: Notes Filter + Dynamic #Tag Ribbon
        if (notesCount > 0 || availableTags.isNotEmpty() || hasNotesOnly || selectedTags.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = hasNotesOnly,
                    onClick = onToggleHasNotes,
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.StickyNote2,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    label = {
                        Text(
                            text = if (notesCount > 0) "Notes ($notesCount)" else "Has Notes",
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Amber300,
                        selectedLabelColor = Zinc950,
                        selectedLeadingIconColor = Zinc950,
                        containerColor = Zinc850,
                        labelColor = Zinc400,
                        iconColor = Amber300
                    ),
                    modifier = Modifier.testTag("ledger_filter_has_notes")
                )

                availableTags.forEach { (tag, count) ->
                    val isTagSelected = tag in selectedTags
                    FilterChip(
                        selected = isTagSelected,
                        onClick = { onToggleTag(tag) },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Tag,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "$tag · $count",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Sky300,
                            selectedLabelColor = Zinc950,
                            selectedLeadingIconColor = Zinc950,
                            containerColor = SkySurface,
                            labelColor = Sky300,
                            iconColor = Sky300
                        ),
                        modifier = Modifier.testTag("ledger_tag_chip_${tag.lowercase()}")
                    )
                }
            }
        }

        // Active filter status strip
        if (activeFilterCount > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Zinc850)
                    .border(1.dp, GlassBorder, RoundedCornerShape(10.dp))
                    .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Showing $filteredCount of $totalCount · $activeFilterCount active filter${if (activeFilterCount == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Zinc300,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onClearAllFilters,
                    modifier = Modifier.testTag("ledger_clear_filters_button")
                ) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = null,
                        tint = Emerald400,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Clear", style = MaterialTheme.typography.labelMedium, color = Emerald400)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomDateRangeDialog(
    initialStart: String,
    initialEnd: String,
    onDismiss: () -> Unit,
    onApply: (startDate: String, endDate: String) -> Unit
) {
    val today = remember { FormatUtils.torontoToday() }
    var startText by remember {
        mutableStateOf(initialStart.ifBlank { today.minusDays(29).toString() })
    }
    var endText by remember {
        mutableStateOf(initialEnd.ifBlank { today.toString() })
    }
    var pickingField by remember { mutableStateOf<String?>(null) }

    val parsedStart = parseIsoDateOrNull(startText)
    val parsedEnd = parseIsoDateOrNull(endText)
    val isOrderValid = parsedStart != null && parsedEnd != null && !parsedStart.isAfter(parsedEnd)
    val errorText = when {
        parsedStart == null -> "Enter start date as YYYY-MM-DD"
        parsedEnd == null -> "Enter end date as YYYY-MM-DD"
        parsedStart.isAfter(parsedEnd) -> "Start date must be on or before end date"
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Zinc900,
        titleContentColor = Zinc100,
        title = { Text("Custom Date Range", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Quick presets",
                    style = MaterialTheme.typography.labelMedium,
                    color = Zinc400
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "Last 7d" to (today.minusDays(6) to today),
                        "Last 14d" to (today.minusDays(13) to today),
                        "Last Month" to (
                            today.minusMonths(1).withDayOfMonth(1) to
                                today.minusMonths(1).withDayOfMonth(today.minusMonths(1).lengthOfMonth())
                            ),
                        "Year to Date" to (today.withDayOfYear(1) to today)
                    ).forEach { (label, pair) ->
                        FilterChip(
                            selected = startText == pair.first.toString() && endText == pair.second.toString(),
                            onClick = {
                                startText = pair.first.toString()
                                endText = pair.second.toString()
                            },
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

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = startText,
                        onValueChange = { startText = it },
                        label = { Text("Start Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_range_start_input")
                    )
                    IconButton(
                        onClick = { pickingField = "start" },
                        modifier = Modifier.testTag("custom_range_start_picker")
                    ) {
                        Icon(
                            Icons.Outlined.CalendarMonth,
                            contentDescription = "Pick start date from calendar",
                            tint = Emerald400
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = endText,
                        onValueChange = { endText = it },
                        label = { Text("End Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_range_end_input")
                    )
                    IconButton(
                        onClick = { pickingField = "end" },
                        modifier = Modifier.testTag("custom_range_end_picker")
                    ) {
                        Icon(
                            Icons.Outlined.CalendarMonth,
                            contentDescription = "Pick end date from calendar",
                            tint = Emerald400
                        )
                    }
                }

                if (errorText != null) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Rose400
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = isOrderValid,
                onClick = {
                    onApply(startText.trim(), endText.trim())
                    onDismiss()
                },
                modifier = Modifier.testTag("custom_range_apply_button")
            ) {
                Text("Apply", color = if (isOrderValid) Emerald400 else Zinc500)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Zinc400)
            }
        }
    )

    if (pickingField != null) {
        val currentTarget = if (pickingField == "start") parsedStart else parsedEnd
        val initialMillis = (currentTarget ?: today)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { pickingField = null },
            colors = DatePickerDefaults.colors(containerColor = Zinc900),
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toString()
                            if (pickingField == "start") startText = picked else endText = picked
                        }
                        pickingField = null
                    }
                ) {
                    Text("Select", color = Emerald400)
                }
            },
            dismissButton = {
                TextButton(onClick = { pickingField = null }) {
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
