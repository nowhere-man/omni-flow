package com.omniflow.core.data.usecase

import com.omniflow.core.data.local.databaseResult
import com.omniflow.core.data.local.forEachTaggedRow
import com.omniflow.core.data.local.toListItem
import com.omniflow.core.data.local.transactionRows
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.SearchResult
import com.omniflow.core.domain.model.SearchTransactionItem
import com.omniflow.core.domain.model.TransactionSearchQuery
import com.omniflow.core.domain.model.TransactionSummary
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.usecase.SearchTransactionsUseCase
import kotlinx.datetime.Instant

class SqlDelightSearchTransactionsUseCase(
    private val database: OmniFlowDatabase,
) : SearchTransactionsUseCase {
    override suspend fun invoke(query: TransactionSearchQuery): Result<SearchResult> = databaseResult {
        if (!query.hasFilters && query.scope == LedgerScope.All) {
            return@databaseResult SearchResult(emptyList(), TransactionSummary(Money.Zero, Money.Zero))
        }

        val range = query.dateRange ?: ENTIRE_RANGE
        val minAmount = query.amount.exact?.minor ?: query.amount.minimum?.minor
        val maxAmount = query.amount.exact?.minor ?: query.amount.maximum?.minor
        val rows = when {
            query.accountId != null && query == TransactionSearchQuery(accountId = query.accountId) ->
                database.transactionQueries.rowsForAccount(query.accountId, -1)
            query.primaryCategoryId != null && query == TransactionSearchQuery(primaryCategoryId = query.primaryCategoryId) ->
                database.transactionQueries.rowsForCategory(query.primaryCategoryId, -1)
            query == TransactionSearchQuery(scope = query.scope, dateRange = query.dateRange) ->
                database.transactionRows(query.scope, range)
            else -> database.transactionQueries.searchTransactionRows(
                start_inclusive = range.startInclusive.toEpochMilliseconds(),
                end_exclusive = range.endExclusive.toEpochMilliseconds(),
                ledger_filter = query.scope.ledgerIdOrNull(),
                type_filter = (query.type ?: query.categoryType)?.name,
                account_filter = query.accountId,
                min_amount = minAmount,
                max_amount = maxAmount,
                primary_category_filter = query.primaryCategoryId,
                secondary_category_filter = query.secondaryCategoryId,
            )
        }
        val items = mutableListOf<SearchTransactionItem>()
        database.forEachTaggedRow(rows, { it.id }) { row, tags ->
            val item = SearchTransactionItem(row.toListItem(), row.primary_category_id, row.primary_category_name, tags)
            if (matches(query, item)) items += item
        }
        SearchResult(
            items = items,
            summary = summary(items),
        )
    }

    private fun matches(query: TransactionSearchQuery, item: SearchTransactionItem): Boolean {
        val transaction = item.transaction
        if (query.tagId != null && item.tags.none { it.id == query.tagId }) return false
        if (query.tagNames.isNotEmpty() && item.tags.none { tag -> query.tagNames.contains(tag.name) }) return false
        fun matchesCategory(name: String, filter: String): Boolean =
            if (query.categoryType == null) contains(name, filter) else name == filter

        if (!matchesCategory(transaction.primaryCategoryName, query.primaryCategoryText)) return false
        if (query.secondaryCategoryText.isNotBlank() && (
                transaction.categoryId == item.primaryCategoryId ||
                    !matchesCategory(transaction.categoryName, query.secondaryCategoryText)
            )) return false
        if (query.tagText.isNotBlank() && item.tags.none { contains(it.name, query.tagText) }) return false
        if (!contains(transaction.note.orEmpty(), query.noteText)) return false
        val keyword = query.keyword.trim()
        return keyword.isEmpty() || transaction.note.orEmpty().contains(keyword, ignoreCase = true) ||
            transaction.categoryName.contains(keyword, ignoreCase = true) ||
            item.primaryCategoryName.contains(keyword, ignoreCase = true) ||
            transaction.accountName.contains(keyword, ignoreCase = true) ||
            item.tags.any { it.name.contains(keyword, ignoreCase = true) }
    }

    private fun contains(value: String, query: String): Boolean =
        query.trim().takeIf(String::isNotEmpty)?.let { value.contains(it, ignoreCase = true) } ?: true

    private fun summary(items: List<SearchTransactionItem>): TransactionSummary = items.asSequence()
        .filterNot { it.transaction.isExcluded }
        .fold(TransactionSummary(Money.Zero, Money.Zero)) { total, item ->
            when (item.transaction.type) {
                TransactionType.EXPENSE -> total.copy(expenseTotal = total.expenseTotal + item.transaction.amount)
                TransactionType.INCOME -> total.copy(incomeTotal = total.incomeTotal + item.transaction.amount)
            }
        }

    private fun LedgerScope.ledgerIdOrNull(): String? = when (this) {
        LedgerScope.All -> null
        is LedgerScope.Single -> ledgerId
    }

    private companion object {
        val ENTIRE_RANGE = com.omniflow.core.domain.model.DateRange(
            startInclusive = Instant.fromEpochMilliseconds(0),
            endExclusive = Instant.fromEpochMilliseconds(Long.MAX_VALUE),
        )
    }
}
