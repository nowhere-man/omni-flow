package com.omniflow.core.data.facade

import com.omniflow.core.data.local.SQL_BATCH_SIZE
import com.omniflow.core.data.local.databaseResult
import com.omniflow.core.data.repository.BalanceChanges
import com.omniflow.core.data.repository.TagResolver
import com.omniflow.core.data.repository.PAYMENT_WINDOW_MS
import com.omniflow.core.db.BatchRows
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.facade.BatchTransactionFacade
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.BatchOperationResult
import com.omniflow.core.domain.model.CategoryId
import com.omniflow.core.domain.model.LedgerId
import com.omniflow.core.domain.model.TransactionId
import com.omniflow.core.domain.util.UuidGenerator
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

class SqlDelightBatchTransactionFacade(
    private val database: OmniFlowDatabase,
    private val ids: UuidGenerator = UuidGenerator(),
    private val now: () -> Instant = { Clock.System.now() },
) : BatchTransactionFacade {

    private suspend fun batch(
        transactionIds: List<TransactionId>,
        process: (List<BatchRows>, Long) -> Int,
    ): Result<BatchOperationResult> = databaseResult {
        val distinct = transactionIds.distinct()
        if (distinct.isEmpty()) return@databaseResult BatchOperationResult(0, 0, 0)
        database.transactionWithResult {
            val rows = distinct.chunked(SQL_BATCH_SIZE).flatMap { database.transactionQueries.batchRows(it).executeAsList() }
            require(rows.size == distinct.size) { "交易不存在或已删除" }
            val skipped = process(rows, now().toEpochMilliseconds())
            BatchOperationResult(rows.size, rows.size - skipped, skipped)
        }
    }

    override suspend fun delete(transactionIds: List<TransactionId>) = batch(transactionIds) { rows, timestamp ->
        val balances = BalanceChanges()
        rows.forEach { balances.add(it.account_id, -it.balance_delta) }
        rows.map { it.id }.chunked(SQL_BATCH_SIZE).forEach {
            database.tagQueries.deleteLinksForTransactions(it)
            database.transactionQueries.deleteTransactions(it)
        }
        balances.applyTo(database, timestamp)
        0
    }

    override suspend fun updateAccount(transactionIds: List<TransactionId>, targetAccountId: AccountId) =
        batch(transactionIds) { rows, timestamp ->
            require(database.accountQueries.activeAccountId(targetAccountId).executeAsOneOrNull() != null) { "目标账户不存在" }
            val balances = BalanceChanges()
            val changed = rows.filter { it.account_id != targetAccountId }
            changed.forEach {
                val delta = it.balance_delta
                balances.add(it.account_id, -delta)
                balances.add(targetAccountId, delta)
            }
            changed.map { it.id }.chunked(SQL_BATCH_SIZE).forEach {
                database.transactionQueries.changeAccount(targetAccountId, timestamp, it)
            }
            if (changed.any { it.has_link }) database.transactionQueries.invalidateChangedLinks(PAYMENT_WINDOW_MS)
            balances.applyTo(database, timestamp)
            0
        }

    override suspend fun updateCategory(transactionIds: List<TransactionId>, targetCategoryId: CategoryId) =
        batch(transactionIds) { rows, timestamp ->
            val target = database.categoryQueries.activeCategory(targetCategoryId).executeAsOneOrNull()
                ?: error("目标分类不存在")
            val matches = rows.filter { it.type == target.type && it.ledger_id == target.ledger_id }
            matches.filter { it.category_id != target.id }.map { it.id }.chunked(SQL_BATCH_SIZE).forEach {
                database.transactionQueries.changeCategory(target.id, timestamp, it)
            }
            rows.size - matches.size
        }

    override suspend fun updateLedger(transactionIds: List<TransactionId>, targetLedgerId: LedgerId) =
        batch(transactionIds) { rows, timestamp ->
            require(database.ledgerQueries.activeLedgerId(targetLedgerId).executeAsOneOrNull() != null) { "目标账本不存在" }
            val moved = rows.filter { it.ledger_id != targetLedgerId }
            val targets = database.categoryQueries.activeCategoriesForLedger(targetLedgerId).executeAsList()
            val byPath = targets.associateTo(mutableMapOf()) {
                Triple(it.type, it.parent_id, it.name) to it.id
            }
            val sourceIds = moved.mapTo(mutableSetOf()) { it.category_id }
            val sources = sourceIds.chunked(SQL_BATCH_SIZE)
                .flatMap { database.categoryQueries.categoriesByIds(it).executeAsList() }
                .associateByTo(mutableMapOf()) { it.id }
            val missingParents = sources.values.mapNotNull { it.parent_id }.filterNot { it in sources }.distinct()
            missingParents.chunked(SQL_BATCH_SIZE)
                .flatMap { database.categoryQueries.categoriesByIds(it).executeAsList() }
                .forEach { sources[it.id] = it }
            fun resolve(sourceId: String): String {
                val source = sources.getValue(sourceId)
                val parentId = source.parent_id?.let(::resolve)
                return byPath.getOrPut(Triple(source.type, parentId, source.name)) {
                    ids.next().also { id ->
                        database.categoryQueries.insertCategory(
                            id, targetLedgerId, parentId, source.name, source.icon_key, source.type, timestamp, timestamp,
                        )
                    }
                }
            }
            moved.groupBy { it.category_id }.forEach { (sourceId, group) ->
                val targetId = resolve(sourceId)
                group.map { it.id }.chunked(SQL_BATCH_SIZE).forEach {
                    database.transactionQueries.moveTransactions(targetLedgerId, targetId, timestamp, it)
                }
            }
            if (moved.any { it.has_link }) database.transactionQueries.invalidateChangedLinks(PAYMENT_WINDOW_MS)
            val tags = TagResolver(database, ids, timestamp)
            moved.map { it.id }.chunked(SQL_BATCH_SIZE).forEach { chunk ->
                val links = database.tagQueries.tagsForTransactions(chunk).executeAsList()
                if (links.isNotEmpty()) {
                    database.tagQueries.deleteLinksForTransactions(chunk)
                    links.forEach { link ->
                        database.tagQueries.insertTransactionTag(link.transaction_id, tags.resolve(targetLedgerId, link.tag_name))
                    }
                }
            }
            0
        }
}
