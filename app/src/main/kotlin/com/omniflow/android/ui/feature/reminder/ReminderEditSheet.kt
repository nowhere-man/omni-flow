package com.omniflow.android.ui.feature.reminder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.OmniTextField
import com.omniflow.android.ui.designsystem.components.OmniChoice
import com.omniflow.android.ui.designsystem.components.OmniChoiceRow
import com.omniflow.android.ui.designsystem.components.OmniConfirmSheet
import com.omniflow.android.ui.designsystem.components.OmniExpressiveSwitch
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.label
import com.omniflow.android.ui.toDecimal
import com.omniflow.android.ui.toMoneyOrNull
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.Reminder
import com.omniflow.core.domain.model.ReminderSchedule
import com.omniflow.core.domain.model.ReminderScheduleKind
import com.omniflow.core.domain.model.ReminderType

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun ReminderEditSheet(
    reminder: Reminder?,
    onDismiss: () -> Unit,
    onDelete: ((String) -> Unit)? = null,
    onSave: (ReminderType, String, Money?, ReminderSchedule, Boolean) -> Unit,
) {
    var type by remember(reminder) { mutableStateOf(reminder?.type ?: ReminderType.REPAYMENT) }
    var confirmDelete by remember(reminder) { mutableStateOf(false) }
    var name by remember(reminder) { mutableStateOf(reminder?.name.orEmpty()) }
    var amountText by remember(reminder) { mutableStateOf(reminder?.amount?.toDecimal().orEmpty()) }
    var kind by remember(reminder) {
        mutableStateOf(reminder?.schedule?.kind ?: ReminderScheduleKind.FIXED_REPAYMENT_DAY)
    }
    var day by remember(reminder) { mutableStateOf((reminder?.schedule?.dayOfMonth ?: 1).toString()) }
    var daysAfter by remember(reminder) { mutableStateOf((reminder?.schedule?.daysAfter ?: 0).toString()) }
    var weekday by remember(reminder) { mutableStateOf((reminder?.schedule?.dayOfWeek ?: 1).toString()) }
    var month by remember(reminder) { mutableStateOf((reminder?.schedule?.month ?: 1).toString()) }
    var paused by remember(reminder) { mutableStateOf(reminder?.paused ?: false) }

    val kinds = if (type == ReminderType.REPAYMENT) {
        listOf(ReminderScheduleKind.FIXED_REPAYMENT_DAY, ReminderScheduleKind.DAYS_AFTER_STATEMENT)
    } else {
        listOf(
            ReminderScheduleKind.DAILY,
            ReminderScheduleKind.WEEKLY,
            ReminderScheduleKind.MONTHLY,
            ReminderScheduleKind.YEARLY,
        )
    }

    val amount = amountText.toMoneyOrNull()
    val invalidAmount = amountText.isNotBlank() && (amount == null || amount < Money.Zero)
    val needsDay = kind != ReminderScheduleKind.DAILY && kind != ReminderScheduleKind.WEEKLY
    val invalidDay = needsDay && day.toIntOrNull() !in 1..31
    val invalidOffset = kind == ReminderScheduleKind.DAYS_AFTER_STATEMENT && (daysAfter.toIntOrNull() ?: -1) < 0

    OmniSheetScaffold(
        title = if (reminder == null) "新建提醒" else "编辑提醒",
        onDismiss = onDismiss,
        saveText = "保存",
        saveEnabled = name.isNotBlank() && !invalidAmount && !invalidDay && !invalidOffset,
        onSave = {
            val schedule = when (kind) {
                ReminderScheduleKind.FIXED_REPAYMENT_DAY,
                ReminderScheduleKind.MONTHLY -> ReminderSchedule(
                    kind = kind,
                    dayOfMonth = day.toInt(),
                )
                ReminderScheduleKind.DAYS_AFTER_STATEMENT -> ReminderSchedule(
                    kind = kind,
                    dayOfMonth = day.toInt(),
                    daysAfter = daysAfter.toInt(),
                )
                ReminderScheduleKind.WEEKLY -> ReminderSchedule(
                    kind = kind,
                    dayOfWeek = weekday.toInt(),
                )
                ReminderScheduleKind.YEARLY -> ReminderSchedule(
                    kind = kind,
                    month = month.toInt(),
                    dayOfMonth = day.toInt(),
                )
                ReminderScheduleKind.DAILY -> ReminderSchedule(kind = kind)
            }
            onSave(type, name.trim(), amount, schedule, paused)
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Type switch
            OmniChoiceRow(Modifier.fillMaxWidth()) {
                OmniChoice(
                    selected = type == ReminderType.REPAYMENT,
                    onClick = {
                        if (type != ReminderType.REPAYMENT) {
                            type = ReminderType.REPAYMENT
                            kind = ReminderScheduleKind.FIXED_REPAYMENT_DAY
                        }
                    },
                    index = 0, count = 2,
                    label = { Text("还款提醒") },
                )
                OmniChoice(
                    selected = type == ReminderType.SUBSCRIPTION,
                    onClick = {
                        if (type != ReminderType.SUBSCRIPTION) {
                            type = ReminderType.SUBSCRIPTION
                            kind = ReminderScheduleKind.MONTHLY
                        }
                    },
                    index = 1, count = 2,
                    label = { Text("订阅提醒") },
                )
            }

            OmniTextField(name, { name = it }, "提醒名称")
            OmniTextField(
                amountText, { amountText = it }, "预估金额（可选）",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = invalidAmount,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                kinds.forEach { option ->
                    FilterChip(
                        selected = kind == option,
                        onClick = { kind = option },
                        label = { Text(option.label) },
                    )
                }
            }
            if (kind == ReminderScheduleKind.WEEKLY || kind == ReminderScheduleKind.YEARLY) {
                val weekly = kind == ReminderScheduleKind.WEEKLY
                val options = if (weekly) listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
                    else (1..12).map { "${it}月" }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEachIndexed { index, label ->
                        val value = (index + 1).toString()
                        FilterChip(
                            selected = value == if (weekly) weekday else month,
                            onClick = { if (weekly) weekday = value else month = value },
                            label = { Text(label) },
                        )
                    }
                }
            }
            if (needsDay) {
                OmniTextField(
                    day, { day = it },
                    when (kind) {
                        ReminderScheduleKind.YEARLY -> "几号（1-31）"
                        ReminderScheduleKind.DAYS_AFTER_STATEMENT -> "账单日（1-31）"
                        else -> "每月几号（1-31）"
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = invalidDay,
                )
            }
            if (kind == ReminderScheduleKind.DAYS_AFTER_STATEMENT) {
                OmniTextField(
                    daysAfter, { daysAfter = it }, "账单日后几天",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = invalidOffset,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("启用此提醒", style = MaterialTheme.typography.bodyLarge)
                OmniExpressiveSwitch(checked = !paused, onCheckedChange = { paused = !it })
            }

            if (reminder != null && onDelete != null) {
                TextButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("删除提醒", color = MaterialTheme.colorScheme.error)
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
    if (confirmDelete && reminder != null && onDelete != null) {
        OmniConfirmSheet(
            title = "删除提醒「${reminder.name}」？",
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; onDelete(reminder.id) },
        )
    }
}
