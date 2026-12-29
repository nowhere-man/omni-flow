package com.omniflow.android.ui.feature.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.omniflow.android.ui.asRmb
import com.omniflow.android.ui.designsystem.components.AutoSizeNumber
import com.omniflow.android.ui.designsystem.components.OmniChoice
import com.omniflow.android.ui.designsystem.components.OmniChoiceRow
import com.omniflow.android.ui.designsystem.components.OmniSheetScaffold
import com.omniflow.android.ui.designsystem.components.SideBySideBarChart
import com.omniflow.android.ui.designsystem.components.SideBySideBarPoint
import com.omniflow.android.ui.designsystem.components.segmentedItemShape
import com.omniflow.android.ui.designsystem.tokens.OmniSpacingTokens
import com.omniflow.android.ui.designsystem.tokens.expenseColor
import com.omniflow.android.ui.designsystem.tokens.incomeColor
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.StatementTable
import com.omniflow.core.domain.model.TransactionType

private enum class StatementFilter(val label: String, val type: TransactionType?) {
    ALL("全部", null), INCOME("收入", TransactionType.INCOME), EXPENSE("支出", TransactionType.EXPENSE)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementTableSheet(
    state: StatementSheetState,
    onYearChange: (Int) -> Unit,
    onMonthClick: (StatementTable, Int, TransactionType?) -> Unit,
    onDismiss: () -> Unit,
) {
    var filter by remember { mutableStateOf(StatementFilter.ALL) }
    val (year, table, error) = state
    val points = remember(table) {
        table?.months.orEmpty().map { month ->
            SideBySideBarPoint(
                id = month.month.toString(),
                label = "${month.month}月",
                primaryValue = month.income.minor,
                secondaryValue = month.expense.minor,
                primaryFormatted = month.income.asRmb(),
                secondaryFormatted = month.expense.asRmb(),
                balanceFormatted = month.netIncome.asRmb(),
                contentDescription = "${month.month}月，收入${month.income.asRmb()}，支出${month.expense.asRmb()}，结余${month.netIncome.asRmb()}",
            )
        }
    }
    OmniSheetScaffold(
        title = "$year 年账单",
        onDismiss = onDismiss,
        cancelText = "关闭",
        scrollable = false,
        trailingAction = {
            IconButton(enabled = !state.loading, onClick = { onYearChange(year - 1) }) {
                Icon(Icons.Default.ArrowBackIosNew, "上一年")
            }
            IconButton(enabled = !state.loading, onClick = { onYearChange(year + 1) }) {
                Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, "下一年")
            }
        },
    ) {
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (error != null) {
            Text(error, color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { onYearChange(year) }) { Text("重试") }
        }
        OmniChoiceRow(Modifier.fillMaxWidth()) {
            StatementFilter.entries.forEachIndexed { index, item ->
                OmniChoice(index, StatementFilter.entries.size, filter == item, onClick = { filter = item }) {
                    Text(item.label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (table == null) return@OmniSheetScaffold
        LazyColumn(verticalArrangement = Arrangement.spacedBy(OmniSpacingTokens.intraGroupSpacing)) {
            item("chart") {
                SideBySideBarChart(
                    points = points,
                    primaryColor = incomeColor(),
                    secondaryColor = expenseColor(),
                    showIncome = filter != StatementFilter.EXPENSE,
                    showExpense = filter != StatementFilter.INCOME,
                    onPointSelect = { point -> point?.let { onMonthClick(table, it.id.toInt(), filter.type) } },
                )
            }
            stickyHeader("header") {
                Row(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                ) {
                    Text("月份", Modifier.width(46.dp), style = MaterialTheme.typography.labelMedium)
                    if (filter != StatementFilter.EXPENSE) Header("收入")
                    if (filter != StatementFilter.INCOME) Header("支出")
                    if (filter == StatementFilter.ALL) Header("结余")
                }
            }
            item("total") {
                StatementRow("全年", table.total.incomeTotal, table.total.expenseTotal, filter, 0, table.months.size)
            }
            itemsIndexed(table.months, key = { _, month -> month.month }) { index, month ->
                StatementRow("${month.month}月", month.income, month.expense, filter, index + 1, table.months.size) {
                    onMonthClick(table, month.month, filter.type)
                }
            }
        }
    }
}

@Composable
private fun RowScope.Header(label: String) {
    Text(label, Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun StatementRow(
    label: String,
    income: Money,
    expense: Money,
    filter: StatementFilter,
    index: Int,
    lastIndex: Int,
    onClick: (() -> Unit)? = null,
) {
    val total = index == 0
    val style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (total) FontWeight.Bold else FontWeight.Normal)
    Row(
        Modifier.fillMaxWidth().clip(segmentedItemShape(index, lastIndex))
            .background(if (total) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 48.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.width(46.dp), style = style)
        if (filter != StatementFilter.EXPENSE) {
            AutoSizeNumber(income.asRmb(), Modifier.weight(1f), style, incomeColor(), TextAlign.End)
        }
        if (filter != StatementFilter.INCOME) {
            AutoSizeNumber(expense.asRmb(), Modifier.weight(1f), style, expenseColor(), TextAlign.End)
        }
        if (filter == StatementFilter.ALL) {
            val net = income - expense
            AutoSizeNumber(net.asRmb(), Modifier.weight(1f), style, if (net >= Money.Zero) incomeColor() else expenseColor(), TextAlign.End)
        }
    }
}
