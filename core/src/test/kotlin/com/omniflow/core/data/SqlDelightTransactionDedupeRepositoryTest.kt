package com.omniflow.core.data

import com.omniflow.core.data.local.createJvmDatabase
import com.omniflow.core.data.repository.SqlDelightTransactionDedupeRepository
import com.omniflow.core.domain.model.Money
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import com.omniflow.core.domain.model.ImportDuplicateStatus
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.usecase.CreateImportPreviewUseCase
import com.omniflow.core.parser.RawTransaction
import com.omniflow.core.parser.ImportFormat
import kotlinx.datetime.Instant

class SqlDelightTransactionDedupeRepositoryTest {
    @Test
    fun treatsMerchantSuffixAsLikelyDuplicate() = runBlocking {
        val database = createJvmDatabase()
        database.ledgerQueries.insertLedger("ledger", "日常", null, 1, 1)
        database.accountQueries.insertAccount("account", "现金", "CASH", "wallet", null, 0, 0, null, 0, "HUSBAND", 1, 0, 1, 1)
        database.categoryQueries.insertCategory("food", "ledger", null, "餐饮", "utensils", "EXPENSE", 1, 1)
        database.transactionQueries.insertTransaction(
            "transaction", "ledger", "account", "food", 1200, "EXPENSE", 10_000,
            "星巴克咖啡上海店", 0, null, null, 1, 1,
        )

        val raw = RawTransaction(
            ImportFormat.MEITUAN, Instant.fromEpochMilliseconds(10_000), Money(1200),
            TransactionType.EXPENSE, false, null, "星巴克咖啡", null, null,
        )
        val preview = CreateImportPreviewUseCase().fromRaw("session", "ledger", raw.format,
            listOf(raw, raw.copy(occurredAt = Instant.fromEpochMilliseconds(8_000_000))))
        val statuses = SqlDelightTransactionDedupeRepository(database).check(
            "ledger", preview.items.map { it.copy(matchOwnerRole = "HUSBAND") },
        )
        assertEquals(listOf(ImportDuplicateStatus.SUSPECTED, ImportDuplicateStatus.NONE), statuses.map { it.status })
    }
}
