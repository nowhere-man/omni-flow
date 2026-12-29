package com.omniflow.android.ui.feature.more

import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.asRmb
import com.omniflow.android.ui.expenseColor
import com.omniflow.android.ui.incomeColor
import com.omniflow.core.domain.model.CsvExportPreviewRow
import com.omniflow.core.domain.model.CsvExportResult
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionType

internal enum class ExportTimeSpan(val label: String) {
    ALL("全部日期"),
    THIS_MONTH("本月"),
    THIS_YEAR("本年"),
    CUSTOM("自定义"),
}

@Composable
internal fun ExportPreviewSummaryCard(
    result: CsvExportResult,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            SummaryMetricColumn(
                label = "导出笔数",
                value = "${result.exportedCount} 笔",
                valueColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            SummaryMetricColumn(
                label = "总支出",
                value = Money(result.totalExpenseMinor).asRmb(),
                valueColor = expenseColor(),
                modifier = Modifier.weight(1f),
            )
            SummaryMetricColumn(
                label = "总收入",
                value = Money(result.totalIncomeMinor).asRmb(),
                valueColor = incomeColor(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SummaryMetricColumn(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, style = OmniTypographyTokens.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ExportPreviewRowItem(
    row: CsvExportPreviewRow,
    modifier: Modifier = Modifier,
) {
    val isIncome = row.type == TransactionType.INCOME
    val amountPrefix = if (isIncome) "+" else "-"
    val metaText = listOf(row.ledgerName, row.accountName, row.occurredAtText)
        .filter { it.isNotBlank() }
        .joinToString(" · ")

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = OmniShapeTokens.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = row.categoryName.ifBlank { if (isIncome) "收入" else "支出" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (row.note.isNotBlank()) {
                    Text(
                        text = row.note,
                        style = OmniTypographyTokens.caption,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = metaText,
                    style = OmniTypographyTokens.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "$amountPrefix${Money(row.amountMinor).asRmb()}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isIncome) incomeColor() else expenseColor(),
            )
        }
    }
}
