package com.omniflow.android.ui.designsystem.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import kotlinx.datetime.LocalTime

/**
 * Material 3 Compose 声明式时间选择弹窗。
 * 彻底替换遗留的 android.app.TimePickerDialog 命令式系统弹窗。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OmniTimePickerDialog(
    initialTime: LocalTime,
    onTimeSelected: (LocalTime) -> Unit,
    onDismissRequest: () -> Unit,
    confirmText: String = "确定",
    dismissText: String = "取消",
    is24Hour: Boolean = true,
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = is24Hour,
    )

    var keyboard by remember { mutableStateOf(false) }
    TimePickerDialog(
        title = { Text("选择时间") },
        modeToggleButton = {
            IconButton(onClick = { keyboard = !keyboard }) {
                if (keyboard) Icon(Icons.Default.Schedule, "表盘") else Icon(Icons.Default.Keyboard, "键盘")
            }
        },
        onDismissRequest = onDismissRequest,
        confirmButton = {
            TextButton(
                shape = OmniShapeTokens.textButton,
                onClick = {
                    onTimeSelected(LocalTime(timePickerState.hour, timePickerState.minute))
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
        if (keyboard) TimeInput(state = timePickerState) else TimePicker(state = timePickerState)
    }
}
