package com.omniflow.android.ui.feature.reconciliation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.expenseColor
import com.omniflow.android.ui.incomeColor
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot

/**
 * 年度月度台账卡片（使用有效角色口径 effectiveIncome，展示净资产与环比变化）
 */
@Composable
internal fun ExpandableMonthLedgerCard(
    snapshot: PeriodReconciliationSnapshot,
    hideAmount: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = OmniShapeTokens.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .clickable { expanded = !expanded }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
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
                    Text(
                        text = snapshot.period,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (!snapshot.isRecorded) {
                        Surface(
                            shape = OmniShapeTokens.extraSmall,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = "未对账",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    } else if (snapshot.meta.notes.isNotBlank()) {
                        Surface(
                            shape = OmniShapeTokens.extraSmall,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        ) {
                            Text(
                                text = "有备忘",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = AccountAggregator.formatAmount(snapshot.netAssets, hideAmount),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (snapshot.isRecorded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "收入 ${AccountAggregator.formatAmount(snapshot.effectiveIncome, hideAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = incomeColor(),
                    )
                    Text(
                        text = "支出 ${AccountAggregator.formatAmount(snapshot.derivedExpense, hideAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = expenseColor(),
                    )
                    val netSavingsText = if (hideAmount) {
                        "净存 ••••••"
                    } else {
                        val sign = if (snapshot.netSavings.minor > 0) "+" else ""
                        "净存 $sign${AccountAggregator.formatAmount(snapshot.netSavings, false)}"
                    }
                    Text(
                        text = netSavingsText,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (snapshot.netSavings.minor >= 0) incomeColor() else expenseColor(),
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    if (snapshot.meta.notes.isNotBlank()) {
                        Surface(
                            shape = OmniShapeTokens.small,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "备忘：${snapshot.meta.notes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    if (snapshot.isRecorded) {
                        Text(
                            text = "${AccountRole.HUSBAND.label}：净值 ${AccountAggregator.formatAmount(snapshot.husbandSummary.netAssets, hideAmount)}（资产 ${AccountAggregator.formatAmount(snapshot.husbandSummary.totalAssets, hideAmount)} · 负债 ${AccountAggregator.formatAmount(snapshot.husbandSummary.totalLiabilities, hideAmount)}）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${AccountRole.WIFE.label}：净值 ${AccountAggregator.formatAmount(snapshot.wifeSummary.netAssets, hideAmount)}（资产 ${AccountAggregator.formatAmount(snapshot.wifeSummary.totalAssets, hideAmount)} · 负债 ${AccountAggregator.formatAmount(snapshot.wifeSummary.totalLiabilities, hideAmount)}）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (snapshot.familySummary.totalAssets.minor > 0 || snapshot.familySummary.totalLiabilities.minor > 0) {
                            Text(
                                text = "${AccountRole.FAMILY.label}：净值 ${AccountAggregator.formatAmount(snapshot.familySummary.netAssets, hideAmount)}（资产 ${AccountAggregator.formatAmount(snapshot.familySummary.totalAssets, hideAmount)} · 负债 ${AccountAggregator.formatAmount(snapshot.familySummary.totalLiabilities, hideAmount)}）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Text(
                        text = if (snapshot.isRecorded) "进入该月对账明细 →" else "补录该月对账 →",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.End)
                            .clickable(onClick = onSelect)
                            .padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
}
