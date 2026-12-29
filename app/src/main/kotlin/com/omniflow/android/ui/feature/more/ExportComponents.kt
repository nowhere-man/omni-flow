package com.omniflow.android.ui.feature.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.asRmb
import com.omniflow.android.ui.designsystem.components.AutoSizeNumber
import com.omniflow.android.ui.designsystem.components.OmniMetric
import com.omniflow.android.ui.designsystem.tokens.OmniShapeTokens
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.designsystem.tokens.OmniTypographyTokens
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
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
        shape = OmniShapeTokens.card,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(OmniSpacingTokens.small),
        ) {
            OmniMetric("导出笔数", "${result.exportedCount} 笔", Modifier.weight(1f))
            OmniMetric("总支出", Money(result.totalExpenseMinor).asRmb(), Modifier.weight(1f), expenseColor())
            OmniMetric("总收入", Money(result.totalIncomeMinor).asRmb(), Modifier.weight(1f), incomeColor())
        }
    }
}

@Composable
internal fun ExportPreviewRowItem(
    row: CsvExportPreviewRow,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    val isIncome = row.type == TransactionType.INCOME
    val amountPrefix = if (isIncome) "+" else "-"
    val metaText = listOf(row.ledgerName, row.accountName)
        .filter { it.isNotBlank() }
        .joinToString(" · ")

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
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
            Column(
                modifier = Modifier.fillMaxWidth(0.48f),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                AutoSizeNumber(
                    text = "$amountPrefix${Money(row.amountMinor).asRmb()}",
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isIncome) incomeColor() else expenseColor(),
                )
                AutoSizeNumber(
                    text = row.occurredAtText,
                    textAlign = TextAlign.End,
                    style = OmniTypographyTokens.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
