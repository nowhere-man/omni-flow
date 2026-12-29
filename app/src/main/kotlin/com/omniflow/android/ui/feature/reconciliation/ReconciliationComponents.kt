package com.omniflow.android.ui.feature.reconciliation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omniflow.android.ui.OmniText
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.expenseColor
import com.omniflow.android.ui.feature.account.AccountIconBadge
import com.omniflow.android.ui.feature.account.RoleBadge
import com.omniflow.android.ui.formatPercent
import com.omniflow.android.ui.incomeColor
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountSnapshotItem
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot
import com.omniflow.core.domain.model.ReconciliationAnnualReport
import com.omniflow.core.domain.model.RoleId

/**
 * 月度对账主卡：核心收支净存 + 核对进度。
 * 支持开始核对、继续核对以及完成后重新核对（覆盖更新当月最新值）；点击「本月收入」即可录入或追加多笔收入。
 */
@Composable
internal fun MonthlyReconciliationCard(
    snapshot: PeriodReconciliationSnapshot?,
    totalAccountCount: Int,
    hideAmount: Boolean,
    onEditIncome: () -> Unit,
    onStartSequentialAudit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val confirmedCount = snapshot?.confirmedAccountCount ?: 0
    val remainingCount = (totalAccountCount - confirmedCount).coerceAtLeast(0)
    val progress = if (totalAccountCount > 0) {
        (confirmedCount.toFloat() / totalAccountCount.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val isComplete = totalAccountCount > 0 && confirmedCount >= totalAccountCount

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
                Surface(
                    shape = OmniShapeTokens.small,
                    color = if (isComplete) incomeColor().copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = if (isComplete) Icons.Default.CheckCircle else Icons.AutoMirrored.Filled.FactCheck,
                            contentDescription = null,
                            tint = if (isComplete) incomeColor() else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (isComplete) "已完成核对" else "已核对 $confirmedCount/$totalAccountCount",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isComplete) incomeColor() else MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }

                if (snapshot != null && snapshot.effectiveIncome.minor > 0 && !hideAmount) {
                    val rateColor = if (snapshot.savingsRatePercent >= 0) incomeColor() else expenseColor()
                    Surface(
                        shape = OmniShapeTokens.small,
                        color = rateColor.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "储蓄率 ${formatPercent(snapshot.savingsRatePercent)}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = rateColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (snapshot != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "本月净存",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .clip(OmniShapeTokens.small)
                            .clickable(onClick = onEditIncome)
                            .padding(end = 6.dp, top = 2.dp, bottom = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "收入",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "录入收入",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp),
                            )
                        }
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
                            text = "支出",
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
                            text = "净资产",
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

            if (totalAccountCount > 0) {
                if (!isComplete) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(OmniShapeTokens.extraSmall),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        strokeCap = StrokeCap.Round,
                    )

                    Button(
                        onClick = onStartSequentialAudit,
                        shape = OmniShapeTokens.button,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FactCheck,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (confirmedCount == 0) "开始核对" else "继续核对（剩 $remainingCount 个）",
                        )
                    }
                } else {
                    FilledTonalButton(
                        onClick = onStartSequentialAudit,
                        shape = OmniShapeTokens.button,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("重新核对")
                    }
                }
            }
        }
    }
}

/**
 * 本期资产构成摘要卡：查看当月或任意历史月份时，呈现该账期的流动存款、投资理财（含盈亏）与负债欠款。
 */
