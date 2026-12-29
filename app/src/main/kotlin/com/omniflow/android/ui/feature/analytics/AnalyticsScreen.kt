@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.omniflow.android.ui.feature.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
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
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
) {
    val dashboard = state.dashboard?.takeIf {
        it.query.scope == state.scope && it.query.range == state.range
    }

    if (state.isLoading && dashboard == null) {
        Box(
            modifier = modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            LoadingIndicator()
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
        if (dashboard != null) {
            item("FinancialInsightCard") {
                FinancialInsightCard(
                    insight = dashboard.insight,
                    onClick = dashboard.insight.transactionId?.let { id -> { onTransactionClick(id) } }
                        ?: dashboard.insight.categoryId?.let { id -> { onCategoryClick(id) } },
                )
            }

            item("HealthSummaryCard") {
                HealthSummaryCard(
                    healthSummary = dashboard.healthSummary,
                    onSummaryClick = { type ->
                        onSummaryClick(TransactionDetailQuery(dashboard.query.scope, dashboard.query.range, type))
                    },
                )
            }

            item("TrendBarChartCard") {
                key(dashboard.query.scope) {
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
            }

            item("CategoryDiffCard") {
                CategoryDiffCard(
                    categoryDiffs = dashboard.categoryDiffs,
                    currentSummary = dashboard.summary,
                    previousSummary = dashboard.previousSummary,
                    onCategoryClick = onCategoryClick,
                )
            }

            item("CategoryShareCard") {
                CategoryShareCard(
                    categoryBreakdowns = dashboard.categoryBreakdowns,
                    selectedType = dashboard.query.categoryShareType,
                    onTypeChange = onCategoryShareTypeChange,
                    onCategoryClick = onCategoryClick,
                )
            }

            item("TopExpensesCard") {
                TopExpensesCard(
                    rankingItems = dashboard.ranking,
                    selectedType = dashboard.query.rankingType,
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
            loading = state.loadingStatement,
            error = state.statementError,
            onYearChange = onViewStatementTable,
            onMonthClick = { month -> onStatementMonth(table.year, month) },
            onDismiss = onDismissStatementTable,
        )
    }
}
