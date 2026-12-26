package com.omniflow.android.ui.feature.reconciliation

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.omniflow.android.ui.designsystem.tokens.BrandIcons
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.accountTypeBadgeColors
import com.omniflow.android.ui.designsystem.tokens.getCategoryIcon
import com.omniflow.android.ui.expenseColor
import com.omniflow.android.ui.feature.account.RoleBadge
import com.omniflow.android.ui.incomeColor
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountSnapshotItem
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot
import com.omniflow.core.domain.model.ReconciliationAnnualReport
import com.omniflow.core.domain.model.RoleReconciliationSummary

/**
 * 月度盘点进度与快捷操作工作台卡片
 */
@Composable
internal fun ReconciliationProgressCard(
    period: String,
    isCurrentPeriod: Boolean,
    confirmedCount: Int,
    carriedForwardCount: Int,
    totalAccountCount: Int,
    onSnapshotAll: () -> Unit,
    onStartSequentialAudit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = if (totalAccountCount > 0) {
        (confirmedCount.toFloat() / totalAccountCount.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val isComplete = totalAccountCount > 0 && confirmedCount >= totalAccountCount

    Surface(
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (isComplete) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.FactCheck,
                        contentDescription = null,
                        tint = if (isComplete) incomeColor() else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = if (isComplete) "$period 盘点已完成" else "$period 账户盘点进度",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = when {
                                totalAccountCount == 0 -> "当前视角下暂无计入总资产的账户"
                                carriedForwardCount > 0 -> "已核对 $confirmedCount/$totalAccountCount · $carriedForwardCount 个沿用上期"
                                else -> "已核对 $confirmedCount / $totalAccountCount 个账户"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Surface(
                    shape = OmniShapeTokens.small,
                    color = if (isComplete) incomeColor().copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isComplete) incomeColor() else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            if (totalAccountCount > 0) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(OmniShapeTokens.extraSmall),
                    color = if (isComplete) incomeColor() else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (isCurrentPeriod) {
                        FilledTonalButton(
                            onClick = onSnapshotAll,
                            shape = OmniShapeTokens.button,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("一键快照")
                        }
                    }
                    Button(
                        onClick = onStartSequentialAudit,
                        shape = OmniShapeTokens.button,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FactCheck,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (confirmedCount == 0) "开始逐项盘点" else "继续核对")
                    }
                }
            }
        }
    }
}

/**
 * 月度对账核心结论看板（公式化呈现：期初 → 期末，收入 - 支出 = 净存）
 */
