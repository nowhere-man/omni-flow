package com.omniflow.android.ui.feature.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.MoreUiState
import com.omniflow.android.ui.OmniFlowViewModel
import com.omniflow.android.ui.designsystem.components.OmniChoice
import com.omniflow.android.ui.designsystem.components.OmniChoiceRow
import com.omniflow.android.ui.designsystem.components.OmniExpressiveSwitch
import com.omniflow.android.ui.designsystem.components.OmniSettingsControlRow
import com.omniflow.android.ui.designsystem.components.OmniSettingsGroup
import com.omniflow.android.ui.designsystem.components.OmniSettingsRow
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.components.OmniSubPageScaffold
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.designsystem.tokens.SemanticBadgeType
import com.omniflow.android.ui.designsystem.tokens.themePrimaryColor
import com.omniflow.android.ui.feature.account.AccountIconBadge
import com.omniflow.android.ui.feature.account.AccountPickerSheet
import com.omniflow.core.domain.model.AnalyticsDefaultRange
import com.omniflow.core.domain.model.AppearanceMode
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.ThemeColor
import com.omniflow.core.domain.model.TransactionDetailDisplayMode
import com.omniflow.core.domain.model.WeekStartDay

/**
 * 通用设置页：外观与个性化 / 记账习惯 / 统计与周期。
 */
