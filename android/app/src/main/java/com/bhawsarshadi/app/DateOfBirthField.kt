package com.bhawsarshadi.app

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun ageFromDob(dateOfBirth: LocalDate): Int =
    Period.between(dateOfBirth, LocalDate.now()).years

@Composable
internal fun DateOfBirthField(
    dateOfBirth: LocalDate?,
    onDateSelected: (LocalDate) -> Unit,
    enabled: Boolean = true
) {
    var showPicker by remember { mutableStateOf(false) }
    val formatter = remember { DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault()) }

    TextButton(onClick = { showPicker = true }, enabled = enabled) {
        Text("Date of birth: ${dateOfBirth?.format(formatter) ?: "Select date"}")
    }
    if (dateOfBirth != null) {
        Text("Calculated age: ${ageFromDob(dateOfBirth)} years")
    }

    if (showPicker) {
        val initialMillis = dateOfBirth
            ?.atStartOfDay(ZoneOffset.UTC)
            ?.toInstant()
            ?.toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    enabled = pickerState.selectedDateMillis != null,
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            onDateSelected(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        showPicker = false
                    }
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState, showModeToggle = false)
        }
    }
}
