package com.omniflow.android.ui.feature.asset

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.OmniText
import com.omniflow.android.ui.designsystem.components.OmniBarSegment
import com.omniflow.android.ui.designsystem.components.OmniSegmentBar
import com.omniflow.android.ui.designsystem.components.OmniSettingsGroup
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.chartColors
import com.omniflow.android.ui.expenseColor
import com.omniflow.android.ui.feature.account.AccountIconBadge
import com.omniflow.android.ui.feature.account.RoleBadge
import com.omniflow.android.ui.feature.account.roleAccentColor
import com.omniflow.android.ui.formatPercent
import com.omniflow.android.ui.incomeColor
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.AssetBreakdownItem
import com.omniflow.core.domain.model.AssetOverview
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.RoleAssetBreakdown
import com.omniflow.core.domain.model.RoleId

/**
 * 顶部净资产主卡：只聚焦净资产、总资产、总负债三个核心数字。
 */
@Composable
internal fun AssetHeroCard(
    overview: AssetOverview,
    selectedRoleName: String?,
    hideAmount: Boolean,
    deltaLabel: String?,
    netWorthDelta: Money?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (selectedRoleName == null) "家庭净资产" else "${selectedRoleName}净资产",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (deltaLabel != null && netWorthDelta != null && !hideAmount) {
                    val isPositive = netWorthDelta.minor >= 0L
                    val badgeColor = if (isPositive) incomeColor() else expenseColor()
                    val sign = if (isPositive) "+" else ""
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeColor.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "$deltaLabel $sign${AccountAggregator.formatAmount(netWorthDelta, false)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Text(
                text = AccountAggregator.formatAmount(overview.summary.netAssets, hideAmount),
                style = OmniText.amountHero,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "总资产",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = AccountAggregator.formatAmount(overview.summary.assets, hideAmount),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = incomeColor(),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "总负债",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = AccountAggregator.formatAmount(overview.summary.liabilities, hideAmount),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (overview.summary.liabilities.minor > 0) expenseColor() else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

private enum class DistributionTab(val label: String) {
    BY_TYPE("按类型"),
    BY_MEMBER("按成员"),
}

/**
 * 二合一资产分布卡：支持在「按类型 / 按成员」之间切换，避免两张大卡纵向堆叠。
 */
@Composable
internal fun AssetDistributionCard(
    breakdown: List<AssetBreakdownItem>,
    roleBreakdowns: List<RoleAssetBreakdown>,
    showMemberTab: Boolean,
    selectedBreakdownKey: String?,
    hideAmount: Boolean,
    onSelectBreakdownKey: (String) -> Unit,
    onSelectRole: (RoleId) -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeTab by remember(showMemberTab) { mutableStateOf(DistributionTab.BY_TYPE) }
    val effectiveTab = if (showMemberTab) activeTab else DistributionTab.BY_TYPE

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (effectiveTab == DistributionTab.BY_TYPE) "资产分布" else "成员资产分布",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )

                if (showMemberTab) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Row(modifier = Modifier.padding(2.dp)) {
                            DistributionTab.entries.forEach { tab ->
                                val selected = effectiveTab == tab
                                Surface(
                                    onClick = { activeTab = tab },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                ) {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (effectiveTab == DistributionTab.BY_TYPE) {
                TypeBreakdownContent(
                    breakdown = breakdown,
                    selectedKey = selectedBreakdownKey,
                    hideAmount = hideAmount,
                    onSelectKey = onSelectBreakdownKey,
                )
            } else {
                MemberBreakdownContent(
                    roleBreakdowns = roleBreakdowns,
                    hideAmount = hideAmount,
                    onSelectRole = onSelectRole,
                )
            }
        }
    }
}

@Composable
private fun TypeBreakdownContent(
    breakdown: List<AssetBreakdownItem>,
    selectedKey: String?,
    hideAmount: Boolean,
    onSelectKey: (String) -> Unit,
) {
    val palette = chartColors()
    val expColor = expenseColor()

    val colorMap = remember(breakdown, palette, expColor) {
        val map = mutableMapOf<String, Color>()
        var assetIdx = 0
        breakdown.forEach { item ->
            map[item.key] = if (item.isLiability) {
                expColor
            } else {
                val color = when (item.key) {
                    AccountType.BANK.name -> palette[3]
                    AccountType.E_WALLET.name -> palette[5]
                    AccountType.CASH.name -> palette[2]
                    AccountType.INVESTMENT.name -> palette[1]
                    else -> palette[assetIdx % palette.size]
                }
                assetIdx++
                color
            }
        }
        map
    }

    val segments = remember(breakdown, colorMap) {
        breakdown.map { item ->
            OmniBarSegment(
                key = item.key,
                weight = item.amount.minor.toFloat(),
                color = colorMap[item.key] ?: palette.first(),
                label = item.label,
            )
        }
    }

    OmniSegmentBar(
        segments = segments,
        selectedKey = selectedKey,
        onSegmentClick = { onSelectKey(it.key) },
        height = 14.dp,
        gap = 3.dp,
    )

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        breakdown.forEach { item ->
            val isSelected = selectedKey == item.key
            val dotColor = colorMap[item.key] ?: palette.first()
            val rowBg by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    Color.Transparent
                },
                label = "legend_row_bg",
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(rowBg)
                    .clickable { onSelectKey(item.key) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = formatPercent((item.ratio * 100f).toDouble()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = AccountAggregator.formatAmount(item.amount, hideAmount),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (item.isLiability) expColor else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun MemberBreakdownContent(
    roleBreakdowns: List<RoleAssetBreakdown>,
    hideAmount: Boolean,
    onSelectRole: (RoleId) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        roleBreakdowns.forEach { member ->
            val accentColor = roleAccentColor(member.roleId)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectRole(member.roleId) }
                    .padding(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RoleBadge(roleId = member.roleId, roleName = member.roleName)
                        Text(
                            text = "净资产 ${AccountAggregator.formatAmount(member.netAssets, hideAmount)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = "${(member.netShareRatio * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor,
                    )
                }

                LinearProgressIndicator(
                    progress = { member.netShareRatio.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = accentColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "资产 ${AccountAggregator.formatAmount(member.assets, hideAmount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "负债 ${AccountAggregator.formatAmount(member.liabilities, hideAmount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (member.liabilities.minor > 0) expenseColor() else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AssetAccountSectionHeader(
    title: String,
    subtitle: String? = null,
    subtotalText: String,
    subtotalColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = subtotalText,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = subtotalColor,
        )
    }
}

@Composable
internal fun AssetAccountBalanceGroup(
    accounts: List<Account>,
    roleNameFor: (RoleId) -> String,
    hideAmount: Boolean,
    onOpenAccount: (String) -> Unit,
    creditView: Boolean = false,
) {
    OmniSettingsGroup {
        accounts.forEach { acc ->
            item {
                AssetAccountBalanceRow(
                    account = acc,
                    roleName = roleNameFor(acc.ownerRole),
                    hideAmount = hideAmount,
                    creditView = creditView || acc.isCreditOnly,
                    onClick = { onOpenAccount(acc.id) },
                )
            }
        }
    }
}

@Composable
private fun AssetAccountBalanceRow(
    account: Account,
    roleName: String,
    hideAmount: Boolean,
    creditView: Boolean,
    onClick: () -> Unit,
) {
    val isCredit = creditView && account.hasCredit
    val isInvest = account.type == AccountType.INVESTMENT
    val debt = account.debt

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            AccountIconBadge(account = account, size = 34.dp)

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    RoleBadge(roleId = account.ownerRole, roleName = roleName)
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Column(horizontalAlignment = Alignment.End) {
                if (isCredit) {
                    Text(
                        text = if (debt.minor > 0) {
                            "欠款 ${AccountAggregator.formatAmount(debt, hideAmount)}"
                        } else {
                            "无欠款"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (debt.minor > 0) expenseColor() else MaterialTheme.colorScheme.onSurface,
                    )
                } else if (isInvest) {
                    Text(
                        text = AccountAggregator.formatAmount(account.balance, hideAmount),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (account.profitLoss.minor != 0L && !hideAmount) {
                        val isGain = account.profitLoss.minor > 0
                        Text(
                            text = "${if (isGain) "+" else ""}${AccountAggregator.formatAmount(account.profitLoss, false)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isGain) incomeColor() else expenseColor(),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else {
                    Text(
                        text = AccountAggregator.formatAmount(account.balance, hideAmount),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (account.balance.minor < 0) expenseColor() else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "查看账户",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