@Composable
internal fun PeriodAssetCompositionCard(
    snapshot: PeriodReconciliationSnapshot,
    hideAmount: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "资产",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = AccountAggregator.formatAmount(snapshot.depositAssets, hideAmount),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "理财投资",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = AccountAggregator.formatAmount(snapshot.investmentValue, hideAmount),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (snapshot.totalProfitLoss.minor != 0L && !hideAmount) {
                    val isGain = snapshot.totalProfitLoss.minor > 0L
                    Text(
                        text = "${if (isGain) "+" else ""}${AccountAggregator.formatAmount(snapshot.totalProfitLoss, false)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isGain) incomeColor() else expenseColor(),
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "负债",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = AccountAggregator.formatAmount(snapshot.totalLiabilities, hideAmount),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (snapshot.totalLiabilities.minor > 0L) expenseColor() else MaterialTheme.colorScheme.onSurface,
                )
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
    roleName: String = AccountRole.displayNameFor(account.ownerRole, AccountRole.DefaultRoles),
) {
    val isCreditOnly = account.isCreditOnly
    val isDualBank = account.hasCredit && !isCreditOnly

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
            AccountIconBadge(account = account, size = 36.dp)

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
                    RoleBadge(roleId = account.ownerRole, roleName = roleName)
                }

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
                    val primaryText = if (isCreditOnly) {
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
                        color = if (isCreditOnly && item.entry.debt.minor > 0) expenseColor() else MaterialTheme.colorScheme.onSurface,
                    )
                    if (isDualBank && item.entry.debt.minor > 0 && !hideAmount) {
                        Text(
                            text = "储蓄 ${AccountAggregator.formatAmount(item.entry.deposit, false)} · 欠 ${AccountAggregator.formatAmount(item.entry.debt, false)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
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
 * 年度统计分析卡片：总计 + 月均统计 + 年内净资产变动（含增长率）+ 成员收入分布。
 */
@Composable
internal fun AnnualSummaryCard(
    report: ReconciliationAnnualReport,
    roles: List<AccountRole>,
    selectedRoleId: RoleId?,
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
            if (report.totalAnnualIncome.minor > 0 && !hideAmount) {
                val isPos = report.averageSavingsRate >= 0
                val color = if (isPos) incomeColor() else expenseColor()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Surface(
                        shape = OmniShapeTokens.small,
                        color = color.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "储蓄率 ${formatPercent(report.averageSavingsRate)}",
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
                        text = "总收入",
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
                        text = "总支出",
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
                        text = "净资产",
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

            if (report.recordedMonthsCount > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "月均收入",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = AccountAggregator.formatAmount(report.averageMonthlyIncome, hideAmount),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "月均支出",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = AccountAggregator.formatAmount(report.averageMonthlyExpense, hideAmount),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "月均净存",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val avgSav = report.averageMonthlySavings
                        Text(
                            text = AccountAggregator.formatAmount(avgSav, hideAmount),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (avgSav.minor >= 0L) incomeColor() else expenseColor(),
                        )
                    }
                }
            }

            val nonZeroAnnualIncomes = report.roleAnnualIncomes.filterValues { it.minor > 0L }
            if (selectedRoleId == null && nonZeroAnnualIncomes.isNotEmpty()) {
                Surface(
                    shape = OmniShapeTokens.mediumSmall,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        nonZeroAnnualIncomes.entries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                pair.forEach { (rId, income) ->
                                    Text(
                                        text = "${AccountRole.displayNameFor(rId, roles)}全年收入 ${AccountAggregator.formatAmount(income, hideAmount)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (report.recordedMonthsCount > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                val growthTextStyle = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val incRate = report.annualIncomeGrowthPercent
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "收入涨幅",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = when {
                                hideAmount -> "••"
                                incRate == null -> "--"
                                else -> formatPercent(incRate, signed = true)
                            },
                            style = growthTextStyle,
                            color = when {
                                incRate == null || hideAmount -> MaterialTheme.colorScheme.onSurfaceVariant
                                incRate >= 0 -> incomeColor()
                                else -> expenseColor()
                            },
                        )
                    }

                    val expRate = report.annualExpenseGrowthPercent
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "支出涨幅",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = when {
                                hideAmount -> "••"
                                expRate == null -> "--"
                                else -> formatPercent(expRate, signed = true)
                            },
                            style = growthTextStyle,
                            color = when {
                                expRate == null || hideAmount -> MaterialTheme.colorScheme.onSurfaceVariant
                                expRate > 0 -> expenseColor()
                                else -> incomeColor()
                            },
                        )
                    }

                    val netRate = report.annualGrowthRatePercent
                    val growth = report.annualNetWorthGrowth
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "净资产涨幅",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = when {
                                hideAmount -> "••"
                                netRate != null -> formatPercent(netRate, signed = true)
                                growth.minor != 0L -> "${if (growth.minor > 0) "+" else ""}${AccountAggregator.formatAmount(growth, false)}"
                                else -> "--"
                            },
                            style = growthTextStyle,
                            color = when {
                                hideAmount || (netRate == null && growth.minor == 0L) -> MaterialTheme.colorScheme.onSurfaceVariant
                                (netRate ?: growth.minor.toDouble()) >= 0 -> incomeColor()
                                else -> expenseColor()
                            },
                        )
                    }
                }
            }
        }
    }
}