@Composable
fun SettingsPage(
    state: MoreUiState,
    viewModel: OmniFlowViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val systemInDark = isSystemInDarkTheme()
    val isPreviewDark = when (state.preferences.appearanceMode) {
        AppearanceMode.SYSTEM -> systemInDark
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }

    var showDefaultAccountPicker by remember { mutableStateOf(false) }
    var showMonthStartPicker by remember { mutableStateOf(false) }
    val defaultAccount = state.accounts.firstOrNull { it.id == state.preferences.defaultAccountId }

    OmniSubPageScaffold(
        title = "通用设置",
        onBack = onBack,
        modifier = modifier,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = OmniSpacingTokens.pageHorizontal),
            verticalArrangement = Arrangement.spacedBy(OmniSpacingTokens.groupSpacing),
        ) {
            item {
                OmniSettingsGroup(title = "外观与个性化") {
                    item {
                        OmniSettingsControlRow(
                            title = "主题",
                            icon = Icons.Default.DarkMode,
                            badgeType = SemanticBadgeType.SYSTEM,
                        ) {
                            OmniChoiceRow(Modifier.fillMaxWidth()) {
                                AppearanceMode.entries.forEachIndexed { index, mode ->
                                    OmniChoice(
                                        selected = state.preferences.appearanceMode == mode,
                                        onClick = { viewModel.setAppearanceMode(mode) },
                                        index = index, count = AppearanceMode.entries.size,
                                        label = {
                                            Text(
                                                when (mode) {
                                                    AppearanceMode.SYSTEM -> "跟随系统"
                                                    AppearanceMode.LIGHT -> "浅色"
                                                    AppearanceMode.DARK -> "深色"
                                                },
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        OmniSettingsControlRow(
                            title = "主题强调色",
                            icon = Icons.Default.Palette,
                            badgeType = SemanticBadgeType.SYSTEM,
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                ThemeColor.entries.forEach { color ->
                                    val selected = state.preferences.themeColor == color
                                    Column(
                                        modifier = Modifier
                                            .width(52.dp)
                                            .heightIn(min = 48.dp)
                                            .selectable(
                                                selected = selected,
                                                onClick = { viewModel.setThemeColor(color) },
                                                role = Role.RadioButton,
                                            ),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Surface(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .then(
                                                    if (selected) {
                                                        Modifier.border(
                                                            width = 2.5.dp,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            shape = CircleShape,
                                                        )
                                                    } else {
                                                        Modifier
                                                    },
                                                )
                                                .padding(5.dp),
                                            shape = CircleShape,
                                            color = themePrimaryColor(color, isPreviewDark),
                                        ) {}
                                        Text(
                                            themeColorLabel(color),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                OmniSettingsGroup(title = "记账习惯") {
                    item {
                        OmniSettingsControlRow(
                            title = "交易明细样式",
                            icon = Icons.Default.Receipt,
                            badgeType = SemanticBadgeType.SYSTEM,
                        ) {
                            OmniChoiceRow(Modifier.fillMaxWidth()) {
                                listOf(
                                    TransactionDetailDisplayMode.CARD to "卡片视图",
                                    TransactionDetailDisplayMode.LIST to "紧凑列表",
                                ).forEachIndexed { index, (mode, label) ->
                                    OmniChoice(
                                        selected = state.preferences.transactionDetailDisplayMode == mode,
                                        onClick = {
                                            if (state.preferences.transactionDetailDisplayMode != mode) {
                                                viewModel.toggleDisplayMode()
                                            }
                                        },
                                        index = index, count = 2,
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        OmniSettingsControlRow(
                            title = "默认账本范围",
                            icon = Icons.AutoMirrored.Filled.MenuBook,
                            badgeType = SemanticBadgeType.SYSTEM,
                        ) {
                            OmniChoiceRow(Modifier.fillMaxWidth()) {
                                listOf("全部账本", "当前账本").forEachIndexed { index, label ->
                                    val isAll = state.preferences.homeLedgerScope is LedgerScope.All
                                    val isSelected = if (index == 0) isAll else !isAll
                                    OmniChoice(
                                        selected = isSelected,
                                        onClick = {
                                            val newScope = if (index == 0) {
                                                LedgerScope.All
                                            } else {
                                                state.selectedLedgerId?.let { LedgerScope.Single(it) } ?: LedgerScope.All
                                            }
                                            viewModel.selectLedger(newScope)
                                        },
                                        index = index, count = 2,
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        OmniSettingsRow(
                            title = "默认记账账户",
                            icon = Icons.Default.AccountBalanceWallet,
                            badgeType = SemanticBadgeType.SYSTEM,
                            onClick = { showDefaultAccountPicker = true },
                            trailing = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (defaultAccount != null) {
                                        AccountIconBadge(account = defaultAccount, size = 20.dp)
                                    }
                                    Text(
                                        text = defaultAccount?.name ?: "自动选择",
                                        modifier = Modifier.widthIn(max = 92.dp),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Icon(Icons.Default.ChevronRight, null)
                                }
                            },
                        )
                    }
                    item {
                        OmniSettingsRow(
                            title = "触觉反馈",
                            icon = Icons.Default.Vibration,
                            badgeType = SemanticBadgeType.SYSTEM,
                            onClick = { viewModel.setHapticFeedbackEnabled(!state.preferences.hapticFeedbackEnabled) },
                            trailing = {
                                OmniExpressiveSwitch(
                                    checked = state.preferences.hapticFeedbackEnabled,
                                    onCheckedChange = { viewModel.setHapticFeedbackEnabled(it) },
                                )
                            },
                        )
                    }
                }
            }

            item {
                OmniSettingsGroup(title = "统计与周期") {
                    item {
                        OmniSettingsControlRow(
                            title = "统计默认周期",
                            icon = Icons.Default.BarChart,
                            badgeType = SemanticBadgeType.SYSTEM,
                        ) {
                            val options = listOf(
                                AnalyticsDefaultRange.WEEK to "周",
                                AnalyticsDefaultRange.MONTH to "月",
                                AnalyticsDefaultRange.YEAR to "年",
                            )
                            OmniChoiceRow(Modifier.fillMaxWidth()) {
                                options.forEachIndexed { index, (range, label) ->
                                    OmniChoice(
                                        selected = state.preferences.defaultAnalyticsRange == range,
                                        onClick = { viewModel.setDefaultAnalyticsRange(range) },
                                        index = index, count = options.size,
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        OmniSettingsControlRow(
                            title = "每周起始日",
                            icon = Icons.Default.CalendarToday,
                            badgeType = SemanticBadgeType.SYSTEM,
                        ) {
                            val options = listOf(
                                WeekStartDay.MONDAY to "周一",
                                WeekStartDay.SUNDAY to "周日",
                            )
                            OmniChoiceRow(Modifier.fillMaxWidth()) {
                                options.forEachIndexed { index, (day, label) ->
                                    OmniChoice(
                                        selected = state.preferences.weekStartDay == day,
                                        onClick = { viewModel.setWeekStartDay(day) },
                                        index = index, count = options.size,
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }
                    item {
                        OmniSettingsRow(
                            title = "每月起始日",
                            icon = Icons.Default.CalendarMonth,
                            badgeType = SemanticBadgeType.SYSTEM,
                            onClick = { showMonthStartPicker = true },
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "每月 ${state.preferences.monthStartDay} 日",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Icon(Icons.Default.ChevronRight, null)
                                }
                            },
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (showDefaultAccountPicker) {
        AccountPickerSheet(
            accounts = state.accounts,
            selectedAccountId = state.preferences.defaultAccountId,
            title = "选择默认记账账户",
            roles = state.accountRoles,
            isAllSelected = state.preferences.defaultAccountId == null,
            onSelectAll = { viewModel.setDefaultAccountId(null) },
            onSelectAccount = { viewModel.setDefaultAccountId(it.id) },
            onDismiss = { showDefaultAccountPicker = false },
        )
    }

    if (showMonthStartPicker) {
        MonthStartDayPickerSheet(
            selectedDay = state.preferences.monthStartDay,
            onSelectDay = { day ->
                viewModel.setMonthStartDay(day)
                showMonthStartPicker = false
            },
            onDismiss = { showMonthStartPicker = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonthStartDayPickerSheet(
    selectedDay: Int,
    onSelectDay: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    OmniSheetScaffold(
        title = "选择每月起始日",
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (1..28).toList().chunked(5).forEach { weekRow ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    weekRow.forEach { day ->
                        val selected = day == selectedDay
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            onClick = { onSelectDay(day) },
                            shape = OmniShapeTokens.mediumSmall,
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "$day",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                    repeat(5 - weekRow.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private fun themeColorLabel(color: ThemeColor): String = when (color) {
    ThemeColor.MIST_BLUE -> "雾蓝"
    ThemeColor.SAGE -> "鼠尾草"
    ThemeColor.LAVENDER -> "薰衣草"
    ThemeColor.SOFT_CORAL -> "柔珊瑚"
    ThemeColor.WARM_AMBER -> "暖琥珀"
    ThemeColor.GRAPHITE -> "石墨灰"
}
