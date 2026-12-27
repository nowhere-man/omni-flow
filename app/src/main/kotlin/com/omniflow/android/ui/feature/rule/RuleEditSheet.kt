package com.omniflow.android.ui.feature.rule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.ImeAction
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
import com.omniflow.core.domain.rule.RuleMatcher

/** 用于从导入预览等场景预填新建规则的草稿。 */
internal data class RuleDraft(
    val name: String = "",
    val conditionType: RuleConditionType = RuleConditionType.COUNTERPARTY_CONTAINS,
    val conditionValue: String = "",
    val actionType: RuleActionType = RuleActionType.SET_CATEGORY,
    val actionValue: String = "",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun RuleEditSheet(
    rule: Rule?,
    state: MoreUiState,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (name: String, condition: RuleConditionType, conditionValue: String, action: RuleActionType, actionValue: String, priority: Int) -> Unit,
    initialDraft: RuleDraft? = null,
) {
    val seedCondition = rule?.conditionType ?: initialDraft?.conditionType ?: RuleConditionType.COUNTERPARTY_CONTAINS
    val seedConditionValue = rule?.conditionValue ?: initialDraft?.conditionValue

    var name by remember(rule, initialDraft) { mutableStateOf(rule?.name ?: initialDraft?.name.orEmpty()) }
    var condition by remember(rule, initialDraft) { mutableStateOf(seedCondition) }
    var keywords by remember(rule, initialDraft) {
        mutableStateOf(
            if (seedCondition.isKeywordCondition()) {
                RuleMatcher.parseKeywords(seedConditionValue.orEmpty())
            } else {
                emptyList()
            },
        )
    }
    var keywordInput by remember(rule, initialDraft) { mutableStateOf("") }
    var conditionValue by remember(rule, initialDraft) {
        mutableStateOf(
            when (seedCondition) {
                RuleConditionType.COUNTERPARTY_CONTAINS,
                RuleConditionType.NOTE_CONTAINS,
                -> ""
                RuleConditionType.TRANSACTION_TYPE -> seedConditionValue ?: TransactionType.EXPENSE.name
                RuleConditionType.TRANSACTION_SOURCE -> seedConditionValue ?: TransactionSource.WECHAT.name
            },
        )
    }
    var action by remember(rule, initialDraft) {
        mutableStateOf(rule?.actionType ?: initialDraft?.actionType ?: RuleActionType.SET_CATEGORY)
    }
    var actionValue by remember(rule, initialDraft) {
        mutableStateOf(
            rule?.actionValue
                ?: initialDraft?.actionValue?.takeIf(String::isNotBlank)
                ?: state.categories.firstOrNull()?.id.orEmpty(),
        )
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var showSourceMenu by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    fun commitKeywordInput() {
        val parsed = RuleMatcher.parseKeywords(keywordInput)
        if (parsed.isNotEmpty()) {
            keywords = RuleMatcher.parseKeywords((keywords + parsed).joinToString(RuleMatcher.CANONICAL_SEPARATOR))
            keywordInput = ""
            errorMessage = null
        }
    }

    val effectiveConditionValue = if (condition.isKeywordCondition()) {
        RuleMatcher.formatKeywords(keywords + RuleMatcher.parseKeywords(keywordInput))
    } else {
        conditionValue.trim()
    }

    val selectedCategory = state.categories.firstOrNull { it.id == actionValue }
    val priority = rule?.priority ?: ((state.rules.maxOfOrNull { it.priority } ?: 0) + 10)
    val canSave = name.isNotBlank() && effectiveConditionValue.isNotBlank() &&
        (action != RuleActionType.SET_CATEGORY || selectedCategory != null)

    OmniSheetScaffold(
        title = if (rule == null) "新建规则" else "编辑规则",
        onDismiss = onDismiss,
        saveEnabled = canSave,
        onSave = {
            val trimmedName = name.trim()
            val finalCondValue = effectiveConditionValue
            when {
                trimmedName.isEmpty() -> errorMessage = "请填写规则名称"
                finalCondValue.isEmpty() -> errorMessage = "请填写至少一个匹配关键词"
                action == RuleActionType.SET_CATEGORY && selectedCategory == null -> errorMessage = "请选择目标分类"
                else -> {
                    onSave(
                        trimmedName,
                        condition,
                        finalCondValue,
                        action,
                        if (action == RuleActionType.SET_CATEGORY) actionValue else "",
                        priority,
                    )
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
                placeholder = if (action == RuleActionType.EXCLUDE) "例如：排除理财转出" else "例如：星巴克归类",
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
                    // 2×2 网格选择器，避免 4 项挤在单行发生截断
                    ConditionTypeGrid(
                        selected = condition,
                        onSelect = { condType ->
                            val wasKeyword = condition.isKeywordCondition()
                            val willBeKeyword = condType.isKeywordCondition()
                            condition = condType
                            if (!willBeKeyword) {
                                conditionValue = when (condType) {
                                    RuleConditionType.TRANSACTION_TYPE -> TransactionType.EXPENSE.name
                                    RuleConditionType.TRANSACTION_SOURCE -> TransactionSource.WECHAT.name
                                    else -> ""
                                }
                            } else if (!wasKeyword) {
                                keywords = emptyList()
                                keywordInput = ""
                            }
                            errorMessage = null
                        },
                        modifier = Modifier.padding(12.dp),
                    )

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )

                    when (condition) {
                        RuleConditionType.COUNTERPARTY_CONTAINS,
                        RuleConditionType.NOTE_CONTAINS,
                        -> {
                            KeywordChipInputSection(
                                condition = condition,
                                keywords = keywords,
                                input = keywordInput,
                                onInputChange = { raw ->
                                    errorMessage = null
                                    if (raw.any { it in KEYWORD_TRIGGER_CHARS }) {
                                        val parsed = RuleMatcher.parseKeywords(raw)
                                        if (parsed.isNotEmpty()) {
                                            keywords = RuleMatcher.parseKeywords(
                                                (keywords + parsed).joinToString(RuleMatcher.CANONICAL_SEPARATOR),
                                            )
                                        }
                                        keywordInput = ""
                                    } else {
                                        keywordInput = raw
                                    }
                                },
                                onAdd = ::commitKeywordInput,
                                onRemove = { target ->
                                    keywords = keywords.filterNot { it == target }
                                },
                                modifier = Modifier.padding(12.dp),
                            )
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
                    } else {
                        Text(
                            text = when (action) {
                                RuleActionType.EXCLUDE -> "命中后在导入预览中自动取消勾选，不会入账"
                                RuleActionType.SET_EXCLUDED -> "命中后仍会入账，但标记为「不计收支」，不计入收支统计"
                                RuleActionType.SET_CATEGORY -> ""
                            },
                            style = OmniText.caption,
                            color = mutedContent(),
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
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
private fun ConditionTypeGrid(
    selected: RuleConditionType,
    onSelect: (RuleConditionType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = RuleConditionType.entries.chunked(2)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { condType ->
                    val isSelected = selected == condType
                    Surface(
                        onClick = { onSelect(condType) },
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                        shape = OmniShapeTokens.mediumSmall,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
                        },
                        border = if (isSelected) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
                        } else {
                            null
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp).padding(end = 2.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            Text(
                                text = conditionTypeLabel(condType),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeywordChipInputSection(
    condition: RuleConditionType,
    keywords: List<String>,
    input: String,
    onInputChange: (String) -> Unit,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (keywords.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                keywords.forEach { keyword ->
                    InputChip(
                        selected = true,
                        onClick = { onRemove(keyword) },
                        label = {
                            Text(
                                text = keyword,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "移除关键词 $keyword",
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        shape = OmniShapeTokens.small,
                        colors = InputChipDefaults.inputChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            selectedTrailingIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    )
                }
            }
        }

        OutlinedTextField(
            value = input,
            onValueChange = onInputChange,
            label = {
                Text(
                    if (condition == RuleConditionType.COUNTERPARTY_CONTAINS) "商户名关键词" else "备注关键词",
                )
            },
            placeholder = {
                Text(
                    if (condition == RuleConditionType.COUNTERPARTY_CONTAINS) {
                        "例如：星巴克、Apple Store"
                    } else {
                        "例如：滴滴、外卖、报销"
                    },
                )
            },
            singleLine = true,
            shape = OmniShapeTokens.textField,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAdd() }),
            trailingIcon = {
                if (input.isNotBlank()) {
                    IconButton(onClick = onAdd) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "添加关键词",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f),
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            text = "多个关键词用逗号、顿号或回车分隔，命中任意一个即生效（忽略大小写；空格不拆分）",
            style = OmniText.caption,
            color = mutedContent(),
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

private val KEYWORD_TRIGGER_CHARS = setOf(',', '，', '、', ';', '；', '\n', '\r')

private fun RuleConditionType.isKeywordCondition(): Boolean =
    this == RuleConditionType.COUNTERPARTY_CONTAINS || this == RuleConditionType.NOTE_CONTAINS

private fun conditionTypeLabel(type: RuleConditionType): String = when (type) {
    RuleConditionType.COUNTERPARTY_CONTAINS -> "商户名含词"
    RuleConditionType.NOTE_CONTAINS -> "备注含词"
    RuleConditionType.TRANSACTION_TYPE -> "收支类型"
    RuleConditionType.TRANSACTION_SOURCE -> "来源平台"
}

private fun actionTypeLabel(type: RuleActionType): String = when (type) {
    RuleActionType.SET_CATEGORY -> "归入分类"
    RuleActionType.SET_EXCLUDED -> "不计收支"
    RuleActionType.EXCLUDE -> "排除入账"
}
