package com.omniflow.android.ui.feature.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.asRmb
import com.omniflow.android.ui.designsystem.components.AutoSizeAmount
import com.omniflow.android.ui.designsystem.components.OmniMetric
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.core.domain.model.FinancialHealthSummary
import com.omniflow.core.domain.model.TransactionType
import java.util.Locale

@Composable
fun HealthSummaryCard(
    healthSummary: FinancialHealthSummary,
    modifier: Modifier = Modifier,
    onSummaryClick: ((TransactionType?) -> Unit)? = null,
) {
    val isNetPositive = healthSummary.netSavings.minor >= 0L
    val savingsColor = if (isNetPositive) incomeColor() else expenseColor()
    val rate = healthSummary.savingsRatePercentage

    val rateLabel = if (rate != null) {
        val formatted = String.format(Locale.US, "%.1f", kotlin.math.abs(rate))
        if (rate >= 0.0) "结余率 $formatted%" else "超支 $formatted%"
    } else {
        "结余率 --"
    }

    AnalyticsCard(modifier, spacing = 16.dp) {
        // Main Hero Row: Net Savings + Savings Rate Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "净结余",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AutoSizeAmount(
                    text = healthSummary.netSavings.asRmb(),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = savingsColor,
                )
            }

            Surface(
                shape = CircleShape,
                color = if (isNetPositive) {
                    incomeColor().copy(alpha = 0.12f)
                } else {
                    expenseColor().copy(alpha = 0.12f)
                },
            ) {
                Text(
                    text = rateLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = savingsColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        // Sub-indicators: Total Income | Total Expense | Daily Average
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OmniMetric("总收入", healthSummary.income.asRmb(), Modifier.weight(1f), incomeColor(),
                onClick = onSummaryClick?.let { { it(TransactionType.INCOME) } })
            OmniMetric("总支出", healthSummary.expense.asRmb(), Modifier.weight(1f), expenseColor(),
                onClick = onSummaryClick?.let { { it(TransactionType.EXPENSE) } })
            OmniMetric("日均支出", healthSummary.dailyAverageExpense.asRmb(), Modifier.weight(1f))
        }
    }
}
