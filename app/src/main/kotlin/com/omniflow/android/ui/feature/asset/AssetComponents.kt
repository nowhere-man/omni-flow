package com.omniflow.android.ui.feature.asset

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.OmniText
import com.omniflow.android.ui.designsystem.components.OmniBarSegment
import com.omniflow.android.ui.designsystem.components.OmniSegmentBar
import com.omniflow.android.ui.designsystem.tokens.BrandIcons
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.accountTypeBadgeColors
import com.omniflow.android.ui.designsystem.tokens.chartColors
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.android.ui.expenseColor
import com.omniflow.android.ui.feature.account.RoleBadge
import com.omniflow.android.ui.incomeColor
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.AssetBreakdownItem
import com.omniflow.core.domain.model.AssetOverview
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.RoleAssetBreakdown

@Composable
internal fun AssetHeroCard(
    overview: AssetOverview,
    selectedRole: AccountRole?,
    hideAmount: Boolean,
    deltaLabel: String?,
    netWorthDelta: Money?,
    currentPeriod: String,
    confirmedCount: Int,
    totalAccountCount: Int,
    onOpenReconciliation: () -> Unit,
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
            // Header row: title + snapshot delta badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (selectedRole == null) "家庭净资产" else "${selectedRole.label}净资产",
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

            // Hero Net Worth Amount
            Text(
                text = AccountAggregator.formatAmount(overview.summary.netAssets, hideAmount),
                style = OmniText.amountHero,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            // 3 Core Metrics: Total Assets, Total Liabilities, Debt Ratio / Credit Buffer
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
                    horizontalAlignment = Alignment.CenterHorizontally,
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

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (overview.totalCreditLimit.minor > 0) "可用授信" else "资产负债率",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (overview.totalCreditLimit.minor > 0) {
                            AccountAggregator.formatAmount(overview.availableCreditBuffer, hideAmount)
                        } else {
                            String.format("%.1f%%", overview.debtRatio * 100f)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Credit utilization bar when credit cards exist
            if (overview.totalCreditLimit.minor > 0) {
                val usageRatio = overview.creditUtilization
                val usageColor by animateColorAsState(
                    targetValue = when {
                        usageRatio > 0.7f -> expenseColor()
                        usageRatio > 0.4f -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    },
                    label = "credit_usage_color",
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "授信使用率",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (hideAmount) {
                                "${(usageRatio * 100).toInt()}%"
                            } else {
                                "${(usageRatio * 100).toInt()}% (${AccountAggregator.formatAmount(overview.creditCardDebt, false)} / ${AccountAggregator.formatAmount(overview.totalCreditLimit, false)})"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = usageColor,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { usageRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = usageColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // Direct CTA to Reconciliation Workbench
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenReconciliation),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FactCheck,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = "$currentPeriod 月度对账",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = when {
                                    totalAccountCount == 0 -> "前往对账中心管理月度快照"
                                    confirmedCount >= totalAccountCount -> "本月 $totalAccountCount 个账户已全部核对"
                                    confirmedCount > 0 -> "已核对 $confirmedCount / $totalAccountCount 个账户，点击继续盘点"
                                    else -> "本月尚未盘点，点击一键快照或逐项核对"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "进入对账中心",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * 多色交互式资产构成与图例卡片：
 * 每一资产大类使用 ChartPalette 独立配色，负债使用 expenseColor()，点击分段或图例均可联动高亮。
 */
@Composable
internal fun AssetStructureCard(
    breakdown: List<AssetBreakdownItem>,
    selectedKey: String?,
    hideAmount: Boolean,
    onSelectKey: (String) -> Unit,
    modifier: Modifier = Modifier,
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
                    AccountType.DEBIT_CARD.name -> palette[3] // 薄雾蓝
                    AccountType.E_WALLET.name -> palette[5]   // 薄荷青
                    AccountType.CASH.name -> palette[2]       // 鼠尾草绿
                    AccountType.INVESTMENT.name -> palette[1] // 沙金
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
                    text = "资产负债构成",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "点击可高亮查看",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OmniSegmentBar(
                segments = segments,
                selectedKey = selectedKey,
                onSegmentClick = { onSelectKey(it.key) },
                height = 16.dp,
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
                            .padding(horizontal = 8.dp, vertical = 7.dp),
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
                                text = String.format("%.1f%%", item.ratio * 100f),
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
    }
}

/**
 * 家庭成员资产对比卡：在家庭合并视角下直观呈现丈夫 / 妻子 / 家庭公用三方分布，点击即可切换至该成员视角。
 */
@Composable
internal fun FamilyMemberComparisonCard(
    roleBreakdowns: List<RoleAssetBreakdown>,
    hideAmount: Boolean,
    onSelectRole: (AccountRole) -> Unit,
    modifier: Modifier = Modifier,
) {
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
                    text = "成员资产分布",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "点击切换视角",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            roleBreakdowns.forEach { member ->
                val accentColor = when (member.role) {
                    AccountRole.HUSBAND -> MaterialTheme.colorScheme.primary
                    AccountRole.WIFE -> MaterialTheme.colorScheme.tertiary
                    AccountRole.FAMILY -> MaterialTheme.colorScheme.secondary
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectRole(member.role) }
                        .padding(vertical = 4.dp),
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
                            RoleBadge(role = member.role)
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
}

@Composable
internal fun AssetSectionHeader(
    title: String,
    subtitle: String,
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
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
internal fun AssetAccountRow(
    account: Account,
    hideAmount: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isCredit = account.type == AccountType.CREDIT_CARD
    val isInvest = account.type == AccountType.INVESTMENT
    val debt = account.debt
    val brandRes = BrandIcons.findBrandDrawable(account.iconKey, account.name)
    val badgeColors = accountTypeBadgeColors(account.type)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f, fill = false),
        ) {
            if (brandRes != null) {
                Image(
                    painter = painterResource(id = brandRes),
                    contentDescription = account.name,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(badgeColors.container),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = getCategoryIcon(account.iconKey),
                        contentDescription = null,
                        tint = badgeColors.content,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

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
                    RoleBadge(role = account.ownerRole)
                }
                if (isCredit && account.creditLimit.minor > 0) {
                    Text(
                        text = "授信 ${AccountAggregator.formatAmount(account.creditLimit, hideAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                    val avail = account.availableLimit ?: account.creditLimit
                    if (avail.minor > 0) {
                        Text(
                            text = "可用 ${AccountAggregator.formatAmount(avail, hideAmount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isGain) incomeColor() else expenseColor(),
                            fontWeight = FontWeight.Medium,
                        )
                    }
                } else {
                    Text(
                        text = AccountAggregator.formatAmount(account.balance, hideAmount),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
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
