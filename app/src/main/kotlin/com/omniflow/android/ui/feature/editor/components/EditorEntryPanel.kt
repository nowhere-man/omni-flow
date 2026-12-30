package com.omniflow.android.ui.feature.editor.components

import com.omniflow.android.ui.appToday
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.omniflow.android.ui.designsystem.components.AutoSizeNumber
import com.omniflow.android.ui.designsystem.components.OmniDatePickerDialog
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.categoryBadgeColors
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.android.ui.feature.category.CategoryEditSheet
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
    val dateLabel = if (dateTime.date == today) "今天" else dateTime.date.toString()
    val amountColor = amountColor(state.type)
    var showDatePicker by remember { mutableStateOf(false) }
    var creatingSecondary by rememberSaveable(primary?.id) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    if (creatingSecondary && primary != null) {
        var saving by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        val scope = rememberCoroutineScope()
        CategoryEditSheet(
            category = null,
            presetParentId = primary.id,
            presetType = primary.type,
            saving = saving,
            error = error,
            onDismiss = { creatingSecondary = false },
            onSave = { _, name, _, _ ->
                saving = true
                scope.launch {
                    onCreateSecondary(primary, name)
                        .onSuccess { creatingSecondary = false }
                        .onFailure { error = it.message ?: "保存失败" }
                    saving = false
                }
            },
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = OmniShapeTokens.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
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
                    Text(
                        text = primary.name,
                        modifier = Modifier.weight(1f),
                        style = OmniTypographyTokens.bodyRow.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
                    modifier = Modifier.fillMaxWidth(0.48f),
                    style = OmniTypographyTokens.amountHero,
                    color = amountColor,
                    textAlign = TextAlign.End,
                )
            }

            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            // 2. 二级分类紧凑横滑行（末尾放新增入口，避免加号悬在主行中间）
            if (primary != null) {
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
                            shape = OmniShapeTokens.full,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            modifier = Modifier.height(36.dp),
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
                    Surface(
                        onClick = {
                            focusManager.clearFocus()
                            creatingSecondary = true
                        },
                        shape = OmniShapeTokens.full,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.height(36.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "新二级分类",
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "二级分类",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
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
                    modifier = Modifier.weight(1f),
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
                            .height(48.dp)
                        .onFocusChanged { onNoteFocusChanged(it.isFocused) },
                    decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { inner() } },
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
                    modifier = Modifier.height(48.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = OmniShapeTokens.full,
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
