package com.omniflow.android.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType
import com.omniflow.android.ui.designsystem.tokens.listItemContainerColor
import com.omniflow.android.ui.designsystem.tokens.semanticBadgeColors
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.ImportCategoryOrigin
import com.omniflow.core.domain.model.ImportDuplicateStatus
import com.omniflow.core.domain.model.ImportGroupMode
import com.omniflow.core.domain.model.ImportItemGroup
import com.omniflow.core.domain.model.ImportPreviewItem
import com.omniflow.core.domain.model.ImportPreviewState
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.dateOrNull
import com.omniflow.core.domain.model.hourMinuteText
import kotlinx.datetime.LocalDate

/**
 * 顶部 M3 Expressive 汇总卡片：
 * 三列等宽核心指标（待入账笔数 / 总支出 / 总收入）+ 账户/日期筛选紧凑信息条 + AI 提示条。
 */
@Composable
internal fun ImportSummaryCard(
    preview: ImportPreviewState,
    accountLabel: String,
    accountMissing: Boolean,
    canPickAccount: Boolean,
    dateFilter: ImportDateFilterState?,
    isImporting: Boolean,
    onPickAccount: () -> Unit,
    onOpenDateFilter: () -> Unit,
    onResuggest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = OmniSpacingTokens.pageHorizontal),
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 三列等宽汇总数字，采用 tnum 等宽自适应字号，防止大额互相挤压遮挡
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ImportMetricColumn(
                    label = "待入账",
                    value = "${preview.importableCount} 笔",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.85f),
                )
                ImportMetricColumn(
                    label = "总支出",
                    value = preview.expenseTotal.asRmb(),
                    valueColor = expenseColor(),
                    modifier = Modifier.weight(1.1f),
                )
                ImportMetricColumn(
                    label = "总收入",
                    value = preview.incomeTotal.asRmb(),
                    valueColor = incomeColor(),
                    modifier = Modifier.weight(1.05f),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            // 账户选择胶囊 + 日期筛选触发胶囊
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    onClick = onPickAccount,
                    enabled = canPickAccount,
                    shape = OmniShapeTokens.button,
                    color = if (accountMissing) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = "切换账户",
                            modifier = Modifier.size(14.dp),
                            tint = if (accountMissing) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                        Text(
                            text = accountLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = if (accountMissing) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (canPickAccount) {
                            Icon(
                                imageVector = Icons.Default.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = if (accountMissing) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.weight(1f))

                dateFilter?.let { filter ->
                    val label = if (filter.enabled) {
                        formatCompactDateSpan(filter.start, filter.end)
                    } else {
                        "全部日期"
                    }
                    Surface(
                        onClick = onOpenDateFilter,
                        shape = OmniShapeTokens.button,
                        color = if (filter.enabled) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.DateRange,
                                contentDescription = "按日期筛选",
                                modifier = Modifier.size(14.dp),
                                tint = if (filter.enabled) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = if (filter.enabled) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // AI 建议提示或失败重试条（仅在存在时展示，不占多余空行）
            if (preview.aiSuggestedCount > 0 || preview.suggestionError != null) {
                val isError = preview.suggestionError != null
                val aiBadge = semanticBadgeColors(SemanticBadgeType.AI)
                Surface(
                    shape = OmniShapeTokens.mediumSmall,
                    color = if (isError) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                    } else {
                        aiBadge.container.copy(alpha = 0.45f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = preview.suggestionError
                                ?: "AI 已建议 ${preview.aiSuggestedCount} 笔分类，入账前请抽查确认",
                            style = OmniText.caption,
                            color = if (isError) MaterialTheme.colorScheme.onErrorContainer else aiBadge.content,
                            modifier = Modifier.weight(1f),
                        )
                        if (isError) {
                            TextButton(
                                onClick = onResuggest,
                                enabled = !isImporting,
                                shape = OmniShapeTokens.button,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp),
                            ) {
                                Text("重试", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportMetricColumn(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label,
            style = OmniText.caption,
            color = mutedContent(),
            maxLines = 1,
        )
        Text(
            text = value,
            style = adaptiveSummaryAmountStyle(value.length),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun adaptiveSummaryAmountStyle(length: Int): TextStyle = MaterialTheme.typography.titleMedium.copy(
    fontWeight = FontWeight.Bold,
    fontSize = when {
        length <= 8 -> 17.sp
        length <= 10 -> 15.sp
        length <= 12 -> 13.5.sp
        else -> 12.sp
    },
    lineHeight = 22.sp,
    fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
)

/**
 * 单行横向滚动筛选栏：清晰展示各分桶实时计数，告别多行堆叠占屏。
 */
@Composable
internal fun ImportFilterBar(
    selected: ImportFilter,
    counts: Map<ImportFilter, Int>,
    onSelect: (ImportFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleFilters = remember(selected, counts) {
        ImportFilter.entries.filter { filter ->
            val count = counts[filter] ?: 0
            filter == ImportFilter.IMPORTABLE || filter == selected || count > 0
        }
    }
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = OmniSpacingTokens.pageHorizontal),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(visibleFilters, key = { it.name }) { filter ->
            val count = counts[filter] ?: 0
            val isPendingAlert = filter == ImportFilter.PENDING && count > 0
            FilterChip(
                selected = selected == filter,
                onClick = { onSelect(filter) },
                label = {
                    Text(
                        text = "${filter.label} $count",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected == filter) FontWeight.SemiBold else FontWeight.Medium,
                    )
                },
                colors = if (isPendingAlert && selected != filter) {
                    FilterChipDefaults.filterChipColors(
                        labelColor = MaterialTheme.colorScheme.error,
                    )
                } else {
                    FilterChipDefaults.filterChipColors()
                },
            )
        }
    }
}

/**
 * 分组维度切换与全量折叠控制条。
 */
@Composable
internal fun ImportGroupToolbar(
    mode: ImportGroupMode,
    sourceGroupingAvailable: Boolean,
    allCollapsed: Boolean,
    hasGroups: Boolean,
    onMode: (ImportGroupMode) -> Unit,
    onToggleCollapseAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = OmniSpacingTokens.pageHorizontal),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (sourceGroupingAvailable) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp),
            ) {
                val options = listOf(
                    ImportGroupMode.SOURCE to "按分类 / 商户",
                    ImportGroupMode.DATE to "按日期",
                )
                options.forEachIndexed { index, (groupMode, label) ->
                    SegmentedButton(
                        selected = mode == groupMode,
                        onClick = { onMode(groupMode) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        } else {
            Text(
                text = "按日期分组",
                style = MaterialTheme.typography.labelLarge,
                color = mutedContent(),
                modifier = Modifier.weight(1f),
            )
        }

        if (hasGroups) {
            TextButton(
                onClick = onToggleCollapseAll,
                shape = OmniShapeTokens.button,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Icon(
                    imageVector = if (allCollapsed) Icons.Default.UnfoldMore else Icons.Default.UnfoldLess,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (allCollapsed) "展开全部" else "收起全部",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

/**
 * M3E 分段组头：
 * - 左侧三态 Checkbox：一眼看清全选/部分选/全跳过，一键实现整组排除或整组导入；
 * - 中间组标题、条数、归类状态及收支小计；
 * - 右侧胶囊形「归类」按钮 + 更多菜单（整组跳过/导入、设为自动规则）+ 折叠箭头。
 */
@Composable
internal fun ImportGroupHeader(
    group: ImportItemGroup,
    mode: ImportGroupMode,
    categories: List<Category>,
    collapsed: Boolean,
    readOnly: Boolean,
    canCreateRule: Boolean,
    canPickAccount: Boolean,
    onToggleCollapse: () -> Unit,
    onToggleGroupInclude: (include: Boolean) -> Unit,
    onPickCategory: () -> Unit,
    onPickAccount: () -> Unit,
    onCreateRule: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = if (mode == ImportGroupMode.DATE) {
        group.dateOrNull()?.displayName() ?: group.label
    } else {
        group.label
    }
    val includedCount = group.items.count { !it.isSkipped }
    val totalCount = group.items.size
    val triState = when {
        includedCount == 0 -> ToggleableState.Off
        includedCount == totalCount -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
    val activeCategories = group.items.filterNot { it.isSkipped }.mapTo(mutableSetOf()) { it.categoryId }
    val assignmentText = when {
        includedCount == 0 -> "整组已跳过"
        activeCategories.size == 1 && activeCategories.first() != null ->
            "已归「${categories.displayInfo(activeCategories.first()).name}」"
        activeCategories.size == 1 -> "待分类"
        activeCategories.contains(null) -> "含待分类"
        else -> "${activeCategories.size} 种分类"
    }
    val assignmentIsWarning = includedCount > 0 && activeCategories.contains(null)

    var showMenu by remember { mutableStateOf(false) }

    val shape: Shape = if (collapsed || group.items.isEmpty()) {
        RoundedCornerShape(OmniShapeTokens.listItemOuterRadius)
    } else {
        RoundedCornerShape(
            topStart = OmniShapeTokens.listItemOuterRadius,
            topEnd = OmniShapeTokens.listItemOuterRadius,
            bottomStart = OmniShapeTokens.listItemInnerRadius,
            bottomEnd = OmniShapeTokens.listItemInnerRadius,
        )
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = OmniSpacingTokens.pageHorizontal),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        onClick = onToggleCollapse,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // 第一行：三态勾选 + 组标题与笔数 + 胶囊归类按钮 + 更多菜单 + 折叠箭头
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (readOnly) 14.dp else 4.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!readOnly) {
                    TriStateCheckbox(
                        state = triState,
                        onClick = {
                            // 全选态点击 -> 整组跳过；未选或部分选态点击 -> 整组纳入导入
                            onToggleGroupInclude(triState != ToggleableState.On)
                        },
                    )
                }

                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (includedCount == 0 && !readOnly) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                        Text(
                            text = if (includedCount == totalCount || readOnly) {
                                "${totalCount}笔"
                            } else {
                                "$includedCount/$totalCount"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }

                if (!readOnly) {
                    Spacer(Modifier.width(6.dp))
                    FilledTonalButton(
                        onClick = onPickCategory,
                        shape = OmniShapeTokens.button,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(30.dp),
                    ) {
                        Text(
                            text = "归类",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "整组更多操作",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("整组归类") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Category,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onPickCategory()
                                },
                            )
                            if (canPickAccount) {
                                DropdownMenuItem(
                                    text = { Text("整组改账户") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.AccountBalanceWallet,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onPickAccount()
                                    },
                                )
                            }
                            if (includedCount > 0) {
                                DropdownMenuItem(
                                    text = { Text("整组跳过") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.RemoveCircleOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onToggleGroupInclude(false)
                                    },
                                )
                            }
                            if (includedCount < totalCount) {
                                DropdownMenuItem(
                                    text = { Text("整组导入") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircleOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onToggleGroupInclude(true)
                                    },
                                )
                            }
                            if (canCreateRule) {
                                DropdownMenuItem(
                                    text = { Text("设为自动规则") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.AutoFixHigh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                    onClick = {
                                        showMenu = false
                                        onCreateRule()
                                    },
                                )
                            }
                        }
                    }
                }

                Icon(
                    imageVector = if (collapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                    contentDescription = if (collapsed) "展开" else "收起",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 第二行：独占整行宽度展示归类状态与收支小计，即使大额双向收支也绝不挤压
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = if (readOnly) 14.dp else 52.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = assignmentText,
                    style = OmniText.caption,
                    color = if (assignmentIsWarning) {
                        MaterialTheme.colorScheme.error
                    } else {
                        mutedContent()
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (group.expenseTotal.minor != 0L) {
                    Text(
                        text = "支 ${group.expenseTotal.asCompactRmb()}",
                        style = OmniText.caption.copy(
                            fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                        ),
                        color = expenseColor(),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                if (group.incomeTotal.minor != 0L) {
                    Text(
                        text = "收 ${group.incomeTotal.asCompactRmb()}",
                        style = OmniText.caption.copy(
                            fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                        ),
                        color = incomeColor(),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * 导入预览专用明细行（M3E 分段列表项）：
 * - 左侧 Checkbox 取代原 64dp「排除/加回」文字按钮，把横向空间全部释放给标题、备注与大额金额；
 * - 右侧金额采用 tnum 自适应字号，并在次行展示时间与详情入口，即使百万级金额也不遮挡不截断；
 * - 点击行主体直接快选分类，点次行「⋯」或长按行打开完整详情与「设为自动规则」。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ImportPreviewItemRow(
    item: ImportPreviewItem,
    categories: List<Category>,
    isLastInGroup: Boolean,
    readOnly: Boolean,
    onPickCategory: () -> Unit,
    onOpenDetail: () -> Unit,
    onToggleInclude: (include: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val info = categories.displayInfo(item.categoryId)
    val dimmed = item.isSkipped
    val alpha = if (dimmed) 0.45f else 1f
    val description = remember(item.note, item.raw.counterparty, item.raw.note) {
        val noteText = item.note?.trim()?.takeIf(String::isNotEmpty) ?: item.raw.note?.trim()
        val party = item.raw.counterparty?.trim()?.takeIf(String::isNotEmpty)
        when {
            noteText != null && party != null && !noteText.contains(party, ignoreCase = true) -> "$party · $noteText"
            noteText != null -> noteText
            party != null -> party
            else -> null
        }
    }
    val statusBadge = when {
        item.duplicateStatus == ImportDuplicateStatus.CONFIRMED -> "已存在"
        item.duplicateStatus == ImportDuplicateStatus.SUSPECTED -> "疑似重复"
        item.isExcluded -> "不计收支"
        else -> null
    }

    val shape = RoundedCornerShape(
        topStart = OmniShapeTokens.listItemInnerRadius,
        topEnd = OmniShapeTokens.listItemInnerRadius,
        bottomStart = if (isLastInGroup) OmniShapeTokens.listItemOuterRadius else OmniShapeTokens.listItemInnerRadius,
        bottomEnd = if (isLastInGroup) OmniShapeTokens.listItemOuterRadius else OmniShapeTokens.listItemInnerRadius,
    )

    Surface(
        shape = shape,
        color = listItemContainerColor(),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = OmniSpacingTokens.pageHorizontal),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = if (readOnly) onOpenDetail else onPickCategory,
                    onLongClick = onOpenDetail,
                )
                .padding(
                    start = if (readOnly) 14.dp else 4.dp,
                    end = 12.dp,
                    top = 10.dp,
                    bottom = 10.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!readOnly) {
                Checkbox(
                    checked = !item.isSkipped,
                    onCheckedChange = onToggleInclude,
                )
            }

            CategoryIcon(info.iconKey, dimmed = dimmed, size = 36)
            Spacer(Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (item.categoryId == null) {
                        InlinePillBadge(
                            text = "待分类",
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = alpha),
                            contentColor = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = alpha),
                        )
                    } else {
                        Text(
                            text = info.name,
                            style = OmniText.bodyRow.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }

                    when (item.categoryOrigin) {
                        ImportCategoryOrigin.AI -> {
                            val aiColors = semanticBadgeColors(SemanticBadgeType.AI)
                            InlinePillBadge(
                                text = "AI",
                                containerColor = aiColors.container.copy(alpha = alpha),
                                contentColor = aiColors.content.copy(alpha = alpha),
                            )
                        }
                        ImportCategoryOrigin.RULE -> {
                            val ruleColors = semanticBadgeColors(SemanticBadgeType.PLANNING)
                            InlinePillBadge(
                                text = "规则",
                                containerColor = ruleColors.container.copy(alpha = alpha),
                                contentColor = ruleColors.content.copy(alpha = alpha),
                            )
                        }
                        else -> Unit
                    }

                    statusBadge?.let { badge ->
                        InlinePillBadge(
                            text = badge,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = alpha),
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                        )
                    }
                }

                description?.let { desc ->
                    Text(
                        text = desc,
                        style = OmniText.caption,
                        color = mutedContent().copy(alpha = alpha),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            // 右侧列：上行自适应等宽金额，下行时间 + 详情入口（不占用额外水平宽度）
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ImportRowAmountText(
                    amount = item.raw.amount,
                    type = item.type,
                    dimmed = dimmed,
                    strikeThrough = item.isSkipped,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = item.raw.occurredAt.hourMinuteText(),
                        style = OmniText.caption,
                        color = mutedContent().copy(alpha = alpha),
                    )
                    if (!readOnly) {
                        Surface(
                            onClick = onOpenDetail,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(22.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.MoreHoriz,
                                    contentDescription = "编辑明细与规则",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportRowAmountText(
    amount: Money,
    type: TransactionType?,
    dimmed: Boolean,
    strikeThrough: Boolean,
) {
    val alpha = if (dimmed) 0.45f else 1f
    val sign = when (type) {
        TransactionType.EXPENSE -> "-"
        TransactionType.INCOME -> "+"
        null -> ""
    }
    val text = "$sign${amount.asPlainAmount()}"
    val fontSize = when {
        text.length <= 8 -> 17.sp
        text.length <= 10 -> 15.5.sp
        text.length <= 12 -> 14.sp
        else -> 13.sp
    }
    Text(
        text = text,
        color = amountColor(type).copy(alpha = alpha),
        style = MaterialTheme.typography.titleMedium.copy(
            fontSize = fontSize,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
            textDecoration = if (strikeThrough) TextDecoration.LineThrough else TextDecoration.None,
        ),
        maxLines = 1,
        softWrap = false,
        textAlign = TextAlign.End,
    )
}

@Composable
private fun InlinePillBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(shape = CircleShape, color = containerColor) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
            color = contentColor,
            maxLines = 1,
        )
    }
}

/**
 * 全宽贴底确认栏：胶囊按钮 + 状态汇总（有待分类时点击直达「待分类」分桶）。
 */
@Composable
internal fun ImportActionBar(
    preview: ImportPreviewState,
    state: MoreUiState,
    onJumpToPending: () -> Unit,
    onCancel: () -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            if (state.isImporting) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    text = "正在入账，请稍候…",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            state.error?.let { error ->
                Text(
                    text = error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (preview.pendingCount > 0) {
                        Surface(
                            onClick = onJumpToPending,
                            shape = OmniShapeTokens.small,
                            color = Color.Transparent,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "还有 ${preview.pendingCount} 笔待分类",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "查看待分类",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    } else {
                        Text(
                            text = if (preview.importableCount > 0) "全部已归类" else "未选择入账明细",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                    if (preview.skippedCount > 0) {
                        Text(
                            text = "已跳过 ${preview.skippedCount} 笔",
                            style = OmniText.caption,
                            color = mutedContent(),
                            maxLines = 1,
                        )
                    }
                }

                OutlinedButton(
                    onClick = onCancel,
                    shape = OmniShapeTokens.button,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.height(42.dp),
                ) {
                    Text("取消")
                }

                Button(
                    onClick = onCommit,
                    enabled = preview.isReadyToCommit && !state.isImporting && preview.importableCount > 0,
                    shape = OmniShapeTokens.button,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 0.dp),
                    modifier = Modifier.height(42.dp),
                ) {
                    Text(
                        text = if (preview.importableCount > 0) "入账 ${preview.importableCount} 笔" else "确认入账",
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

internal fun emptyMessage(filter: ImportFilter): String = when (filter) {
    ImportFilter.IMPORTABLE -> "没有待导入的明细"
    ImportFilter.PENDING -> "所有待导入明细均已归类"
    ImportFilter.SKIPPED -> "没有已跳过的明细"
    ImportFilter.SUSPECTED -> "没有疑似重复的明细"
    ImportFilter.NEUTRAL -> "没有不计收支的明细"
    ImportFilter.EXISTING -> "没有已存在的明细"
}

internal data class CategoryDisplayInfo(val name: String, val iconKey: String?)

/** 分类显示名统一用「一级分类 - 二级分类」，图标取一级分类的。 */
internal fun List<Category>.displayInfo(categoryId: String?): CategoryDisplayInfo {
    val category = firstOrNull { it.id == categoryId } ?: return CategoryDisplayInfo("待分类", null)
    val primary = category.parentId?.let { parentId -> firstOrNull { it.id == parentId } } ?: category
    val name = if (primary.id == category.id) category.name else "${primary.name} - ${category.name}"
    return CategoryDisplayInfo(name, primary.iconKey ?: category.iconKey)
}

private fun formatCompactDateSpan(start: LocalDate, end: LocalDate): String =
    if (start.year == end.year) {
        "${start.monthNumber}/${start.dayOfMonth} - ${end.monthNumber}/${end.dayOfMonth}"
    } else {
        "${start.year}/${start.monthNumber}/${start.dayOfMonth} - ${end.year}/${end.monthNumber}/${end.dayOfMonth}"
    }
