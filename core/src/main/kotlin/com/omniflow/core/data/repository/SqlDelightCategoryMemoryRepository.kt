package com.omniflow.core.data.repository

import com.omniflow.core.data.local.SQL_BATCH_SIZE
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.model.CategoryId
import com.omniflow.core.domain.model.LedgerId
import com.omniflow.core.domain.repository.CategoryMemoryRepository
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

class SqlDelightCategoryMemoryRepository(
    private val database: OmniFlowDatabase,
    private val now: () -> Instant = { Clock.System.now() },
) : CategoryMemoryRepository {
    override suspend fun lookup(ledgerId: LedgerId, keys: Set<String>): Map<String, CategoryId> =
        keys.chunked(SQL_BATCH_SIZE).flatMap { database.categoryMemoryQueries.memoriesForKeys(ledgerId, it).executeAsList() }
            .associate { it.memory_key to it.category_id }

    override suspend fun remember(ledgerId: LedgerId, memoryKey: String, categoryId: CategoryId) {
        database.categoryMemoryQueries.upsertCategoryMemory(
            ledger_id = ledgerId,
            memory_key = memoryKey,
            category_id = categoryId,
            updated_at = now().toEpochMilliseconds(),
        )
    }
}
