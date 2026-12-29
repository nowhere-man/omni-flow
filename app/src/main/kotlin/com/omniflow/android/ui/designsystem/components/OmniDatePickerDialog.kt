package com.omniflow.android.ui.designsystem.components

import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.DateRange
import androidx.compose.ui.Modifier
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OmniDatePickerDialog(
    initialDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onDismissRequest: () -> Unit,
    confirmText: String = "确定",
    dismissText: String = "取消",
    title: @Composable (() -> Unit)? = null,
) {
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialDate.toUtcEpochMillis(),
    )

    DatePickerDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                shape = OmniShapeTokens.textButton,
                enabled = datePickerState.selectedDateMillis != null,
                onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        onDateSelected(millis.toLocalDateFromUtcMillis())
                    }
                    onDismissRequest()
                },
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest, shape = OmniShapeTokens.textButton) {
                Text(dismissText)
            }
        },
    ) {
        DatePicker(
            state = datePickerState,
            title = title,
        )
    }
}

private fun LocalDate.toUtcEpochMillis(): Long =
    java.time.LocalDate.of(year, monthNumber, dayOfMonth)
        .atStartOfDay(java.time.ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()

private fun Long.toLocalDateFromUtcMillis(): LocalDate {
    val javaDate = java.time.Instant.ofEpochMilli(this)
        .atZone(java.time.ZoneOffset.UTC)
        .toLocalDate()
    return LocalDate(javaDate.year, javaDate.monthValue, javaDate.dayOfMonth)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OmniDateRangeDialog(
    range: DateRange?,
    onSelected: (DateRange) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = range?.startLocalDate(AppTimeZone)?.toUtcEpochMillis(),
        initialSelectedEndDateMillis = range?.endLocalDateInclusive(AppTimeZone)?.toUtcEpochMillis(),
    )
    val start = state.selectedStartDateMillis?.toLocalDateFromUtcMillis()
    val end = state.selectedEndDateMillis?.toLocalDateFromUtcMillis()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = start != null && end != null && end >= start,
                onClick = {
                    if (start != null && end != null && end >= start) {
                        onSelected(DateRange.ofClosedDates(start, end, AppTimeZone))
                        onDismiss()
                    }
                },
                shape = OmniShapeTokens.textButton,
            ) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shape = OmniShapeTokens.textButton) { Text("取消") }
        },
    ) {
        DateRangePicker(state = state, modifier = Modifier.weight(1f))
    }
}
