package com.omniflow.android.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniflow.android.ui.designsystem.components.OmniBarSegment
import com.omniflow.android.ui.designsystem.components.OmniExpressiveSwitch
import com.omniflow.android.ui.designsystem.components.OmniProgressRing
import com.omniflow.android.ui.designsystem.components.OmniSegmentBar
import com.omniflow.android.ui.designsystem.tokens.LocalOmniHapticEnabled
import com.omniflow.android.ui.designsystem.tokens.OmniColorTokens
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType
import com.omniflow.android.ui.designsystem.tokens.listItemContainerColor
import com.omniflow.android.ui.designsystem.tokens.semanticBadgeColors
import com.omniflow.android.ui.designsystem.tokens.warningColor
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/**
 * 柔和琥珀警告色对（用于「待分类」「缺账户」「疑似重复」），与「总支出」的珊瑚红彻底区隔。
 */
internal data class WarningSurfaceColors(
    val container: Color,
    val content: Color,
)

@Composable
internal fun warningSurfaceColors(): WarningSurfaceColors {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (isDark) {
        WarningSurfaceColors(
            container = Color(0xFF423214),
            content = OmniColorTokens.WarningDark,
        )
    } else {
        WarningSurfaceColors(
            container = Color(0xFFFEF3D6),
            content = OmniColorTokens.WarningLight,
        )
    }
}

/**
 * 预览页内重新运行 AI 分类时的置顶 M3 Expressive 实时进度条。
 */
@Composable
internal fun ImportAiResuggestBanner(
    modifier: Modifier = Modifier,
) {
    val aiBadge = semanticBadgeColors(SemanticBadgeType.AI)
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            elapsedSeconds++
        }
    }
    val pulse = rememberInfiniteTransition(label = "ai-resuggest-pulse")
    val iconScale by pulse.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ai-icon-scale",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = OmniShapeTokens.medium,
        color = aiBadge.container.copy(alpha = 0.72f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = aiBadge.content,
                    modifier = Modifier
                        .size(18.dp)
                        .scale(iconScale),
                )
                Text(
                    text = if (elapsedSeconds > 0) {
                        "AI 正在重新分析并推荐分类… ${elapsedSeconds}s"
                    } else {
                        "AI 正在重新分析并推荐分类…"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                    ),
                    fontWeight = FontWeight.SemiBold,
                    color = aiBadge.content,
                    modifier = Modifier.weight(1f),
                )
            }
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = aiBadge.content,
                trackColor = aiBadge.content.copy(alpha = 0.16f),
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

/**
 * 顶部 M3 Expressive Hero 准备度总览卡片：
 * - 上层：大号表现力待入账计数 + 收支等宽汇总 + 环形准备度仪表 + 收支构成条；
 * - 中层：双 52dp 大触控 Tonal 配置块（入账账户 / 日期范围），去分割线；
 * - 下层：可点击 AI 建议抽查横幅或失败重试条。
 */
