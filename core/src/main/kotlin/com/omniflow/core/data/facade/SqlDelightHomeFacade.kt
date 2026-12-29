package com.omniflow.core.data.facade

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.omniflow.core.data.local.toListItem
import com.omniflow.core.data.local.transactionRows
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.db.Transaction_detail
import com.omniflow.core.domain.facade.HomeFacade
import com.omniflow.core.domain.model.CalendarDaySummary
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.HomeQuery
import com.omniflow.core.domain.model.HomeState
import com.omniflow.core.domain.model.LedgerAggregator
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionDetailQuery
import com.omniflow.core.domain.model.TransactionDetailState
import com.omniflow.core.domain.model.TransactionListItem
import com.omniflow.core.domain.model.TransactionSummary
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.groupByDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class SqlDelightHomeFacade(
    private val database: OmniFlowDatabase,
) : HomeFacade {
    override fun observeHome(query: HomeQuery): Flow<Result<HomeState>> = observeRows(query.scope, query.month)
        .map { rows -> runCatching { homeState(query, rows) } }.flowOn(Dispatchers.Default)

    override fun observeTransactionDetails(query: TransactionDetailQuery): Flow<Result<TransactionDetailState>> =
        observeRows(query.scope, query.date).map { rows -> runCatching {
            val items = rows.asSequence()
                .filter { row ->
                    val typeOk = query.type == null || TransactionType.valueOf(row.type) == query.type
                    val primaryOk = query.primaryCategoryName == null || row.primary_category_name == query.primaryCategoryName
                    val secondaryOk = when {
                        query.secondaryCategoryName != null ->
                            row.category_id != row.primary_category_id && row.category_name == query.secondaryCategoryName
                        query.directPrimaryOnly -> row.category_id == row.primary_category_id
                        else -> true
                    }
                    val exclusionOk = query.primaryCategoryName == null || row.is_excluded == 0L
                    typeOk && primaryOk && secondaryOk && exclusionOk
                }
                .map(Transaction_detail::toListItem)
                .toList()
            TransactionDetailState(
                scope = query.scope,
                date = query.date,
                type = query.type,
                summary = items.asSequence()
                    .filterNot(TransactionListItem::isExcluded)
                    .fold(TransactionSummary(Money.Zero, Money.Zero)) { total, item ->
                        when (item.type) {
                            TransactionType.EXPENSE -> total.copy(expenseTotal = total.expenseTotal + item.amount)
                            TransactionType.INCOME -> total.copy(incomeTotal = total.incomeTotal + item.amount)
                        }
                    },
                items = items,
            )
        } }.flowOn(Dispatchers.Default)

    private fun observeRows(scope: LedgerScope, range: DateRange): Flow<List<Transaction_detail>> =
        database.transactionRows(scope, range).asFlow().mapToList(Dispatchers.Default)

    private fun homeState(query: HomeQuery, rows: List<Transaction_detail>): HomeState {
        val groups = rows.map(Transaction_detail::toListItem).groupByDay()
        val overview = LedgerAggregator.calculateOverview(groups)
        return HomeState(
            scope = query.scope,
            month = query.month,
            summary = TransactionSummary(overview.totalExpense, overview.totalIncome),
            calendar = groups.map { CalendarDaySummary(it.date, it.expenseTotal, it.incomeTotal) },
            groups = groups,
        )
    }
}