@Composable
internal fun MonthlyScorecardHero(
    snapshot: PeriodReconciliationSnapshot,
    selectedRole: AccountRole?,
    hideAmount: Boolean,
    onEditIncome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = OmniShapeTokens.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "${snapshot.period} ${selectedRole?.label ?: "家庭合并"}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                Surface(
                    shape = OmniShapeTokens.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.clickable(onClick = onEditIncome),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "录入收入",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "录入收入",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Hero: Net Savings + Savings Rate
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "本月净存（净资产增量）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val netSavingsStr = if (hideAmount) {
                        "••••••"
                    } else {
                        val prefix = if (snapshot.netSavings.minor > 0) "+" else ""
                        "$prefix${AccountAggregator.formatAmount(snapshot.netSavings, false)}"
                    }
                    Text(
                        text = netSavingsStr,
                        style = OmniText.amountHero,
                        color = if (snapshot.netSavings.minor >= 0) incomeColor() else expenseColor(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (snapshot.effectiveIncome.minor > 0 && !hideAmount) {
                        val ratePositive = snapshot.savingsRatePercent >= 0
                        val rateColor = if (ratePositive) incomeColor() else expenseColor()
                        Surface(
                            shape = OmniShapeTokens.small,
                            color = rateColor.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = "储蓄率 ${String.format("%.1f%%", snapshot.savingsRatePercent)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = rateColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                // Period-over-period bridge
                snapshot.previousNetAssets?.let { prevNet ->
                    Text(
                        text = "期初 ${AccountAggregator.formatAmount(prevNet, hideAmount)} → 期末 ${AccountAggregator.formatAmount(snapshot.netAssets, hideAmount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            // 3 Core Columns: Scoped Income, Derived Expense, Period-End Net Worth
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.clickable(onClick = onEditIncome),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "本月收入",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = AccountAggregator.formatAmount(snapshot.effectiveIncome, hideAmount),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = incomeColor(),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "倒推支出",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = AccountAggregator.formatAmount(snapshot.derivedExpense, hideAmount),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = expenseColor(),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "月末净资产",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = AccountAggregator.formatAmount(snapshot.netAssets, hideAmount),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/**
 * 本期单账户快照明细行（放在 OmniSettingsGroup 内）
 */
@Composable
internal fun AccountSnapshotRow(
    account: Account,
    item: AccountSnapshotItem?,
    hideAmount: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val brandRes = BrandIcons.findBrandDrawable(account.iconKey, account.name)
    val badgeColors = accountTypeBadgeColors(account.type)
    val isCredit = account.type == AccountType.CREDIT_CARD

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
                        .clip(OmniShapeTokens.small),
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

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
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

                // Audit status pill
                val (statusText, statusColor) = when {
                    item == null -> "待盘点" to MaterialTheme.colorScheme.onSurfaceVariant
                    item.isCarriedForward -> "沿用上期 · 待核对" to MaterialTheme.colorScheme.tertiary
                    else -> "已核对" to incomeColor()
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (item?.isCarriedForward == true) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = if (item?.isCarriedForward == false) FontWeight.Medium else FontWeight.Normal,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (item != null) {
                    val primaryText = if (isCredit) {
                        if (item.entry.debt.minor > 0) {
                            "欠款 ${AccountAggregator.formatAmount(item.entry.debt, hideAmount)}"
                        } else "无欠款"
                    } else {
                        AccountAggregator.formatAmount(item.netValue, hideAmount)
                    }
                    Text(
                        text = primaryText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isCredit && item.entry.debt.minor > 0) expenseColor() else MaterialTheme.colorScheme.onSurface,
                    )
                    val delta = item.deltaFromPrevious
                    if (delta != null && delta.minor != 0L && !hideAmount) {
                        val isUp = delta.minor > 0L
                        Text(
                            text = "${if (isUp) "+" else ""}${AccountAggregator.formatAmount(delta, false)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = if (isUp) incomeColor() else expenseColor(),
                        )
                    }
                } else {
                    Text(
                        text = "点击核对",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "核对",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * 家庭角色对账构成卡（清晰区分流动存款、投资理财、负债欠款与净资产；角色筛选时自动聚焦）
 */
@Composable
internal fun RoleBreakdownCard(
    snapshot: PeriodReconciliationSnapshot,
    selectedRole: AccountRole?,
    hideAmount: Boolean,
    modifier: Modifier = Modifier,
) {
    val rolesToShow = when (selectedRole) {
        AccountRole.HUSBAND -> listOf(snapshot.husbandSummary)
        AccountRole.WIFE -> listOf(snapshot.wifeSummary)
        AccountRole.FAMILY -> listOf(snapshot.familySummary)
        null -> buildList {
            add(snapshot.husbandSummary)
            add(snapshot.wifeSummary)
            if (snapshot.familySummary.totalAssets.minor > 0 || snapshot.familySummary.totalLiabilities.minor > 0) {
                add(snapshot.familySummary)
            }
        }
    }

    Surface(
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (selectedRole == null) "家庭成员对账构成" else "${selectedRole.label}对账构成",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            if (rolesToShow.size >= 2 && selectedRole == null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    RoleSummaryBlock(
                        summary = rolesToShow[0],
                        hideAmount = hideAmount,
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    RoleSummaryBlock(
                        summary = rolesToShow[1],
                        hideAmount = hideAmount,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rolesToShow.size > 2) {
                    RoleSummaryBlock(
                        summary = rolesToShow[2],
                        hideAmount = hideAmount,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                        accentColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                val single = rolesToShow.first()
                val (bg, accent) = when (single.role) {
                    AccountRole.HUSBAND -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) to MaterialTheme.colorScheme.primary
                    AccountRole.WIFE -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f) to MaterialTheme.colorScheme.tertiary
                    AccountRole.FAMILY -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f) to MaterialTheme.colorScheme.secondary
                }
                RoleSummaryBlock(
                    summary = single,
                    hideAmount = hideAmount,
                    containerColor = bg,
                    accentColor = accent,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun RoleSummaryBlock(
    summary: RoleReconciliationSummary,
    hideAmount: Boolean,
    containerColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(OmniShapeTokens.mediumSmall)
            .background(containerColor)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = summary.role.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = accentColor,
        )
        if (summary.income.minor > 0) {
            MetricLine("收入", AccountAggregator.formatAmount(summary.income, hideAmount), incomeColor())
        }
        MetricLine("流动存款", AccountAggregator.formatAmount(summary.depositAssets, hideAmount))
        if (summary.investmentValue.minor > 0) {
            MetricLine("投资理财", AccountAggregator.formatAmount(summary.investmentValue, hideAmount))
        }
        MetricLine(
            "负债欠款",
            AccountAggregator.formatAmount(summary.totalLiabilities, hideAmount),
            if (summary.totalLiabilities.minor > 0) expenseColor() else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 2.dp),
            color = accentColor.copy(alpha = 0.2f),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "净资产",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
            )
            Text(
                text = AccountAggregator.formatAmount(summary.netAssets, hideAmount),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accentColor,
            )
        }
    }
}

@Composable
private fun MetricLine(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = valueColor,
        )
    }
}

/**
 * 月度备忘卡片（归口在对账中心）
 */
@Composable
internal fun ReconciliationNotesCard(
    notes: String,
    onEditNotes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onEditNotes),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Notes,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "月度财务备忘",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "编辑备忘",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }

            Text(
                text = if (notes.isNotBlank()) notes else "暂无本月备忘，点击记录大额收支、转账或奖金说明",
                style = MaterialTheme.typography.bodySmall,
                color = if (notes.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 年度核心成绩单卡片
 */
@Composable
internal fun AnnualSummaryCard(
    report: ReconciliationAnnualReport,
    selectedRole: AccountRole?,
    hideAmount: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "${report.year}年 ${selectedRole?.label ?: "家庭合并"}年度成绩单",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "已记录 ${report.recordedMonthsCount} 个月对账快照",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (report.totalAnnualIncome.minor > 0 && !hideAmount) {
                    val isPos = report.averageSavingsRate >= 0
                    val color = if (isPos) incomeColor() else expenseColor()
                    Surface(
                        shape = OmniShapeTokens.small,
                        color = color.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "储蓄率 ${String.format("%.1f%%", report.averageSavingsRate)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = color,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "年度总收入",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = AccountAggregator.formatAmount(report.totalAnnualIncome, hideAmount),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = incomeColor(),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "年度倒推支出",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = AccountAggregator.formatAmount(report.totalAnnualExpense, hideAmount),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = expenseColor(),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "最新净资产",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = AccountAggregator.formatAmount(report.yearEndNetAssets, hideAmount),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (selectedRole == null && (report.husbandAnnualIncome.minor > 0L || report.wifeAnnualIncome.minor > 0L)) {
                Surface(
                    shape = OmniShapeTokens.mediumSmall,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${AccountRole.HUSBAND.label}全年收入 ${AccountAggregator.formatAmount(report.husbandAnnualIncome, hideAmount)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${AccountRole.WIFE.label}全年收入 ${AccountAggregator.formatAmount(report.wifeAnnualIncome, hideAmount)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (report.recordedMonthsCount > 0 && !hideAmount) {
                val growth = report.annualNetWorthGrowth
                val isUp = growth.minor >= 0L
                val growthColor = if (isUp) incomeColor() else expenseColor()
                Surface(
                    shape = OmniShapeTokens.mediumSmall,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "年内净资产变动",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${if (isUp) "+" else ""}${AccountAggregator.formatAmount(growth, false)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = growthColor,
                        )
                    }
                }
            }
        }
    }
}
