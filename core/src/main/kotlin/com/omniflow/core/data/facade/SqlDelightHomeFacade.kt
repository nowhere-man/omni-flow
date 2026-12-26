package com.omniflow.core.data.facade

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.db.TransactionRowsInRange
import com.omniflow.core.domain.facade.HomeFacade
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.CalendarDaySummary
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.DayTransactionGroup
import com.omniflow.core.domain.model.HomeQuery
import com.omniflow.core.domain.model.HomeState
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionDetailQuery
import com.omniflow.core.domain.model.TransactionDetailState
import com.omniflow.core.domain.model.TransactionListItem
import com.omniflow.core.domain.model.TransactionSummary
import com.omniflow.core.domain.model.TransactionSource
import com.omniflow.core.domain.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class SqlDelightHomeFacade(
    private val database: OmniFlowDatabase,
) : HomeFacade {
    override fun observeHome(query: HomeQuery): Flow<Result<HomeState>> = observeRows(query.scope, query.month)
        .map { rows -> runCatching { homeState(query, rows) } }

    override fun observeTransactionDetails(query: TransactionDetailQuery): Flow<Result<TransactionDetailState>> =
        observeRows(query.scope, query.date).map { rows -> runCatching {
            val items = rows.map(::toListItem).filter { query.type == null || it.type == query.type }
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
                            TransactionType.TRANSFER -> total
                        }
                    },
                items = items,
            )
        } }

    private fun observeRows(scope: LedgerScope, range: DateRange): Flow<List<TransactionRowsInRange>> =
        database.transactionQueries.transactionRowsInRange(
            start_inclusive = range.startInclusive.toEpochMilliseconds(),
            end_exclusive = range.endExclusive.toEpochMilliseconds(),
            ledger_filter = scope.ledgerIdOrNull(),
        ).asFlow().mapToList(Dispatchers.Default)

    private fun homeState(query: HomeQuery, rows: List<TransactionRowsInRange>): HomeState {
        val items = rows.map(::toListItem)
        val summary = items.asSequence()
            .filterNot(TransactionListItem::isExcluded)
            .fold(TransactionSummary(Money.Zero, Money.Zero)) { total, item ->
                when (item.type) {
                    TransactionType.EXPENSE -> total.copy(expenseTotal = total.expenseTotal + item.amount)
                    TransactionType.INCOME -> total.copy(incomeTotal = total.incomeTotal + item.amount)
                    TransactionType.TRANSFER -> total
                }
            }
        return HomeState(
            scope = query.scope,
            month = query.month,
            summary = summary,
            calendar = calendar(items),
            groups = groups(items),
        )
    }

    private fun calendar(
        items: List<TransactionListItem>,
    ): List<CalendarDaySummary> = items
        .asSequence()
        .filterNot(TransactionListItem::isExcluded)
        .groupBy { it.occurredAt.toLocalDateTime(AppTimeZone).date }
        .map { (date, entries) ->
            CalendarDaySummary(
                date = date,
                expenseTotal = entries.filter { it.type == TransactionType.EXPENSE }
                    .fold(Money.Zero) { total, item -> total + item.amount },
                incomeTotal = entries.filter { it.type == TransactionType.INCOME }
                    .fold(Money.Zero) { total, item -> total + item.amount },
            )
        }
        .sortedByDescending(CalendarDaySummary::date)
        .toList()

    private fun groups(items: List<TransactionListItem>): List<DayTransactionGroup> = items
        .filterNot(TransactionListItem::isExcluded)
        .groupBy { it.occurredAt.toLocalDateTime(AppTimeZone).date }
        .map { (date, entries) ->
            DayTransactionGroup(
                date = date,
                items = entries,
                expenseTotal = entries.filter { it.type == TransactionType.EXPENSE }
                    .fold(Money.Zero) { total, item -> total + item.amount },
                incomeTotal = entries.filter { it.type == TransactionType.INCOME }
                    .fold(Money.Zero) { total, item -> total + item.amount },
            )
        }
        .sortedByDescending(DayTransactionGroup::date)

    private fun toListItem(row: TransactionRowsInRange) = TransactionListItem(
        id = row.id,
        ledgerId = row.ledger_id,
        ledgerName = row.ledger_name,
        accountId = row.account_id,
        accountName = row.account_name,
        categoryId = row.category_id,
        categoryName = row.category_name,
        primaryCategoryName = row.primary_category_name,
        categoryIconKey = row.primary_category_icon_key,
        amount = Money(row.amount_minor),
        type = TransactionType.valueOf(row.type),
        occurredAt = Instant.fromEpochMilliseconds(row.occurred_at),
        note = row.note,
        isExcluded = row.is_excluded != 0L,
        source = row.external_source?.let(TransactionSource::valueOf),
        targetAccountId = row.target_account_id,
        targetAccountName = row.target_account_name,
    )

    private fun LedgerScope.ledgerIdOrNull(): String? = when (this) {
        LedgerScope.All -> null
        is LedgerScope.Single -> ledgerId
    }
}
