package com.example.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.example.domain.FormatUtils
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Rose400
import com.example.ui.theme.Zinc100
import com.example.ui.theme.Zinc400
import com.example.ui.theme.Zinc500
import com.example.ui.theme.Zinc900
import com.example.ui.theme.Zinc950
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Reusable Material 3 calendar date picker dialog styled with FinTrack's active theme.
 * Supports both visual calendar grid selection and M3's built-in text input toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinTrackDatePickerDialog(
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onDateSelected: (String) -> Unit
) {
    val initialMillis = remember(initialDate) {
        initialDate
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
    }
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    val pickerColors = DatePickerDefaults.colors(
        containerColor = Zinc900,
        titleContentColor = Zinc400,
        headlineContentColor = Zinc100,
        weekdayContentColor = Zinc500,
        subheadContentColor = Zinc400,
        navigationContentColor = Zinc100,
        yearContentColor = Zinc100,
        currentYearContentColor = Emerald400,
        selectedYearContentColor = Zinc950,
        selectedYearContainerColor = Emerald400,
        dayContentColor = Zinc100,
        selectedDayContentColor = Zinc950,
        selectedDayContainerColor = Emerald400,
        todayContentColor = Emerald400,
        todayDateBorderColor = Emerald400
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = pickerColors,
        confirmButton = {
            TextButton(
                onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                            .toString()
                        onDateSelected(picked)
                    }
                    onDismiss()
                },
                modifier = Modifier.testTag("date_picker_dialog_confirm")
            ) {
                Text("Select", color = Emerald400)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("date_picker_dialog_cancel")
            ) {
                Text("Cancel", color = Zinc400)
            }
        }
    ) {
        DatePicker(
            state = pickerState,
            colors = pickerColors
        )
    }
}

/**
 * Date input field that supports both direct YYYY-MM-DD typing and opening a
 * Material 3 calendar picker dialog via the trailing calendar icon button.
 */
@Composable
fun DatePickerField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    allowBlank: Boolean = false,
    inputTestTag: String = "date_input_field",
    pickerButtonTestTag: String = "date_picker_button"
) {
    var showPicker by remember { mutableStateOf(false) }
    val trimmed = value.trim()
    val parsedDate = remember(trimmed) {
        if (trimmed.isEmpty()) null
        else runCatching { LocalDate.parse(trimmed) }.getOrNull()
    }
    val isError = if (allowBlank) {
        trimmed.isNotEmpty() && parsedDate == null
    } else {
        parsedDate == null
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text("YYYY-MM-DD") },
        singleLine = true,
        isError = isError,
        supportingText = {
            when {
                isError -> Text(
                    text = "Use YYYY-MM-DD or tap the calendar icon",
                    color = Rose400,
                    style = MaterialTheme.typography.labelSmall
                )
                parsedDate != null -> Text(
                    text = FormatUtils.formatShortDateWithYear(parsedDate.toString()),
                    color = Zinc400,
                    style = MaterialTheme.typography.labelSmall
                )
                allowBlank -> Text(
                    text = "Optional · tap calendar to choose",
                    color = Zinc500,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        },
        trailingIcon = {
            IconButton(
                onClick = { showPicker = true },
                modifier = Modifier.testTag(pickerButtonTestTag)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = "Open calendar for $label",
                    tint = Emerald400
                )
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .testTag(inputTestTag)
    )

    if (showPicker) {
        FinTrackDatePickerDialog(
            initialDate = parsedDate ?: FormatUtils.torontoToday(),
            onDismiss = { showPicker = false },
            onDateSelected = { picked -> onValueChange(picked) }
        )
    }
}
