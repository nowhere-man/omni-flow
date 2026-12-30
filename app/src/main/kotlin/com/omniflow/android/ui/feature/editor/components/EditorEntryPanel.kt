package com.omniflow.android.ui.feature.editor.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.TransactionEditorUiState
import com.omniflow.android.ui.amountColor
import com.omniflow.android.ui.appToday
import com.omniflow.android.ui.designsystem.components.AutoSizeNumber
import com.omniflow.android.ui.designsystem.components.OmniDatePickerDialog
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.categoryBadgeColors
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.Category
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

@Composable
fun TransactionEntryPanel(
    state: TransactionEditorUiState,
    primary: Category?,
    selectedSecondary: Category?,
    secondaryCategories: List<Category>,
    onSecondary: (String?) -> Unit,
    onCreateSecondary: suspend (Category, String) -> Result<Unit>,
    onNote: (String) -> Unit,
    onDate: (Instant) -> Unit,
    onNoteFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dateTime = state.occurredAt.toLocalDateTime(AppTimeZone)
    val today = appToday()
    val dateLabel = if (dateTime.date == today) "今天" else "${dateTime.monthNumber}月${dateTime.dayOfMonth}日"
    val amountColor = amountColor(state.type)
    var showDatePicker by remember { mutableStateOf(false) }
    var creatingSecondary by remember(primary?.id) { mutableStateOf(false) }
    var newSecondaryName by remember(primary?.id) { mutableStateOf("") }
    var secondaryError by remember(primary?.id) { mutableStateOf<String?>(null) }
    var secondaryEverFocused by remember(creatingSecondary) { mutableStateOf(false) }
    val secondaryFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    fun commitSecondary() {
        val targetPrimary = primary
        val trimmed = newSecondaryName.trim()
        creatingSecondary = false
        newSecondaryName = ""
        onNoteFocusChanged(false)
        if (targetPrimary != null && trimmed.isNotEmpty()) {
            secondaryError = null
            scope.launch {
                onCreateSecondary(targetPrimary, trimmed)
                    .onFailure { secondaryError = it.message ?: "保存失败" }
            }
        }
    }

    LaunchedEffect(creatingSecondary) {
        if (creatingSecondary) {
            secondaryFocusRequester.requestFocus()
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = OmniShapeTokens.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 1. 一级分类 - 二级分类（无则点「新二级分类」行内直接新增） + 右侧金额
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (primary != null) {
                    val catColors = categoryBadgeColors(primary.iconKey)
                    Surface(
                        modifier = Modifier.size(26.dp),
                        shape = CircleShape,
                        color = catColors.container,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = getCategoryIcon(primary.iconKey),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = catColors.content,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = primary.name,
                            style = OmniTypographyTokens.bodyRow.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = " - ",
                            style = OmniTypographyTokens.bodyRow,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (creatingSecondary) {
                            Box(modifier = Modifier.weight(1f)) {
                                if (newSecondaryName.isEmpty()) {
                                    Text(
                                        text = "输入二级分类",
                                        style = OmniTypographyTokens.bodyRow,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        maxLines = 1,
                                    )
                                }
                                BasicTextField(
                                    value = newSecondaryName,
                                    onValueChange = { newSecondaryName = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(secondaryFocusRequester)
                                        .onFocusChanged { focusState ->
                                            if (focusState.isFocused) {
                                                secondaryEverFocused = true
                                                onNoteFocusChanged(true)
                                            } else if (secondaryEverFocused) {
                                                commitSecondary()
                                            }
                                        },
                                    singleLine = true,
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            commitSecondary()
                                            focusManager.clearFocus()
                                        },
                                    ),
                                    textStyle = TextStyle(
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = OmniTypographyTokens.bodyRow.fontSize,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                            }
                        } else if (selectedSecondary != null) {
                            Text(
                                text = selectedSecondary.name,
                                style = OmniTypographyTokens.bodyRow.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable { onSecondary(primary.id) },
                            )
                        } else {
                            Text(
                                text = "新二级分类",
                                style = OmniTypographyTokens.bodyRow,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.clickable {
                                    newSecondaryName = ""
                                    secondaryError = null
                                    creatingSecondary = true
                                    onNoteFocusChanged(true)
                                },
                            )
                        }
                    }
                } else {
                    Text(
                        text = "先选择分类",
                        style = OmniTypographyTokens.bodyRow,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.width(8.dp))
                AutoSizeNumber(
                    text = "¥${state.amountInput.ifBlank { "0" }}",
                    modifier = Modifier.fillMaxWidth(0.45f),
                    style = OmniTypographyTokens.amountHero,
                    color = amountColor,
                    textAlign = TextAlign.End,
                )
            }

            (state.error ?: secondaryError)?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            // 2. 已有二级分类紧凑横滑行（28dp 小圆角矩形）
            if (primary != null && secondaryCategories.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    secondaryCategories.forEach { category ->
                        val isSelected = category.id == selectedSecondary?.id
                        Surface(
                            onClick = { onSecondary(if (isSelected) primary.id else category.id) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                },
                            ),
                            modifier = Modifier.height(28.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = category.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // 3. 轻盈无框备注输入 + 紧凑日期胶囊
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 2.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (state.note.isBlank()) {
                        Text(
                            text = "备注",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    BasicTextField(
                        value = state.note,
                        onValueChange = onNote,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { onNoteFocusChanged(it.isFocused) },
                        singleLine = true,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = MaterialTheme.typography.bodyMedium.fontSize,
                        ),
                    )
                }

                Spacer(Modifier.width(8.dp))

                Surface(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.height(28.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = "选择日期",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        OmniDatePickerDialog(
            initialDate = dateTime.date,
            onDateSelected = { selectedDate ->
                onDate(LocalDateTime(selectedDate, dateTime.time).toInstant(AppTimeZone))
            },
            onDismissRequest = { showDatePicker = false },
        )
    }
}
