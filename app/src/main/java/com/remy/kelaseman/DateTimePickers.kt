package com.remy.kelaseman

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.util.Calendar

/**
 * انتخاب تاریخ + ساعت با DatePicker و TimePicker متریال ۳.
 * value برابر null یعنی هنوز انتخاب نشده؛ onClear تاریخ را پاک می‌کند (اگر داده شود).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimePickerRow(
    value: Long?,
    onChange: (Long?) -> Unit,
    onClear: (() -> Unit)? = null,
) {
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    val now = Calendar.getInstance()
    val dateState = rememberDatePickerState(
        initialSelectedDateMillis = value ?: System.currentTimeMillis(),
    )
    val timeState = rememberTimePickerState(
        initialHour = value?.let { Calendar.getInstance().apply { timeInMillis = it }.get(Calendar.HOUR_OF_DAY) } ?: now.get(Calendar.HOUR_OF_DAY),
        initialMinute = value?.let { Calendar.getInstance().apply { timeInMillis = it }.get(Calendar.MINUTE) } ?: now.get(Calendar.MINUTE),
        is24Hour = true,
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { showDate = true },
                modifier = Modifier.weight(1f),
            ) {
                Text(if (value == null) "انتخاب تاریخ" else formatFaDate(value))
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = { showTime = true },
                modifier = Modifier.weight(1f),
            ) {
                Text(if (value == null) "انتخاب ساعت" else formatFaTime(value))
            }
        }
        if (onClear != null && value != null) {
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onClear, modifier = Modifier.fillMaxWidth()) {
                Text("بدون مهلت")
            }
        }
    }

    if (showDate) {
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = dateState.selectedDateMillis
                    if (picked != null) {
                        val cal = Calendar.getInstance()
                        if (value != null) cal.timeInMillis = value else {
                            cal.set(Calendar.HOUR_OF_DAY, timeState.hour)
                            cal.set(Calendar.MINUTE, timeState.minute)
                        }
                        onChange(combineDateTime(picked, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)))
                    }
                    showDate = false
                }) { Text("تایید") }
            },
            dismissButton = {
                TextButton(onClick = { showDate = false }) { Text("لغو") }
            },
        ) {
            DatePicker(state = dateState)
        }
    }

    if (showTime) {
        AlertDialog(
            onDismissRequest = { showTime = false },
            title = { Text("انتخاب ساعت") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    val base = value ?: System.currentTimeMillis()
                    onChange(combineDateTime(base, timeState.hour, timeState.minute))
                    showTime = false
                }) { Text("تایید") }
            },
            dismissButton = {
                TextButton(onClick = { showTime = false }) { Text("لغو") }
            },
        )
    }
}
