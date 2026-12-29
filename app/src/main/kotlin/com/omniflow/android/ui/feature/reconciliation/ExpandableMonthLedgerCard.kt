package com.omniflow.android.ui.feature.reconciliation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniMetric
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot

/**
 * 年度月度台账卡片（使用有效角色口径 effectiveIncome，展示净资产与环比变化）
 */
@Composable
internal fun ExpandableMonthLedgerCard(
    snapshot: PeriodReconciliationSnapshot,
    shape: Shape,
    hideAmount: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember(snapshot.period) { mutableStateOf(false) }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, animationSpec = spring(), label = "month")

    Surface(
        shape = shape,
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
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp).rotate(rotation),
                    )
                }
            }

            if (snapshot.isRecorded) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OmniMetric("收入", AccountAggregator.formatAmount(snapshot.effectiveIncome, hideAmount), Modifier.weight(1f), incomeColor())
                    OmniMetric("支出", AccountAggregator.formatAmount(snapshot.derivedExpense, hideAmount), Modifier.weight(1f), expenseColor())
                    OmniMetric("净存", AccountAggregator.formatAmount(snapshot.netSavings, hideAmount), Modifier.weight(1f),
                        if (snapshot.netSavings.minor >= 0) incomeColor() else expenseColor())
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (snapshot.isRecorded) {
                        snapshot.roleSummaries
                            .filter { it.totalAssets.minor > 0L || it.totalLiabilities.minor > 0L || it.income.minor > 0L }
                            .forEach { summary ->
                                Text(
                                    text = "${summary.roleName}：净值 ${AccountAggregator.formatAmount(summary.netAssets, hideAmount)}（资产 ${AccountAggregator.formatAmount(summary.totalAssets, hideAmount)} · 负债 ${AccountAggregator.formatAmount(summary.totalLiabilities, hideAmount)}）",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                    }

                    FilledTonalButton(onClick = onSelect, modifier = Modifier.align(Alignment.End)) {
                        Text(if (snapshot.isRecorded) "进入该月对账明细" else "补录该月对账")
                    }
                }
            }
        }
    }
}
