package com.omniflow.android.ui

import com.omniflow.core.domain.model.withSkipped
import com.omniflow.core.domain.model.forOwnerAndType
import com.omniflow.core.domain.model.withSelection
import com.omniflow.android.ui.feature.rule.conditionText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.omniflow.android.ui.designsystem.components.OmniChoice
import com.omniflow.android.ui.designsystem.components.OmniChoiceRow
import com.omniflow.android.ui.designsystem.components.OmniDatePickerDialog
import com.omniflow.android.ui.designsystem.components.OmniExpressiveSwitch
import com.omniflow.android.ui.designsystem.components.OmniSettingsGroup
import com.omniflow.android.ui.designsystem.components.OmniSettingsRow
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.components.segmentedItemShape
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType
import com.omniflow.android.ui.designsystem.tokens.categoryBadgeColors
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.android.ui.designsystem.tokens.listItemContainerColor
import com.omniflow.android.ui.designsystem.tokens.semanticBadgeColors
import com.omniflow.android.ui.designsystem.tokens.warningColor
import com.omniflow.android.ui.feature.account.AccountPickerSheet
import com.omniflow.android.ui.feature.rule.RuleDraft
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.ImportItemGroup
import com.omniflow.core.domain.model.ImportPreviewItem
import com.omniflow.core.domain.model.RuleActionType
import com.omniflow.core.domain.model.RuleConditionType
import com.omniflow.core.domain.model.TransactionType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime

