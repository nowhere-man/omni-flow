package com.omniflow.core.domain.model

import com.omniflow.core.data.local.createJvmDatabase
import com.omniflow.core.data.repository.SqlDelightTransactionRepository
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class TransactionRecordDetailTest {
    @Test
    fun resolvesSharedNamesIncludingSameNamedSecondaryCategory() = runBlocking {
        val transaction = Transaction(
            id = "transaction",
            ledgerId = "ledger",
            accountId = "account",
            categoryId = "secondary",
            amount = Money(100),
            type = TransactionType.EXPENSE,
            occurredAt = Instant.parse("2026-07-13T06:05:00Z"),
            note = null,
            isExcluded = false,
            source = null,
            externalId = null,
            tagIds = setOf("tag"),
        )
        val database = createJvmDatabase()
        database.ledgerQueries.insertLedger("ledger", "我的账本", null, 1, 1)
        database.accountQueries.insertAccount("account", "现金", "CASH", "banknote", null, null, 0, 0, null, 0, "FAMILY", 1, 0, 1, 1)
        database.categoryQueries.insertCategory("primary", "ledger", null, "餐饮", "utensils", "EXPENSE", 1, 1)
        database.categoryQueries.insertCategory("secondary", "ledger", "primary", "餐饮", null, "EXPENSE", 1, 1)
        database.tagQueries.insertTag("tag", "ledger", "工作日", 1, 1)
        val repository = SqlDelightTransactionRepository(database)
        repository.create(transaction)
        val detail = requireNotNull(repository.recordDetail(transaction.id).getOrThrow())
        assertEquals(transaction, detail.transaction)
        assertEquals("我的账本", detail.ledgerName)
        assertEquals("现金", detail.accountName)
        assertEquals("餐饮", detail.primaryCategoryName)
        assertEquals("餐饮", detail.secondaryCategoryName)
        assertEquals(listOf("工作日"), detail.tagNames)
    }
}