@Composable
internal fun ImportSummaryCard(
    preview: ImportPreviewState,
    accountLabel: String,
    accountMissing: Boolean,
    canPickAccount: Boolean,
    ownerRoleName: String?,
    dateFilter: ImportDateFilterState?,
    updateAccountBalances: Boolean,
    isBusy: Boolean,
    onPickAccount: () -> Unit,
    onOpenDateFilter: () -> Unit,
    onToggleUpdateAccountBalances: (Boolean) -> Unit,
    onReviewAi: () -> Unit,
    onResuggest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val warningColors = warningSurfaceColors()
    val readinessProgress = if (preview.importableCount == 0) {
        0f
    } else {
        preview.readyCount.toFloat() / preview.importableCount.toFloat()
    }
    val allReady = preview.isReadyToCommit && preview.importableCount > 0
    val ringColor by animateColorAsState(
        targetValue = when {
            allReady -> incomeColor()
            preview.pendingCount > 0 || preview.missingAccountCount > 0 -> warningColor()
            else -> MaterialTheme.colorScheme.primary
        },
        label = "import-readiness-ring-color",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = OmniSpacingTokens.pageHorizontal),
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 第一层：Hero 计数 + 收支汇总 + 准备度圆环
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${preview.importableCount}",
                            style = OmniTypographyTokens.amountHero,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Text(
                            text = "笔待入账",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = mutedContent(),
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val expenseText = preview.expenseTotal.asRmb()
                        val incomeText = preview.incomeTotal.asRmb()
                        val compactFont = (expenseText.length + incomeText.length) > 18
                        SummaryFlowStat(
                            prefix = "支",
                            value = expenseText,
                            color = expenseColor(),
                            compact = compactFont,
                        )
                        SummaryFlowStat(
                            prefix = "收",
                            value = incomeText,
                            color = incomeColor(),
                            compact = compactFont,
                        )
                    }
                }

                OmniProgressRing(
                    progress = readinessProgress,
                    color = ringColor,
                    strokeWidth = 5.dp,
                    size = 54.dp,
                ) {
                    if (allReady) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "全部就绪",
                            tint = incomeColor(),
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        Text(
                            text = if (preview.importableCount == 0) {
                                "0%"
                            } else {
                                "${(readinessProgress * 100).toInt()}%"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                            ),
                            color = if (preview.pendingCount > 0 || preview.missingAccountCount > 0) {
                                warningColor()
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
            }

            // 收支比例构成条（有金额时展示）
            if (preview.expenseTotal.minor > 0L || preview.incomeTotal.minor > 0L) {
                OmniSegmentBar(
                    segments = listOf(
                        OmniBarSegment(
                            key = "expense",
                            weight = preview.expenseTotal.minor.toFloat(),
                            color = expenseColor(),
                        ),
                        OmniBarSegment(
                            key = "income",
                            weight = preview.incomeTotal.minor.toFloat(),
                            color = incomeColor(),
                        ),
                    ),
                    height = 6.dp,
                    gap = 3.dp,
                )
            }

            // 第二层：双 52dp 大触控 Tonal 配置块（入账账户 + 日期范围）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SummaryConfigTile(
                    icon = Icons.Default.AccountBalanceWallet,
                    caption = ownerRoleName?.let { "入账账户 · $it" } ?: "入账账户",
                    value = accountLabel,
                    containerColor = if (accountMissing) {
                        warningColors.container
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    iconTint = if (accountMissing) warningColors.content else MaterialTheme.colorScheme.primary,
                    valueColor = if (accountMissing) warningColors.content else MaterialTheme.colorScheme.onSurface,
                    enabled = canPickAccount,
                    showChevron = canPickAccount,
                    onClick = onPickAccount,
                    modifier = Modifier.weight(1f),
                )

                dateFilter?.let { filter ->
                    val label = if (filter.enabled) {
                        formatCompactDateSpan(filter.start, filter.end)
                    } else {
                        "全部日期"
                    }
                    SummaryConfigTile(
                        icon = Icons.Default.DateRange,
                        caption = "日期范围",
                        value = label,
                        containerColor = if (filter.enabled) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        iconTint = if (filter.enabled) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        valueColor = if (filter.enabled) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        enabled = true,
                        showChevron = true,
                        onClick = onOpenDateFilter,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Surface(
                shape = OmniShapeTokens.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = "同步更新账户余额",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (updateAccountBalances) {
                                "入账时将按收支金额增减对应账户实时余额"
                            } else {
                                "仅记录收支流水用于统计，不改动账户实时余额"
                            },
                            style = OmniText.caption,
                            color = mutedContent(),
                        )
                    }
                    OmniExpressiveSwitch(
                        checked = updateAccountBalances,
                        onCheckedChange = onToggleUpdateAccountBalances,
                    )
                }
            }

            // 第三层：可点击 AI 建议抽查横幅 / 失败重试条
            if (preview.aiSuggestedCount > 0 || preview.suggestionError != null) {
                val isError = preview.suggestionError != null
                val aiBadge = semanticBadgeColors(SemanticBadgeType.AI)
                Surface(
                    onClick = { if (!isError) onReviewAi() },
                    enabled = !isError,
                    shape = OmniShapeTokens.medium,
                    color = if (isError) {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                    } else {
                        aiBadge.container.copy(alpha = 0.55f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = if (isError) MaterialTheme.colorScheme.onErrorContainer else aiBadge.content,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = preview.suggestionError
                                ?: "AI 已建议 ${preview.aiSuggestedCount} 笔分类，点击抽查确认",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = if (isError) MaterialTheme.colorScheme.onErrorContainer else aiBadge.content,
                            modifier = Modifier.weight(1f),
                        )
                        if (isError) {
                            FilledTonalButton(
                                onClick = onResuggest,
                                enabled = !isBusy,
                                shape = OmniShapeTokens.button,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp),
                            ) {
                                Text("重试", style = MaterialTheme.typography.labelMedium)
                            }
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "抽查 AI 建议",
                                tint = aiBadge.content,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryFlowStat(
    prefix: String,
    value: String,
    color: Color,
    compact: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = prefix,
            style = OmniText.caption,
            color = mutedContent(),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = if (compact) 12.5.sp else 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
            ),
            color = color,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SummaryConfigTile(
    icon: ImageVector,
    caption: String,
    value: String,
    containerColor: Color,
    iconTint: Color,
    valueColor: Color,
    enabled: Boolean,
    showChevron: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = OmniShapeTokens.medium,
        color = containerColor,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = caption,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = valueColor.copy(alpha = 0.72f),
                    maxLines = 1,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (showChevron) {
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = valueColor.copy(alpha = 0.65f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * 吸顶控制区（stickyHeader）：
 * - 上行：M3 Expressive 全圆角胶囊筛选分桶（滚动列表时随时可切「待分类」「AI 建议」等）；
 * - 下行：M3E 连通式胶囊分组切换 + 独立 40dp 圆形展开/收起图标钮。
 */
@Composable
internal fun ImportStickyControlBar(
    selected: ImportFilter,
    counts: Map<ImportFilter, Int>,
    mode: ImportGroupMode,
    sourceGroupingAvailable: Boolean,
    allCollapsed: Boolean,
    hasGroups: Boolean,
    groupCount: Int,
    onSelectFilter: (ImportFilter) -> Unit,
    onMode: (ImportGroupMode) -> Unit,
    onToggleCollapseAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ImportFilterBar(
                selected = selected,
                counts = counts,
                onSelect = onSelectFilter,
            )

            ImportGroupToolbar(
                mode = mode,
                sourceGroupingAvailable = sourceGroupingAvailable,
                allCollapsed = allCollapsed,
                hasGroups = hasGroups,
                groupCount = groupCount,
                onMode = onMode,
                onToggleCollapseAll = onToggleCollapseAll,
            )
        }
    }
}

/**
 * 单行横向滚动 M3E 胶囊筛选栏：统一全 App 胶囊美学，待处理项使用柔和琥珀语义色高亮。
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
    val warningColors = warningSurfaceColors()
    val aiColors = semanticBadgeColors(SemanticBadgeType.AI)

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = OmniSpacingTokens.pageHorizontal),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(visibleFilters, key = { it.name }) { filter ->
            val count = counts[filter] ?: 0
            val isSelected = selected == filter
            val isWarningPill = (filter == ImportFilter.PENDING || filter == ImportFilter.SUSPECTED) && count > 0
            val isAiPill = filter == ImportFilter.AI_SUGGESTED && count > 0

            val targetContainer = when {
                isSelected && isWarningPill -> warningColors.content
                isSelected -> MaterialTheme.colorScheme.primary
                isWarningPill -> warningColors.container
                isAiPill -> aiColors.container.copy(alpha = 0.65f)
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            }
            val targetContent = when {
                isSelected && isWarningPill -> MaterialTheme.colorScheme.surface
                isSelected -> MaterialTheme.colorScheme.onPrimary
                isWarningPill -> warningColors.content
                isAiPill -> aiColors.content
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val containerColor by animateColorAsState(targetContainer, label = "filter-pill-bg")
            val contentColor by animateColorAsState(targetContent, label = "filter-pill-fg")

            Surface(
                onClick = { onSelect(filter) },
                shape = CircleShape,
                color = containerColor,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (isAiPill && !isSelected) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(14.dp),
                        )
                    } else if (isWarningPill && !isSelected) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(contentColor),
                        )
                    }
                    Text(
                        text = filter.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected || isWarningPill) FontWeight.SemiBold else FontWeight.Medium,
                        color = contentColor,
                        maxLines = 1,
                    )
                    Text(
                        text = "$count",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                        ),
                        color = contentColor.copy(alpha = if (isSelected) 0.92f else 0.8f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * M3E 连通式胶囊分组切换 + 独立 40dp 圆形折叠图标按钮。
 */
@Composable
internal fun ImportGroupToolbar(
    mode: ImportGroupMode,
    sourceGroupingAvailable: Boolean,
    allCollapsed: Boolean,
    hasGroups: Boolean,
    groupCount: Int,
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
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GroupModePillOption(
                        label = "按商户 / 分类",
                        icon = Icons.Default.Storefront,
                        selected = mode == ImportGroupMode.SOURCE,
                        onClick = { onMode(ImportGroupMode.SOURCE) },
                        modifier = Modifier.weight(1f),
                    )
                    GroupModePillOption(
                        label = "按日期",
                        icon = Icons.Default.CalendarToday,
                        selected = mode == ImportGroupMode.DATE,
                        onClick = { onMode(ImportGroupMode.DATE) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            Text(
                text = if (hasGroups) "按日期分组 · $groupCount 组" else "按日期分组",
                style = MaterialTheme.typography.labelLarge,
                color = mutedContent(),
                modifier = Modifier.weight(1f),
            )
        }

        if (hasGroups) {
            Surface(
                onClick = onToggleCollapseAll,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (allCollapsed) Icons.Default.UnfoldMore else Icons.Default.UnfoldLess,
                        contentDescription = if (allCollapsed) "展开全部" else "收起全部",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupModePillOption(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) listItemContainerColor() else Color.Transparent,
        label = "group-mode-bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "group-mode-fg",
    )
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        tonalElevation = if (selected) 1.dp else 0.dp,
        modifier = modifier.fillMaxSize(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 重构后的 M3 Expressive 分段组头：
 * - 移走常驻 Checkbox 与紧贴的「⋮」「v」三钮堵车，横向空间释放 60%+；
 * - 左侧旋转折叠箭头（多选态平滑切换为三态 Checkbox）+ 完整组标题与笔数徽标；
 * - 右侧为标准 M3E Split Action Pill：左半「归类」1 步直达分类选择，右半「⋯」打开宽敞的整组操作 BottomSheet。
 */
@Composable
internal fun ImportGroupHeader(
    group: ImportItemGroup,
    mode: ImportGroupMode,
    categories: List<Category>,
    collapsed: Boolean,
    readOnly: Boolean,
    selectionMode: Boolean,
    selectedCountInGroup: Int,
    selectableCountInGroup: Int,
    onToggleCollapse: () -> Unit,
    onToggleGroupSelect: () -> Unit,
    onPickCategory: () -> Unit,
    onOpenGroupActions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val warningColors = warningSurfaceColors()
    val label = if (mode == ImportGroupMode.DATE) {
        group.dateOrNull()?.displayName() ?: group.label
    } else {
        group.label
    }
    val includedCount = group.items.count { !it.isSkipped }
    val totalCount = group.items.size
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

    val chevronRotation by animateFloatAsState(
        targetValue = if (collapsed) -90f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "group-chevron-rotation",
    )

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
        onClick = if (selectionMode && !readOnly) onToggleGroupSelect else onToggleCollapse,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // 第一行：左侧折叠指示 / 多选框 + 宽敞组标题 + 右侧 M3E Split Action Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (selectionMode && !readOnly) 4.dp else 12.dp,
                        end = 12.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectionMode && !readOnly) {
                    val selectState = when {
                        selectableCountInGroup == 0 || selectedCountInGroup == 0 -> ToggleableState.Off
                        selectedCountInGroup >= selectableCountInGroup -> ToggleableState.On
                        else -> ToggleableState.Indeterminate
                    }
                    TriStateCheckbox(
                        state = selectState,
                        onClick = onToggleGroupSelect,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = if (collapsed) "展开" else "收起",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { rotationZ = chevronRotation },
                    )
                    Spacer(Modifier.width(6.dp))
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
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }

                if (!readOnly && !selectionMode) {
                    Spacer(Modifier.width(10.dp))
                    val splitContainer = if (assignmentIsWarning) {
                        warningColors.container
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                    val splitContent = if (assignmentIsWarning) {
                        warningColors.content
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    // M3 Expressive Split Button：左主动作「归类」，右段「⋯」打开完整整组操作抽屉
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = onPickCategory,
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                bottomStart = 18.dp,
                                topEnd = 4.dp,
                                bottomEnd = 4.dp,
                            ),
                            color = splitContainer,
                            modifier = Modifier.height(34.dp),
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "归类",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = splitContent,
                                    maxLines = 1,
                                )
                            }
                        }
                        Surface(
                            onClick = onOpenGroupActions,
                            shape = RoundedCornerShape(
                                topStart = 4.dp,
                                bottomStart = 4.dp,
                                topEnd = 18.dp,
                                bottomEnd = 18.dp,
                            ),
                            color = splitContainer,
                            modifier = Modifier.size(width = 34.dp, height = 34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.MoreHoriz,
                                    contentDescription = "整组更多操作",
                                    tint = splitContent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 第二行：归类状态与收支小计，完整通栏不挤压
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (selectionMode && !readOnly) 52.dp else 38.dp,
                        end = 14.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = assignmentText,
                    style = OmniText.caption,
                    fontWeight = if (assignmentIsWarning) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (assignmentIsWarning) warningColor() else mutedContent(),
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
 * 重构后的 M3 Expressive 导入明细行：
 * - 移走常驻 Checkbox 与 22dp 微型「⋯」按钮，释放 70dp 横向宽度；
 * - 主行展示「商户/账单摘要」（符合核对账单第一直觉），副行展示「可点击分类胶囊」+ 来源/状态徽章；
 * - 点击分类图标或分类胶囊 1 步快选分类；点击行主体进完整详情（对齐首页心智）；
 * - 左滑跳过 / 右滑恢复（带弹性回弹与触觉反馈）；长按进入批量多选模式。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ImportPreviewItemRow(
    item: ImportPreviewItem,
    categories: List<Category>,
    isLastInGroup: Boolean,
    readOnly: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onStartSelection: () -> Unit,
    onPickCategory: () -> Unit,
    onOpenDetail: () -> Unit,
    onToggleInclude: (include: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val hapticEnabled = LocalOmniHapticEnabled.current
    val warningColors = warningSurfaceColors()
    val info = categories.displayInfo(item.categoryId)
    val dimmed = item.isSkipped
    val alpha = if (dimmed) 0.48f else 1f

    val headline = remember(item.note, item.raw.counterparty, item.raw.note, item.raw.sourceCategory, info.name) {
        val noteText = item.note?.trim()?.takeIf(String::isNotEmpty) ?: item.raw.note?.trim()?.takeIf(String::isNotEmpty)
        val party = item.raw.counterparty?.trim()?.takeIf(String::isNotEmpty)
        when {
            party != null && noteText != null && !noteText.contains(party, ignoreCase = true) -> "$party · $noteText"
            party != null -> party
            noteText != null -> noteText
            !item.raw.sourceCategory.isNullOrBlank() -> item.raw.sourceCategory!!.trim()
            else -> info.name
        }
    }

    val tradeStatus = item.raw.tradeStatus?.trim()?.takeIf(String::isNotEmpty)
    val statusBadge = when {
        item.duplicateStatus == ImportDuplicateStatus.CONFIRMED -> Triple("已存在", false, false)
        item.duplicateStatus == ImportDuplicateStatus.SUSPECTED -> Triple("疑似重复", true, false)
        item.raw.amount.minor <= 0L -> Triple("零金额", false, true)
        item.isExcluded && item.raw.type == null && tradeStatus != null -> Triple(tradeStatus, false, true)
        item.isSkipped -> Triple("已跳过", false, true)
        item.isExcluded -> Triple("不计收支", false, false)
        else -> null
    }

    val shape = RoundedCornerShape(
        topStart = OmniShapeTokens.listItemInnerRadius,
        topEnd = OmniShapeTokens.listItemInnerRadius,
        bottomStart = if (isLastInGroup) OmniShapeTokens.listItemOuterRadius else OmniShapeTokens.listItemInnerRadius,
        bottomEnd = if (isLastInGroup) OmniShapeTokens.listItemOuterRadius else OmniShapeTokens.listItemInnerRadius,
    )

    val rowContainerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            listItemContainerColor()
        },
        label = "import-row-bg",
    )

    val rowCard: @Composable () -> Unit = {
        Surface(
            shape = shape,
            color = rowContainerColor,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {
                            if (selectionMode && !readOnly) {
                                onToggleSelect()
                            } else {
                                onOpenDetail()
                            }
                        },
                        onLongClick = {
                            if (!readOnly && !selectionMode) {
                                if (hapticEnabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                onStartSelection()
                            }
                        },
                    )
                    .padding(
                        start = if (selectionMode && !readOnly) 4.dp else 14.dp,
                        end = 14.dp,
                        top = 12.dp,
                        bottom = 12.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnimatedVisibility(
                    visible = selectionMode && !readOnly,
                    enter = expandHorizontally() + fadeIn(),
                    exit = shrinkHorizontally() + fadeOut(),
                ) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelect() },
                    )
                }

                // 左侧 40dp 分类图标：非多选态下点击直接 1 步改分类
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .then(
                            if (!readOnly && !selectionMode) {
                                Modifier.clickable(onClick = onPickCategory)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    if (item.categoryId == null) {
                        Surface(
                            modifier = Modifier.size(40.dp),
                            shape = CircleShape,
                            color = warningColors.container.copy(alpha = alpha),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Category,
                                    contentDescription = "选择分类",
                                    tint = warningColors.content.copy(alpha = alpha),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    } else {
                        CategoryIcon(info.iconKey, dimmed = dimmed, size = 40)
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            textDecoration = if (item.isSkipped) TextDecoration.LineThrough else TextDecoration.None,
                        ),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    // 副行：可点击分类胶囊 + 来源/状态微标
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        val isUncategorized = item.categoryId == null
                        val pillContainer = if (isUncategorized) {
                            warningColors.container.copy(alpha = alpha)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)
                        }
                        val pillContent = if (isUncategorized) {
                            warningColors.content.copy(alpha = alpha)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
                        }

                        Surface(
                            onClick = onPickCategory,
                            enabled = !readOnly && !selectionMode,
                            shape = CircleShape,
                            color = pillContainer,
                            modifier = Modifier.weight(1f, fill = false),
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    start = 8.dp,
                                    end = if (!readOnly && !selectionMode) 5.dp else 8.dp,
                                    top = 2.dp,
                                    bottom = 2.dp,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = when {
                                        item.requiresTypeSelection -> "待选收支"
                                        isUncategorized -> "待分类"
                                        else -> info.name
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isUncategorized) FontWeight.SemiBold else FontWeight.Medium,
                                    color = pillContent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (!readOnly && !selectionMode) {
                                    Icon(
                                        imageVector = Icons.Default.ExpandMore,
                                        contentDescription = "快速修改分类",
                                        tint = pillContent.copy(alpha = 0.8f),
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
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

                        statusBadge?.let { (badgeText, isWarn, isMuted) ->
                            InlinePillBadge(
                                text = badgeText,
                                containerColor = when {
                                    isWarn -> warningColors.container.copy(alpha = alpha)
                                    isMuted -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = alpha)
                                },
                                contentColor = when {
                                    isWarn -> warningColors.content.copy(alpha = alpha)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isMuted) 0.85f else alpha)
                                },
                            )
                        }
                    }
                }

                Spacer(Modifier.width(10.dp))

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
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
                        if (item.requiresAccountSelection) {
                            Text(
                                text = "缺账户",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.SemiBold,
                                color = warningColor(),
                                maxLines = 1,
                            )
                        }
                        Text(
                            text = item.raw.occurredAt.hourMinuteText(),
                            style = OmniText.caption.copy(
                                fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                            ),
                            color = mutedContent().copy(alpha = alpha),
                        )
                    }
                }
            }
        }
    }

    if (!readOnly && !selectionMode) {
        val swipeScope = rememberCoroutineScope()
        val dismissState = rememberSwipeToDismissBoxState()
        SwipeToDismissBox(
            state = dismissState,
            enableDismissFromEndToStart = !item.isSkipped,
            enableDismissFromStartToEnd = item.isSkipped,
            onDismiss = { direction ->
                when {
                    direction == SwipeToDismissBoxValue.EndToStart && !item.isSkipped -> {
                        if (hapticEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleInclude(false)
                    }
                    direction == SwipeToDismissBoxValue.StartToEnd && item.isSkipped -> {
                        if (hapticEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleInclude(true)
                    }
                }
                swipeScope.launch { dismissState.reset() }
            },
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = OmniSpacingTokens.pageHorizontal),
            backgroundContent = {
                val isSwipingSkip = dismissState.targetValue == SwipeToDismissBoxValue.EndToStart ||
                    (!item.isSkipped && dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart)
                val bgColor = if (isSwipingSkip) {
                    warningColors.container
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                }
                val fgColor = if (isSwipingSkip) {
                    warningColors.content
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shape)
                        .background(bgColor)
                        .padding(horizontal = 20.dp),
                    contentAlignment = if (isSwipingSkip) Alignment.CenterEnd else Alignment.CenterStart,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (isSwipingSkip) {
                                Icons.Default.RemoveCircleOutline
                            } else {
                                Icons.Default.CheckCircleOutline
                            },
                            contentDescription = null,
                            tint = fgColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (isSwipingSkip) "跳过此笔" else "恢复入账",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = fgColor,
                        )
                    }
                }
            },
            content = { rowCard() },
        )
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = OmniSpacingTokens.pageHorizontal),
        ) {
            rowCard()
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
    val alpha = if (dimmed) 0.48f else 1f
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
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 底部 M3 Expressive 悬浮操作底座：
 * - 普通态：状态感知型饱满大胶囊主按钮（缺账户 → 引导选账户；有待分类 → 引导直达待分类；全部就绪 → 主题色一键入账），零死按钮、零挤压；
 * - 多选态：弹性形变为 M3E 悬浮批量操作工具条（改分类 / 改账户 / 跳过或恢复）。
 */
@Composable
internal fun ImportFloatingDock(
    preview: ImportPreviewState,
    state: MoreUiState,
    selectionMode: Boolean,
    selectedCount: Int,
    allVisibleSelected: Boolean,
    allSelectedSkipped: Boolean,
    canPickAccount: Boolean,
    onToggleSelectAllVisible: () -> Unit,
    onExitSelection: () -> Unit,
    onBatchCategory: () -> Unit,
    onBatchAccount: () -> Unit,
    onBatchToggleSkip: () -> Unit,
    onFixMissingAccount: () -> Unit,
    onJumpToPending: () -> Unit,
    onJumpToSkipped: () -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backgroundColor = MaterialTheme.colorScheme.background
    val warningColors = warningSurfaceColors()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.32f to backgroundColor.copy(alpha = 0.92f),
                    1f to backgroundColor,
                ),
            )
            .navigationBarsPadding()
            .padding(
                start = OmniSpacingTokens.pageHorizontal,
                end = OmniSpacingTokens.pageHorizontal,
                top = 18.dp,
                bottom = 12.dp,
            ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.error?.let { error ->
                Surface(
                    shape = OmniShapeTokens.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = selectionMode,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "import-floating-dock-mode",
            ) { isMultiSelect ->
                if (isMultiSelect) {
                    Surface(
                        shape = OmniShapeTokens.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 4.dp,
                        shadowElevation = 8.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (selectedCount > 0) "已选 $selectedCount 笔" else "点击条目进行多选",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = onToggleSelectAllVisible,
                                    shape = OmniShapeTokens.button,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier.height(34.dp),
                                ) {
                                    Text(if (allVisibleSelected) "取消全选" else "全选当前")
                                }
                                IconButton(
                                    onClick = onExitSelection,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "退出多选",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = onBatchCategory,
                                    enabled = selectedCount > 0,
                                    shape = OmniShapeTokens.button,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Category,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("改分类", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }

                                if (canPickAccount) {
                                    FilledTonalButton(
                                        onClick = onBatchAccount,
                                        enabled = selectedCount > 0,
                                        shape = OmniShapeTokens.button,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AccountBalanceWallet,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("改账户", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                    }
                                }

                                FilledTonalButton(
                                    onClick = onBatchToggleSkip,
                                    enabled = selectedCount > 0,
                                    shape = OmniShapeTokens.button,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp),
                                ) {
                                    Icon(
                                        imageVector = if (allSelectedSkipped) {
                                            Icons.Default.CheckCircleOutline
                                        } else {
                                            Icons.Default.RemoveCircleOutline
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (allSelectedSkipped) "恢复" else "跳过",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                } else if (state.isImporting) {
                    Surface(
                        shape = OmniShapeTokens.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        tonalElevation = 3.dp,
                        shadowElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "正在入账 ${preview.importableCount} 笔明细，请稍候…",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape),
                                strokeCap = StrokeCap.Round,
                            )
                        }
                    }
                } else {
                    when {
                        preview.importableCount == 0 -> {
                            FilledTonalButton(
                                onClick = onJumpToSkipped,
                                enabled = preview.skippedCount > 0,
                                shape = OmniShapeTokens.button,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp),
                            ) {
                                Text(
                                    text = if (preview.skippedCount > 0) {
                                        "暂无待入账 · 查看已跳过 (${preview.skippedCount} 笔)"
                                    } else {
                                        "当前范围没有可入账明细"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        preview.missingAccountCount > 0 -> {
                            Button(
                                onClick = onFixMissingAccount,
                                enabled = canPickAccount && !state.isResuggestingAi,
                                shape = OmniShapeTokens.button,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = warningColors.container,
                                    contentColor = warningColors.content,
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalanceWallet,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "先选择入账账户（${preview.missingAccountCount} 笔未设）",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        preview.pendingCount > 0 -> {
                            Button(
                                onClick = onJumpToPending,
                                enabled = !state.isResuggestingAi,
                                shape = OmniShapeTokens.button,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = warningColors.container,
                                    contentColor = warningColors.content,
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp),
                            ) {
                                Text(
                                    text = "去处理 ${preview.pendingCount} 笔待分类",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        else -> {
                            Button(
                                onClick = onCommit,
                                enabled = preview.isReadyToCommit && !state.isResuggestingAi,
                                shape = OmniShapeTokens.button,
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = buildString {
                                        append("确认入账 ${preview.importableCount} 笔")
                                        if (preview.skippedCount > 0) {
                                            append(" · 跳过 ${preview.skippedCount}")
                                        }
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFeatureSettings = OmniTypographyTokens.FontFeatureSettingsTnum,
                                    ),
                                    fontWeight = FontWeight.SemiBold,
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
}

internal fun emptyMessage(filter: ImportFilter): String = when (filter) {
    ImportFilter.IMPORTABLE -> "没有待导入的明细"
    ImportFilter.PENDING -> "所有待导入明细均已归类"
    ImportFilter.AI_SUGGESTED -> "当前没有 AI 建议的明细"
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