/**
 * 单笔导入明细详情与编辑抽屉：
 * 展示账单原始商户/分类/时间，并支持修改类型、分类、账户、备注、不计收支、跳过，以及一键转为自动规则。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportItemDetailSheet(
    item: ImportPreviewItem,
    categories: List<Category>,
    accounts: List<Account>,
    roles: List<com.omniflow.core.domain.model.AccountRole> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (
        type: TransactionType?,
        categoryId: String?,
        accountId: String?,
        note: String?,
        isExcluded: Boolean,
        isSkipped: Boolean,
    ) -> Unit,
    onCreateRule: (RuleDraft) -> Unit,
    onOpenLinked: (String) -> Unit,
) {
    val isReadOnly = item.isImportLocked
    var type by remember(item.id) { mutableStateOf(item.type) }
    var categoryId by remember(item.id) { mutableStateOf(item.categoryId) }
    var accountId by remember(item.id) { mutableStateOf(item.accountId) }
    var note by remember(item.id) { mutableStateOf(item.note.orEmpty()) }
    var isSkipped by remember(item.id) { mutableStateOf(item.isSkipped) }

    var showRule by remember(item.matchedRule) { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showAccountPicker by remember { mutableStateOf(false) }

    val selectedCategory = categories.firstOrNull { it.id == categoryId }
    val selectedAccount = accounts.firstOrNull { it.id == accountId }
    val eligible = item.forOwnerAndType(selectedAccount?.ownerRole, type)
    var isExcluded by remember(item.id, eligible.match) { mutableStateOf(eligible.isExcluded) }
    val decision = eligible.withSelection(isSkipped, isExcluded)
    val occurredDateTime = remember(item.raw.occurredAt) {
        item.raw.occurredAt.toLocalDateTime(AppTimeZone)
    }
    val occurredText = remember(occurredDateTime) {
        val m = occurredDateTime.monthNumber.toString().padStart(2, '0')
        val d = occurredDateTime.dayOfMonth.toString().padStart(2, '0')
        val h = occurredDateTime.hour.toString().padStart(2, '0')
        val min = occurredDateTime.minute.toString().padStart(2, '0')
        "${occurredDateTime.year}-$m-$d $h:$min"
    }

    OmniSheetScaffold(
        title = "明细详情",
        onDismiss = onDismiss,
        onSave = if (isReadOnly) {
            null
        } else {
            {
                onSave(type, categoryId, accountId, note.trim(), decision.isExcluded, decision.isSkipped)
                onDismiss()
            }
        },
        saveText = "保存修改",
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 原始账单信息卡
            Surface(
                shape = OmniShapeTokens.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = item.raw.counterparty?.takeIf(String::isNotBlank) ?: "无商户名",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.size(12.dp))
                        AmountText(
                            amount = item.raw.amount,
                            type = type,
                            dimmed = isSkipped,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = occurredText,
                            style = OmniTypographyTokens.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        item.raw.sourceCategory?.takeIf(String::isNotBlank)?.let { sourceCat ->
                            Text(
                                text = "账单分类：$sourceCat",
                                style = OmniTypographyTokens.caption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    item.raw.tradeStatus?.takeIf(String::isNotBlank)?.let { tradeStatus ->
                        Text(
                            text = "交易状态：$tradeStatus",
                            style = OmniTypographyTokens.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    item.raw.accountName?.takeIf(String::isNotBlank)?.let { method ->
                        Text(
                            text = "支付方式：$method",
                            style = OmniTypographyTokens.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    item.raw.refundedAmount?.let { refunded ->
                        Text(
                            text = "已退款金额：${refunded.asRmb()}",
                            style = OmniTypographyTokens.caption,
                            color = warningColor(),
                        )
                    }
                    val reason = decision.skipReason ?: decision.exclusionReason
                    val linked = reason?.linkedId
                    val rule = item.matchedRule
                    when {
                        linked != null -> TextButton(onClick = { onOpenLinked(linked) }) {
                            Text("关联交易 · ${reason.linkedSource?.displayName().orEmpty()} ${item.raw.amount.asRmb()}")
                        }
                        reason?.ruleName != null && rule != null -> {
                            TextButton(onClick = { showRule = !showRule }) { Text("命中规则 · ${rule.name}") }
                            if (showRule) Text(conditionText(rule.conditionType, rule.conditionValue))
                        }
                        else -> decision.statusLabel()?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    }
                }
            }

            if (!isReadOnly) {
                // 收支类型
                OmniChoiceRow(Modifier.fillMaxWidth()) {
                    val options = listOf(TransactionType.EXPENSE to "支出", TransactionType.INCOME to "收入")
                    options.forEachIndexed { index, (optionType, label) ->
                        OmniChoice(
                            selected = type == optionType,
                            onClick = {
                                if (type != optionType) {
                                    type = optionType
                                    if (selectedCategory?.type != optionType) {
                                        categoryId = null
                                    }
                                }
                            },
                            index = index, count = options.size,
                            label = { Text(label) },
                        )
                    }
                }
                if (!isSkipped && type == null) {
                    Text(
                        text = "请先选择支出或收入方向",
                        style = OmniTypographyTokens.caption,
                        color = warningColor(),
                    )
                }

                // 分类与账户分段选择卡（对齐 M3E 20dp/4dp 分段样式，去分割线）
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(OmniSpacingTokens.intraGroupSpacing),
                ) {
                    Surface(
                        onClick = { showCategoryPicker = true },
                        shape = segmentedItemShape(0, 1),
                        color = listItemContainerColor(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("分类", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (selectedCategory != null) {
                                    val info = categories.displayInfo(selectedCategory.id)
                                    val colors = categoryBadgeColors(info.iconKey)
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(colors.container),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = getCategoryIcon(info.iconKey),
                                            contentDescription = null,
                                            tint = colors.content,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    Text(
                                        text = info.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                } else {
                                    Text(
                                        text = "待分类",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = warningColor(),
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = { showAccountPicker = true },
                        enabled = accounts.isNotEmpty(),
                        shape = segmentedItemShape(1, 1),
                        color = listItemContainerColor(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("账户", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = selectedAccount?.name ?: "未匹配账户",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selectedAccount == null) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selectedAccount == null) {
                                        warningColor()
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = Icons.Default.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                OmniTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = "备注",
                    placeholder = "填写备注信息",
                )

                // 开关分段选项卡
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(OmniSpacingTokens.intraGroupSpacing),
                ) {
                    Surface(
                        shape = segmentedItemShape(0, 1),
                        color = listItemContainerColor(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("跳过不导入", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            }
                            OmniExpressiveSwitch(
                                checked = isSkipped,
                                onCheckedChange = { skipped ->
                                    isExcluded = decision.withSkipped(skipped).isExcluded
                                    isSkipped = skipped
                                },
                            )
                        }
                    }

                    Surface(
                        shape = segmentedItemShape(1, 1),
                        color = listItemContainerColor(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("不计收支", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            }
                            OmniExpressiveSwitch(
                                checked = decision.isExcluded,
                                onCheckedChange = { isExcluded = it },
                            )
                        }
                    }
                }

                // 一键设为自动规则
                val ruleBadge = semanticBadgeColors(SemanticBadgeType.PLANNING)
                val keywordSeed = item.raw.counterparty?.takeIf(String::isNotBlank)
                    ?: note.trim().takeIf(String::isNotBlank)
                    ?: item.raw.note?.takeIf(String::isNotBlank)
                if (keywordSeed != null) {
                    val conditionType = if (!item.raw.counterparty.isNullOrBlank()) {
                        RuleConditionType.COUNTERPARTY_CONTAINS
                    } else {
                        RuleConditionType.NOTE_CONTAINS
                    }
                    val actionType = when {
                        isSkipped -> RuleActionType.EXCLUDE
                        isExcluded -> RuleActionType.SET_EXCLUDED
                        else -> RuleActionType.SET_CATEGORY
                    }
                    val ruleNameSeed = when (actionType) {
                        RuleActionType.EXCLUDE -> "排除 $keywordSeed"
                        RuleActionType.SET_EXCLUDED -> "$keywordSeed 不计收支"
                        RuleActionType.SET_CATEGORY -> "$keywordSeed 自动归类"
                    }
                    Surface(
                        onClick = {
                            onDismiss()
                            onCreateRule(
                                RuleDraft(
                                    name = ruleNameSeed.take(24),
                                    conditionType = conditionType,
                                    conditionValue = keywordSeed,
                                    actionType = actionType,
                                    actionValue = if (actionType == RuleActionType.SET_CATEGORY) {
                                        categoryId.orEmpty()
                                    } else {
                                        ""
                                    },
                                ),
                            )
                        },
                        shape = OmniShapeTokens.medium,
                        color = ruleBadge.container.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoFixHigh,
                                contentDescription = null,
                                tint = ruleBadge.content,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "设为自动规则",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ruleBadge.content,
                                )
                                Text(
                                    text = "按「$keywordSeed」下次导入自动应用，并立即生效到本次预览",
                                    style = OmniTypographyTokens.caption,
                                    color = ruleBadge.content.copy(alpha = 0.85f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = ruleBadge.content,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCategoryPicker) {
        CategoryPickerSheet(
            title = "选择分类",
            categories = categories,
            selectedCategoryId = categoryId,
            initialType = type ?: TransactionType.EXPENSE,
            onDismiss = { showCategoryPicker = false },
            onSelected = { pickedId, pickedType ->
                categoryId = pickedId
                type = pickedType
                showCategoryPicker = false
            },
        )
    }

    if (showAccountPicker) {
        AccountPickerSheet(
            title = "选择账户",
            accounts = accounts,
            selectedAccountId = accountId,
            roles = roles,
            onDismiss = { showAccountPicker = false },
            onSelectAccount = { account ->
                accountId = account.id
                showAccountPicker = false
            },
        )
    }
}

/**
 * 导入日期范围筛选抽屉：默认收折在顶部摘要卡的紧凑胶囊里，需要按日期截取导入时再打开。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportDateFilterSheet(
    filter: ImportDateFilterState,
    bounds: Pair<LocalDate, LocalDate>?,
    onDismiss: () -> Unit,
    onApply: (ImportDateFilterState) -> Unit,
) {
    var enabled by remember(filter) { mutableStateOf(filter.enabled) }
    var start by remember(filter) { mutableStateOf(filter.start) }
    var end by remember(filter) { mutableStateOf(filter.end) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    OmniSheetScaffold(
        title = "按日期范围筛选",
        onDismiss = onDismiss,
        saveText = "应用",
        onSave = {
            onApply(
                ImportDateFilterState(
                    enabled = enabled,
                    start = minOf(start, end),
                    end = maxOf(start, end),
                ),
            )
            onDismiss()
        },
        trailingAction = bounds?.let { (minDate, maxDate) ->
            {
                TextButton(
                    onClick = {
                        enabled = false
                        start = minDate
                        end = maxDate
                    },
                    shape = OmniShapeTokens.button,
                ) {
                    Text("全区间")
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = OmniShapeTokens.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "启用日期范围筛选",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "仅预览并入账起止日期内的明细",
                            style = OmniTypographyTokens.caption,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OmniExpressiveSwitch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                    )
                }
            }

            if (enabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DateRangeFieldCard(
                        label = "开始日期",
                        date = start,
                        onClick = { pickingStart = true },
                        modifier = Modifier.weight(1f),
                    )
                    DateRangeFieldCard(
                        label = "结束日期",
                        date = end,
                        onClick = { pickingEnd = true },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    if (pickingStart) {
        OmniDatePickerDialog(
            initialDate = start,
            onDateSelected = {
                start = it
                if (end < it) end = it
            },
            onDismissRequest = { pickingStart = false },
        )
    }
    if (pickingEnd) {
        OmniDatePickerDialog(
            initialDate = end,
            onDateSelected = {
                end = it
                if (start > it) start = it
            },
            onDismissRequest = { pickingEnd = false },
        )
    }
}

@Composable
private fun DateRangeFieldCard(
    label: String,
    date: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = OmniShapeTokens.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Column {
                Text(label, style = OmniTypographyTokens.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = formatIsoDate(date),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

internal fun formatIsoDate(date: LocalDate): String {
    val m = date.monthNumber.toString().padStart(2, '0')
    val d = date.dayOfMonth.toString().padStart(2, '0')
    return "${date.year}-$m-$d"
}

/**
 * 整组批量操作工作台：使用分段设置行承载整组归类、改账户、跳过/恢复与自动规则。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportGroupActionSheet(
    group: ImportItemGroup,
    displayLabel: String,
    categories: List<Category>,
    canPickAccount: Boolean,
    canCreateRule: Boolean,
    ruleKeywordPreview: String,
    onDismiss: () -> Unit,
    onPickCategory: () -> Unit,
    onPickAccount: () -> Unit,
    onToggleGroupInclude: (include: Boolean) -> Unit,
    onCreateRule: () -> Unit,
) {
    val includedCount = group.items.count { !it.isSkipped }
    val totalCount = group.items.size
    val activeCategories = group.items.filterNot { it.isSkipped }.mapTo(mutableSetOf()) { it.categoryId }
    val categorySummary = when {
        includedCount == 0 -> "整组已跳过"
        activeCategories.size == 1 && activeCategories.first() != null ->
            "当前已归「${categories.displayInfo(activeCategories.first()).name}」"
        activeCategories.contains(null) -> "包含待分类明细，点击整组快速归类"
        else -> "当前包含 ${activeCategories.size} 种分类"
    }

    OmniSheetScaffold(
        title = displayLabel,
        onDismiss = onDismiss,
    ) {
        // 组汇总胶囊条
        Surface(
            shape = OmniShapeTokens.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (includedCount == totalCount) {
                        "共 $totalCount 笔"
                    } else {
                        "已纳入 $includedCount / $totalCount 笔"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (group.expenseTotal.minor != 0L) {
                    Text(
                        text = "支 ${group.expenseTotal.asCompactRmb()}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = expenseColor(),
                    )
                }
                if (group.incomeTotal.minor != 0L) {
                    Text(
                        text = "收 ${group.incomeTotal.asCompactRmb()}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = incomeColor(),
                    )
                }
            }
        }

        OmniSettingsGroup {
            item {
                OmniSettingsRow(
                    title = "整组设置分类",
                    subtitle = categorySummary,
                    icon = Icons.Default.Category,
                    badgeType = SemanticBadgeType.CATEGORY,
                    onClick = onPickCategory,
                    trailing = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                )
            }
            if (canPickAccount) {
                item {
                    OmniSettingsRow(
                        title = "整组切换账户",
                        subtitle = "将本组明细统一归属到指定入账账户",
                        icon = Icons.Default.AccountBalanceWallet,
                        badgeType = SemanticBadgeType.FINANCIAL,
                        onClick = onPickAccount,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }
            }
            if (includedCount > 0) {
                item {
                    OmniSettingsRow(
                        title = "整组跳过不导入",
                        subtitle = "本次入账将忽略本组全部 $totalCount 笔明细",
                        icon = Icons.Default.RemoveCircleOutline,
                        badgeType = SemanticBadgeType.SYSTEM,
                        onClick = { onToggleGroupInclude(false) },
                    )
                }
            }
            if (includedCount < totalCount) {
                item {
                    OmniSettingsRow(
                        title = "整组恢复导入",
                        subtitle = "将本组全部 $totalCount 笔明细重新纳入本次入账",
                        icon = Icons.Default.CheckCircleOutline,
                        badgeType = SemanticBadgeType.IMPORT_EXPORT,
                        onClick = { onToggleGroupInclude(true) },
                    )
                }
            }
            if (canCreateRule) {
                item {
                    OmniSettingsRow(
                        title = "设为自动规则",
                        subtitle = "按「$ruleKeywordPreview」自动归类或排除，立即生效到本次预览",
                        icon = Icons.Default.AutoFixHigh,
                        badgeType = SemanticBadgeType.PLANNING,
                        onClick = onCreateRule,
                        trailing = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }
            }
        }
    }
}
