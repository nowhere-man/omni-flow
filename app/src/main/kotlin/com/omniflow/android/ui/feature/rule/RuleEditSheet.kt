package com.omniflow.android.ui.feature.rule

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.CategoryPickerSheet
import com.omniflow.android.ui.MoreUiState
import com.omniflow.android.ui.OmniText
import com.omniflow.android.ui.OmniTextField
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.categoryBadgeColors
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.android.ui.mutedContent
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.Rule
import com.omniflow.core.domain.model.RuleActionType
import com.omniflow.core.domain.model.RuleConditionType
import com.omniflow.core.domain.model.TransactionSource
import com.omniflow.core.domain.model.TransactionType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RuleEditSheet(
    rule: Rule?,
    state: MoreUiState,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (name: String, condition: RuleConditionType, conditionValue: String, action: RuleActionType, actionValue: String, priority: Int) -> Unit,
) {
    var name by remember(rule) { mutableStateOf(rule?.name.orEmpty()) }
    var condition by remember(rule) { mutableStateOf(rule?.conditionType ?: RuleConditionType.NOTE_CONTAINS) }
    var conditionValue by remember(rule) {
        mutableStateOf(
            rule?.conditionValue ?: when (condition) {
                RuleConditionType.NOTE_CONTAINS -> ""
                RuleConditionType.TRANSACTION_TYPE -> TransactionType.EXPENSE.name
                RuleConditionType.TRANSACTION_SOURCE -> TransactionSource.WECHAT.name
            },
        )
    }
    var action by remember(rule) { mutableStateOf(rule?.actionType ?: RuleActionType.SET_CATEGORY) }
    var actionValue by remember(rule) {
        mutableStateOf(rule?.actionValue ?: state.categories.firstOrNull()?.id.orEmpty())
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var showSourceMenu by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    val selectedCategory = state.categories.firstOrNull { it.id == actionValue }
    val priority = rule?.priority ?: ((state.rules.maxOfOrNull { it.priority } ?: 0) + 10)
    val canSave = name.isNotBlank() && conditionValue.isNotBlank() &&
        (action != RuleActionType.SET_CATEGORY || selectedCategory != null)

    OmniSheetScaffold(
        title = if (rule == null) "新建规则" else "编辑规则",
        onDismiss = onDismiss,
        saveEnabled = canSave,
        onSave = {
            val trimmedName = name.trim()
            val trimmedCondValue = conditionValue.trim()
            when {
                trimmedName.isEmpty() -> errorMessage = "请填写规则名称"
                trimmedCondValue.isEmpty() -> errorMessage = "请填写匹配内容"
                action == RuleActionType.SET_CATEGORY && selectedCategory == null -> errorMessage = "请选择目标分类"
                else -> {
                    onSave(trimmedName, condition, trimmedCondValue, action, actionValue, priority)
                    onDismiss()
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OmniTextField(
                value = name,
                onValueChange = { name = it; errorMessage = null },
                label = "规则名称",
                placeholder = "例如：星巴克归类",
            )

            // 匹配条件
            Text(
                text = "匹配条件",
                style = OmniText.caption,
                color = mutedContent(),
                modifier = Modifier.padding(start = 4.dp),
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                        val condTypes = RuleConditionType.entries
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp),
                        ) {
                            condTypes.forEachIndexed { index, condType ->
                                SegmentedButton(
                                    selected = condition == condType,
                                    onClick = {
                                        condition = condType
                                        conditionValue = when (condType) {
                                            RuleConditionType.NOTE_CONTAINS -> ""
                                            RuleConditionType.TRANSACTION_TYPE -> TransactionType.EXPENSE.name
                                            RuleConditionType.TRANSACTION_SOURCE -> TransactionSource.WECHAT.name
                                        }
                                        errorMessage = null
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = condTypes.size),
                                    label = {
                                        Text(
                                            text = conditionTypeLabel(condType),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )

                    when (condition) {
                        RuleConditionType.NOTE_CONTAINS -> {
                            Box(modifier = Modifier.padding(12.dp)) {
                                OmniTextField(
                                    value = conditionValue,
                                    onValueChange = { conditionValue = it; errorMessage = null },
                                    label = "关键词",
                                    placeholder = "例如：星巴克、滴滴",
                                )
                            }
                        }
                        RuleConditionType.TRANSACTION_TYPE -> {
                            Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    val options = listOf(
                                        TransactionType.EXPENSE.name to "支出",
                                        TransactionType.INCOME.name to "收入",
                                    )
                                    options.forEachIndexed { index, (value, label) ->
                                        SegmentedButton(
                                            selected = conditionValue == value,
                                            onClick = { conditionValue = value },
                                            shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                                            label = { Text(label) },
                                        )
                                    }
                                }
                            }
                        }
                        RuleConditionType.TRANSACTION_SOURCE -> {
                            RuleSelectorRow(
                                label = "来源平台",
                                value = ruleSourceLabel(conditionValue),
                                onClick = { showSourceMenu = true },
                                menu = {
                                    DropdownMenu(
                                        expanded = showSourceMenu,
                                        onDismissRequest = { showSourceMenu = false },
                                    ) {
                                        RuleSourceOptions.forEach { (value, label) ->
                                            DropdownMenuItem(
                                                text = { Text(label) },
                                                onClick = {
                                                    conditionValue = value
                                                    errorMessage = null
                                                    showSourceMenu = false
                                                },
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // 执行动作
            Text(
                text = "执行动作",
                style = OmniText.caption,
                color = mutedContent(),
                modifier = Modifier.padding(start = 4.dp),
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                        val actTypes = RuleActionType.entries
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp),
                        ) {
                            actTypes.forEachIndexed { index, actType ->
                                SegmentedButton(
                                    selected = action == actType,
                                    onClick = {
                                        action = actType
                                        if (actType == RuleActionType.SET_CATEGORY && actionValue.isEmpty()) {
                                            actionValue = state.categories.firstOrNull()?.id.orEmpty()
                                        }
                                        errorMessage = null
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = actTypes.size),
                                    label = {
                                        Text(
                                            text = actionTypeLabel(actType),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                )
                            }
                        }
                    }

                    if (action == RuleActionType.SET_CATEGORY) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                        RuleCategorySelectorRow(
                            category = selectedCategory,
                            onClick = { showCategoryPicker = true },
                        )
                    }
                }
            }

            errorMessage?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = OmniText.caption)
            }

            if (onDelete != null) {
                OutlinedButton(
                    onClick = {
                        onDelete()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = OmniShapeTokens.button,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("删除规则")
                }
            }
        }
    }

    if (showCategoryPicker) {
        val initialType = selectedCategory?.type
            ?: if (condition == RuleConditionType.TRANSACTION_TYPE && conditionValue == TransactionType.INCOME.name) {
                TransactionType.INCOME
            } else {
                TransactionType.EXPENSE
            }
        CategoryPickerSheet(
            title = "选择目标分类",
            categories = state.categories,
            selectedCategoryId = actionValue.takeIf(String::isNotBlank),
            initialType = initialType,
            onDismiss = { showCategoryPicker = false },
            onSelected = { categoryId, _ ->
                actionValue = categoryId
                errorMessage = null
                showCategoryPicker = false
            },
        )
    }
}

@Composable
private fun RuleSelectorRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    menu: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = mutedContent(),
        )
        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = mutedContent(),
                    modifier = Modifier.size(18.dp),
                )
            }
            menu()
        }
    }
}

@Composable
private fun RuleCategorySelectorRow(
    category: Category?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "目标分类",
            style = MaterialTheme.typography.bodyMedium,
            color = mutedContent(),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (category != null) {
                val colors = categoryBadgeColors(category.iconKey)
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(colors.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = getCategoryIcon(category.iconKey),
                        contentDescription = null,
                        tint = colors.content,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    text = category.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Text(
                    text = "请选择分类",
                    style = MaterialTheme.typography.bodyMedium,
                    color = mutedContent(),
                )
            }
            Icon(
                imageVector = Icons.Default.ExpandMore,
                contentDescription = null,
                tint = mutedContent(),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun conditionTypeLabel(type: RuleConditionType): String = when (type) {
    RuleConditionType.NOTE_CONTAINS -> "备注含词"
    RuleConditionType.TRANSACTION_TYPE -> "收支类型"
    RuleConditionType.TRANSACTION_SOURCE -> "来源平台"
}

private fun actionTypeLabel(type: RuleActionType): String = when (type) {
    RuleActionType.SET_CATEGORY -> "归入分类"
    RuleActionType.SET_EXCLUDED -> "不计收支"
    RuleActionType.EXCLUDE -> "排除入账"
}
