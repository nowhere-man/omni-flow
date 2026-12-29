package com.omniflow.core.data.repository

import com.omniflow.core.data.local.SQL_BATCH_SIZE
import com.omniflow.core.data.local.databaseResult
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.Transaction
import com.omniflow.core.domain.model.TransactionId
import com.omniflow.core.domain.model.TransactionRecordDetail
import com.omniflow.core.domain.model.TransactionSource
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.repository.CategoryMemoryEntry
import com.omniflow.core.domain.repository.ImportCommitRepository
import com.omniflow.core.domain.repository.ImportCommitTransaction
import com.omniflow.core.domain.repository.TransactionRepository
import com.omniflow.core.domain.util.UuidGenerator
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

class SqlDelightTransactionRepository(
    private val database: OmniFlowDatabase,
    private val ids: UuidGenerator = UuidGenerator(),
    private val now: () -> Instant = { Clock.System.now() },
) : TransactionRepository, ImportCommitRepository {
    suspend fun recordDetail(id: TransactionId): Result<TransactionRecordDetail?> = databaseResult {
        val row = database.transactionQueries.recordDetail(id).executeAsOneOrNull() ?: return@databaseResult null
        val tags = database.tagQueries.tagsForTransactions(listOf(id)).executeAsList()
        TransactionRecordDetail(
            transaction = Transaction(
                row.id, row.ledger_id, row.account_id, row.category_id, Money(row.amount_minor),
                TransactionType.valueOf(row.type), Instant.fromEpochMilliseconds(row.occurred_at), row.note,
                row.is_excluded != 0L, row.external_source?.let(TransactionSource::valueOf), row.external_id,
                tags.mapTo(mutableSetOf()) { it.tag_id },
            ),
            ledgerName = row.ledger_name,
            accountName = row.account_name,
            primaryCategoryName = row.primary_category_name,
            secondaryCategoryName = row.category_name.takeIf { row.category_id != row.primary_category_id },
            categoryIconKey = row.primary_category_icon_key,
            tagNames = tags.map { it.tag_name }.sorted(),
        )
    }

    override suspend fun activeTransaction(transactionId: TransactionId): Transaction? =
        findActiveTransaction(transactionId)

    private fun findActiveTransaction(transactionId: TransactionId): Transaction? {
        val row = database.transactionQueries.activeTransaction(transactionId).executeAsOneOrNull() ?: return null
        return Transaction(
            id = row.id,
            ledgerId = row.ledger_id,
            accountId = row.account_id,
            categoryId = row.category_id,
            amount = Money(row.amount_minor),
            type = TransactionType.valueOf(row.type),
            occurredAt = Instant.fromEpochMilliseconds(row.occurred_at),
            note = row.note,
            isExcluded = row.is_excluded != 0L,
            source = row.external_source?.let(TransactionSource::valueOf),
            externalId = row.external_id,
            tagIds = database.tagQueries.tagsForTransaction(transactionId).executeAsList().toSet(),
        )
    }

    override suspend fun create(transaction: Transaction) {
        val timestamp = now().toEpochMilliseconds()
        database.transaction { insertAll(listOf(transaction), timestamp) }
    }

    override suspend fun commit(
        transactions: List<ImportCommitTransaction>,
        categoryMemories: List<CategoryMemoryEntry>,
        updateAccountBalances: Boolean,
    ) {
        val timestamp = now().toEpochMilliseconds()
        database.transaction {
            val tags = TagResolver(database, ids, timestamp)
            insertAll(
                transactions = transactions.map { entry ->
                    if (entry.tagNames.isEmpty() && entry.transaction.tagIds.isEmpty()) return@map entry.transaction
                    val tagIds = entry.tagNames.asSequence().map(String::trim).filter(String::isNotEmpty)
                        .map { tags.resolve(entry.transaction.ledgerId, it) }.toSet()
                    entry.transaction.copy(tagIds = tagIds)
                },
                timestamp = timestamp,
                updateAccountBalances = updateAccountBalances,
            )
            categoryMemories.associateBy { it.ledgerId to it.memoryKey }.values.forEach { memory ->
                database.categoryMemoryQueries.upsertCategoryMemory(
                    memory.ledgerId, memory.memoryKey, memory.categoryId, timestamp,
                )
            }
        }
    }

    private fun insertAll(
        transactions: List<Transaction>,
        timestamp: Long,
        updateAccountBalances: Boolean = true,
    ) {
        if (transactions.isEmpty()) return
        val categories = transactions.mapTo(mutableSetOf()) { it.categoryId }.chunked(SQL_BATCH_SIZE)
            .flatMap { database.categoryQueries.categoriesByIds(it).executeAsList() }.associateBy { it.id }
        val tagIds = transactions.flatMapTo(mutableSetOf()) { it.tagIds }
        val tags = tagIds.chunked(SQL_BATCH_SIZE)
            .flatMap { database.tagQueries.tagLedgers(it).executeAsList() }.associate { it.id to it.ledger_id }
        val balances = BalanceChanges()
        for (transaction in transactions) {
            require(transaction.amount.minor > 0) { "金额必须大于零" }
            val category = categories[transaction.categoryId]
            require(category?.ledger_id == transaction.ledgerId && category.type == transaction.type.name) {
                "分类不存在或与账本、交易类型不一致"
            }
            require(transaction.tagIds.all { tags[it] == transaction.ledgerId }) { "标签不属于当前账本" }
            insert(transaction, timestamp)
            balances.add(transaction.accountId, transaction.delta)
        }
        if (updateAccountBalances) {
            balances.applyTo(database, timestamp)
        }
    }

    private fun insert(transaction: Transaction, timestamp: Long) {
        database.transactionQueries.insertTransaction(
            id = transaction.id,
            ledger_id = transaction.ledgerId,
            account_id = transaction.accountId,
            category_id = transaction.categoryId,
            amount_minor = transaction.amount.minor,
            type = transaction.type.name,
            occurred_at = transaction.occurredAt.toEpochMilliseconds(),
            note = transaction.note,
            is_excluded = if (transaction.isExcluded) 1L else 0L,
            external_source = transaction.source?.name,
            external_id = transaction.externalId,
            created_at = timestamp,
            updated_at = timestamp,
        )
        transaction.tagIds.forEach { database.tagQueries.insertTransactionTag(transaction.id, it) }
    }

    override suspend fun update(transaction: Transaction) {
        val timestamp = now().toEpochMilliseconds()
        database.transaction {
            val existing = findActiveTransaction(transaction.id) ?: error("交易不存在或已删除")
            validateUpdatedTransaction(existing, transaction)
            database.transactionQueries.updateTransaction(
                ledger_id = transaction.ledgerId,
                account_id = transaction.accountId,
                category_id = transaction.categoryId,
                amount_minor = transaction.amount.minor,
                type = transaction.type.name,
                occurred_at = transaction.occurredAt.toEpochMilliseconds(),
                note = transaction.note,
                is_excluded = if (transaction.isExcluded) 1L else 0L,
                external_source = transaction.source?.name,
                external_id = transaction.externalId,
                updated_at = timestamp,
                id = transaction.id,
            )
            if (existing.tagIds != transaction.tagIds) {
                database.tagQueries.deleteTransactionTags(transaction.id)
                transaction.tagIds.forEach { database.tagQueries.insertTransactionTag(transaction.id, it) }
            }
            val balances = BalanceChanges()
            balances.add(existing.accountId, -existing.delta)
            balances.add(transaction.accountId, transaction.delta)
            balances.applyTo(database, timestamp)
        }
    }

    override suspend fun delete(transactionId: TransactionId) {
        val timestamp = now().toEpochMilliseconds()
        database.transaction {
            val existing = database.transactionQueries.activeTransaction(transactionId).executeAsOneOrNull()
                ?: error("交易不存在")
            database.tagQueries.deleteTransactionTags(transactionId)
            database.transactionQueries.deleteTransaction(transactionId)
            database.accountQueries.updateBalance(-balanceDelta(existing.type, existing.amount_minor), timestamp, existing.account_id)
        }
    }

    private fun validateUpdatedTransaction(existing: Transaction, updated: Transaction) {
        require(updated.amount.minor > 0) { "金额必须大于零" }
        if (updated.accountId != existing.accountId) {
            require(database.accountQueries.activeAccountId(updated.accountId).executeAsOneOrNull() != null) {
                "账户不存在或已删除"
            }
        }
        if (updated.ledgerId != existing.ledgerId ||
            updated.categoryId != existing.categoryId ||
            updated.type != existing.type
        ) {
            require(database.categoryQueries.activeCategoryTypeForLedger(
                id = updated.categoryId,
                ledger_id = updated.ledgerId,
            ).executeAsOneOrNull() == updated.type.name) {
                "分类不存在、已删除或与交易类型不一致"
            }
        }

        if (existing.tagIds != updated.tagIds || existing.ledgerId != updated.ledgerId) {
            val tags = updated.tagIds.chunked(SQL_BATCH_SIZE).flatMap { database.tagQueries.tagLedgers(it).executeAsList() }
            require(tags.size == updated.tagIds.size && tags.all { it.ledger_id == updated.ledgerId }) {
                "标签不属于当前账本"
            }
        }
    }

    private val Transaction.delta: Long get() = balanceDelta(type.name, amount.minor)
}

internal fun balanceDelta(type: String, amount: Long): Long =
    if (type == TransactionType.INCOME.name) amount else -amount

internal class BalanceChanges {
    private val deltas = mutableMapOf<String, Long>()

    fun add(accountId: String, delta: Long) {
        deltas[accountId] = (deltas[accountId] ?: 0) + delta
    }

    fun applyTo(database: OmniFlowDatabase, timestamp: Long) {
        deltas.forEach { (id, delta) ->
            if (delta != 0L) database.accountQueries.updateBalance(delta, timestamp, id)
        }
    }
}

internal class TagResolver(
    private val database: OmniFlowDatabase,
    private val ids: UuidGenerator,
    private val timestamp: Long,
) {
    private val byLedger = mutableMapOf<String, MutableMap<String, String>>()

    fun resolve(ledgerId: String, name: String): String {
        val tags = byLedger.getOrPut(ledgerId) {
            database.tagQueries.activeTagsForLedger(ledgerId).executeAsList()
                .associateTo(mutableMapOf()) { it.name to it.id }
        }
        return tags.getOrPut(name) {
            ids.next().also { database.tagQueries.insertTag(it, ledgerId, name, timestamp, timestamp) }
        }
    }
}
