package com.omniflow.android.ui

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.omniflow.android.ui.designsystem.components.OmniDatePickerDialog
import com.omniflow.android.ui.designsystem.components.OmniExpressiveSwitch
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType
import com.omniflow.android.ui.designsystem.tokens.categoryBadgeColors
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.android.ui.designsystem.tokens.semanticBadgeColors
import com.omniflow.android.ui.feature.rule.RuleDraft
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.ImportDuplicateStatus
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
) {
    val isConfirmedDuplicate = item.duplicateStatus == ImportDuplicateStatus.CONFIRMED
    var type by remember(item.id) { mutableStateOf(item.type ?: TransactionType.EXPENSE) }
    var categoryId by remember(item.id) { mutableStateOf(item.categoryId) }
    var accountId by remember(item.id) { mutableStateOf(item.accountId) }
    var note by remember(item.id) { mutableStateOf(item.note.orEmpty()) }
    var isExcluded by remember(item.id) { mutableStateOf(item.isExcluded) }
    var isSkipped by remember(item.id) { mutableStateOf(item.isSkipped) }

    var showCategoryPicker by remember { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }

    val selectedCategory = categories.firstOrNull { it.id == categoryId }
    val selectedAccount = accounts.firstOrNull { it.id == accountId }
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
        onSave = if (isConfirmedDuplicate) {
            null
        } else {
            {
                onSave(type, categoryId, accountId, note.trim(), isExcluded, isSkipped)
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
                shape = RoundedCornerShape(18.dp),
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
                            style = OmniText.caption,
                            color = mutedContent(),
                        )
                        item.raw.sourceCategory?.takeIf(String::isNotBlank)?.let { sourceCat ->
                            Text(
                                text = "账单分类：$sourceCat",
                                style = OmniText.caption,
                                color = mutedContent(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (isConfirmedDuplicate) {
                        Text(
                            text = "该笔交易与账本中已有记录重复，默认跳过且不可入账。",
                            style = OmniText.caption,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            if (!isConfirmedDuplicate) {
                // 收支类型
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp),
                ) {
                    val options = listOf(TransactionType.EXPENSE to "支出", TransactionType.INCOME to "收入")
                    options.forEachIndexed { index, (optionType, label) ->
                        SegmentedButton(
                            selected = type == optionType,
                            onClick = {
                                if (type != optionType) {
                                    type = optionType
                                    if (selectedCategory?.type != optionType) {
                                        categoryId = null
                                    }
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                            label = { Text(label) },
                        )
                    }
                }

                // 分类与账户选择卡
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showCategoryPicker = true }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("分类", style = MaterialTheme.typography.bodyMedium, color = mutedContent())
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
                                        color = MaterialTheme.colorScheme.error,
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

                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )

                        Box {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = accounts.isNotEmpty()) { showAccountMenu = true }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("账户", style = MaterialTheme.typography.bodyMedium, color = mutedContent())
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = selectedAccount?.name ?: "未匹配账户",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = if (selectedAccount == null) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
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
                            }
                            DropdownMenu(
                                expanded = showAccountMenu,
                                onDismissRequest = { showAccountMenu = false },
                            ) {
                                accounts.forEach { account ->
                                    DropdownMenuItem(
                                        text = { Text(account.name) },
                                        onClick = {
                                            accountId = account.id
                                            showAccountMenu = false
                                        },
                                    )
                                }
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

                // 开关选项卡
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("跳过不导入", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("开启后本次入账会忽略这笔明细", style = OmniText.caption, color = mutedContent())
                            }
                            OmniExpressiveSwitch(
                                checked = isSkipped,
                                onCheckedChange = { isSkipped = it },
                            )
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("不计收支", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("入账但排除在首页与统计收支外", style = OmniText.caption, color = mutedContent())
                            }
                            OmniExpressiveSwitch(
                                checked = isExcluded,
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
                        shape = RoundedCornerShape(16.dp),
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
                                    style = OmniText.caption,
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
            initialType = type,
            onDismiss = { showCategoryPicker = false },
            onSelected = { pickedId, pickedType ->
                categoryId = pickedId
                type = pickedType
                showCategoryPicker = false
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
                shape = RoundedCornerShape(16.dp),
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
                            style = OmniText.caption,
                            color = mutedContent(),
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
        shape = RoundedCornerShape(16.dp),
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
                Text(label, style = OmniText.caption, color = mutedContent())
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
