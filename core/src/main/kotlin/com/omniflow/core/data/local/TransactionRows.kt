package com.omniflow.core.data.local

import app.cash.sqldelight.Query
import app.cash.sqldelight.db.QueryResult
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.db.Transaction_detail
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionListItem
import com.omniflow.core.domain.model.TransactionSource
import com.omniflow.core.domain.model.TransactionTag
import com.omniflow.core.domain.model.TransactionType
import kotlinx.datetime.Instant

internal fun OmniFlowDatabase.transactionRows(scope: LedgerScope, range: DateRange) = with(transactionQueries) {
    val start = range.startInclusive.toEpochMilliseconds()
    val end = range.endExclusive.toEpochMilliseconds()
    when (scope) {
        LedgerScope.All -> transactionRowsInRange(start, end)
        is LedgerScope.Single -> rowsForLedger(scope.ledgerId, start, end)
    }
}

internal fun Transaction_detail.toListItem() = TransactionListItem(
    id = this.id,
    ledgerId = ledger_id,
    ledgerName = ledger_name,
    accountId = account_id,
    accountName = account_name,
    categoryId = category_id,
    categoryName = category_name,
    primaryCategoryName = primary_category_name,
    categoryIconKey = primary_category_icon_key,
    amount = Money(amount_minor),
    type = TransactionType.valueOf(type),
    occurredAt = Instant.fromEpochMilliseconds(occurred_at),
    note = note,
    isExcluded = is_excluded != 0L,
    source = external_source?.let(TransactionSource::valueOf),
)

/** 只保留当前批次的原始行和标签，查询结果可以超过 SQLite 的参数上限。 */
internal fun <T : Any> OmniFlowDatabase.forEachTaggedRow(
    query: Query<T>,
    id: (T) -> String,
    consume: (T, List<TransactionTag>) -> Unit,
) {
    query.execute { cursor ->
        val rows = ArrayList<T>(SQL_BATCH_SIZE)
        do {
            rows.clear()
            while (rows.size < SQL_BATCH_SIZE && cursor.next().value) rows += query.mapper(cursor)
            if (rows.isEmpty()) break
            val tags = tagQueries.tagsForTransactions(rows.map(id)).executeAsList()
                .groupBy({ it.transaction_id }, { TransactionTag(it.tag_id, it.tag_name) })
            rows.forEach { consume(it, tags[id(it)].orEmpty()) }
        } while (rows.size == SQL_BATCH_SIZE)
        QueryResult.Unit
    }
}
