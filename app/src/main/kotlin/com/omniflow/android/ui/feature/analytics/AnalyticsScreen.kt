@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.omniflow.android.ui.feature.analytics

import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.material3.LoadingIndicator
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.designsystem.components.OmniEmptyState
import com.omniflow.android.ui.readableContentWidth
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.TransactionDetailQuery
import com.omniflow.core.domain.model.TransactionType

@Composable
fun AnalyticsScreen(
    state: AnalyticsUiState,
    onScopeChange: (LedgerScope) -> Unit,
    onRangeModeChange: (AnalyticsRangeMode) -> Unit,
    onShiftRange: (Long) -> Unit,
    onResetRange: () -> Unit,
    onCustomRangeSelected: (DateRange) -> Unit,
    onCategoryShareTypeChange: (TransactionType) -> Unit,
    onRankingTypeChange: (TransactionType) -> Unit,
    onCategoryClick: (String) -> Unit,
    onTransactionClick: (String) -> Unit,
    onSummaryClick: (TransactionDetailQuery) -> Unit,
    onViewStatementTable: (Int) -> Unit,
    onDismissStatementTable: () -> Unit,
    onStatementMonth: (Int, Int) -> Unit,
    onRetry: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val dashboard = state.dashboard

    if (state.isLoading && dashboard == null) {
        Box(
            modifier = modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LoadingIndicator()
                OmniEmptyState(
                    message = "正在生成统计分析…",
                )
            }
        }
        return
    }

    if (state.error != null && dashboard == null) {
        Box(
            modifier = modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            OmniEmptyState(
                message = "加载统计失败",
                subtitle = state.error,
                actionLabel = "重试",
                onAction = onRetry,
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .readableContentWidth()
            .fillMaxHeight()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
    ) {
        // 1. A1: Control Header (Ledger Scope Pill + Compact Date Range Controller)
        stickyHeader(key = "controls") {
            AnalyticsControlHeader(
                modifier = Modifier.background(MaterialTheme.colorScheme.surface),
                scope = state.scope,
                ledgers = state.ledgers,
                rangeMode = state.rangeMode,
                range = state.range,
                onScopeChange = onScopeChange,
                onRangeModeChange = onRangeModeChange,
                onShiftRange = onShiftRange,
                onResetRange = onResetRange,
                onCustomRangeSelected = onCustomRangeSelected,
            )
        }

        if (state.isLoading) {
            item("progress") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        }
        state.error?.let { error ->
            item("error") {
                TextButton(onClick = onRetry) { Text(error, color = MaterialTheme.colorScheme.error) }
            }
        }
        if (dashboard != null && dashboard.query.scope == state.scope && dashboard.query.range == state.range) {
            // 2. A2: Hero Insight Card
            item("FinancialInsightCard") {
                FinancialInsightCard(
                    insight = dashboard.insight,
                    onClick = dashboard.insight.transactionId?.let { id -> { onTransactionClick(id) } }
                        ?: dashboard.insight.categoryId?.let { id -> { onCategoryClick(id) } },
                )
            }

            // 3. A3: Health Summary Card
            item("HealthSummaryCard") {
                HealthSummaryCard(
                    healthSummary = dashboard.healthSummary,
                    onSummaryClick = { type ->
                        onSummaryClick(TransactionDetailQuery(dashboard.query.scope, dashboard.query.range, type))
                    },
                )
            }

            // 4. A4: Trend Bar Chart Card (Adaptive Side-by-side with Tooltip)
            item("TrendBarChartCard") {
                TrendBarChartCard(
                    trendData = dashboard.trend,
                    rangeMode = state.rangeMode,
                    onViewStatementTable = {
                        onViewStatementTable(dashboard.yearStatement.year)
                    },
                    onPointClick = { index ->
                        onSummaryClick(TransactionDetailQuery(dashboard.query.scope, dashboard.trend.pointRange(index)))
                    },
                )
            }

            // 5. A5: Category Expense Diff Card (Horizontal Diverging Bars)
            item("CategoryDiffCard") {
                CategoryDiffCard(
                    categoryDiffs = dashboard.categoryDiffs,
                    currentSummary = dashboard.summary,
                    previousSummary = dashboard.previousSummary,
                    onCategoryClick = onCategoryClick,
                )
            }

            // 6. A6: Category Share Card (Donut + ListItem Breakdown)
            item("CategoryShareCard") {
                CategoryShareCard(
                    categoryBreakdowns = dashboard.categoryBreakdowns,
                    selectedType = state.categoryShareType,
                    onTypeChange = onCategoryShareTypeChange,
                    onCategoryClick = onCategoryClick,
                )
            }

            // 7. A7: Top Expenses Ranking Card
            item("TopExpensesCard") {
                TopExpensesCard(
                    rankingItems = dashboard.ranking,
                    selectedType = state.rankingType,
                    onTypeChange = onRankingTypeChange,
                    onTransactionClick = onTransactionClick,
                )
            }
        }
    }

    // Modal Statement Table Sheet
    state.statementTable?.let { table ->
        StatementTableSheet(
            table = table,
            onYearChange = onViewStatementTable,
            onMonthClick = { month -> onStatementMonth(table.year, month) },
            onDismiss = onDismissStatementTable,
        )
    }
}
