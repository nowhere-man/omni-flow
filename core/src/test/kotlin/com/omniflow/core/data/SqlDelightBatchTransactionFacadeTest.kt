package com.omniflow.core.data

import com.omniflow.core.data.facade.SqlDelightBatchTransactionFacade
import com.omniflow.core.data.local.createJvmDatabase
import com.omniflow.core.data.repository.SqlDelightTransactionRepository
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.Transaction
import com.omniflow.core.domain.model.TransactionType
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SqlDelightBatchTransactionFacadeTest {

    @Test
    fun batchDeleteRevertsBalances() = runBlocking {
        val database = createJvmDatabase()
        seed(database)
        val repo = SqlDelightTransactionRepository(database)
        val facade = SqlDelightBatchTransactionFacade(database)

        repo.create(transaction("expense", TransactionType.EXPENSE, Money(200)))
        repo.create(transaction("income", TransactionType.INCOME, Money(500)))

        val balanceA = database.accountQueries.accountBalance("account-a").executeAsOne()
        assertEquals(300L, balanceA)

        val result = facade.delete(listOf("expense", "income")).getOrThrow()
        assertEquals(2, result.totalCount)
        assertEquals(2, result.processedCount)
        assertEquals(0, result.skippedCount)

        assertEquals(0L, database.accountQueries.accountBalance("account-a").executeAsOne())
        assertEquals(0, database.transactionQueries.transactionsForLedger("ledger-1").executeAsList().size)
    }

    @Test
    fun batchUpdateAccountAdjustsBalances() = runBlocking {
        val database = createJvmDatabase()
        seed(database)
        val repo = SqlDelightTransactionRepository(database)
        val facade = SqlDelightBatchTransactionFacade(database)

        repo.create(transaction("expense", TransactionType.EXPENSE, Money(150)))
        repo.create(transaction("income", TransactionType.INCOME, Money(400)))

        assertEquals(250L, database.accountQueries.accountBalance("account-a").executeAsOne())
        assertEquals(0L, database.accountQueries.accountBalance("account-b").executeAsOne())

        val result = facade.updateAccount(listOf("expense", "income"), "account-b").getOrThrow()
        assertEquals(2, result.totalCount)
        assertEquals(2, result.processedCount)
        assertEquals(0, result.skippedCount)

        assertEquals(0L, database.accountQueries.accountBalance("account-a").executeAsOne())
        assertEquals(250L, database.accountQueries.accountBalance("account-b").executeAsOne())
    }

    @Test
    fun batchUpdateCategoryAndLedgerDoNotAffectAnyBalance() = runBlocking {
        val database = createJvmDatabase()
        seed(database)
        val repo = SqlDelightTransactionRepository(database)
        val facade = SqlDelightBatchTransactionFacade(database)

        repo.create(transaction("expense-1", TransactionType.EXPENSE, Money(200)))
        repo.create(transaction("expense-2", TransactionType.EXPENSE, Money(300)))

        val balanceBefore = database.accountQueries.accountBalance("account-a").executeAsOne()
        assertEquals(-500L, balanceBefore)

        // 批量改分类
        val catResult = facade.updateCategory(listOf("expense-1", "expense-2"), "cat-expense-2").getOrThrow()
        assertEquals(2, catResult.processedCount)
        assertEquals(0, catResult.skippedCount)
        assertEquals(balanceBefore, database.accountQueries.accountBalance("account-a").executeAsOne())

        // 批量改账本
        val ledgerResult = facade.updateLedger(listOf("expense-1", "expense-2"), "ledger-2").getOrThrow()
        assertEquals(2, ledgerResult.processedCount)
        assertEquals(0, ledgerResult.skippedCount)
        assertEquals(balanceBefore, database.accountQueries.accountBalance("account-a").executeAsOne())

        // 验证账本更新与分类在新账本中解析
        val t1 = database.transactionQueries.activeTransaction("expense-1").executeAsOne()
        assertEquals("ledger-2", t1.ledger_id)
    }

    @Test
    fun batchUpdateLedgerMatchesSecondaryCategoryByParentPath() = runBlocking {
        val database = createJvmDatabase()
        seed(database)
        database.categoryQueries.insertCategory("l1-food-other", "ledger-1", "cat-expense-1", "其他", null, "EXPENSE", 10, 1)
        database.categoryQueries.insertCategory("l1-traffic-other", "ledger-1", "cat-expense-2", "其他", null, "EXPENSE", 11, 1)
        database.categoryQueries.insertCategory("l2-food", "ledger-2", null, "餐饮", "utensils", "EXPENSE", 1, 1)
        database.categoryQueries.insertCategory("l2-food-other", "ledger-2", "l2-food", "其他", null, "EXPENSE", 2, 1)
        database.categoryQueries.insertCategory("l2-traffic", "ledger-2", null, "交通", "car", "EXPENSE", 3, 1)
        database.categoryQueries.insertCategory("l2-traffic-other", "ledger-2", "l2-traffic", "其他", null, "EXPENSE", 4, 1)

        val repo = SqlDelightTransactionRepository(database)
        val facade = SqlDelightBatchTransactionFacade(database)
        repo.create(transaction("tx-traffic-other", TransactionType.EXPENSE, Money(100)).copy(categoryId = "l1-traffic-other"))

        facade.updateLedger(listOf("tx-traffic-other"), "ledger-2").getOrThrow()
        val moved = database.transactionQueries.activeTransaction("tx-traffic-other").executeAsOne()
        assertEquals("ledger-2", moved.ledger_id)
        assertEquals("l2-traffic-other", moved.category_id)
    }

    @Test
    fun mismatchedTypeSkippedInBatchCategoryReportingSkippedCount() = runBlocking {
        val database = createJvmDatabase()
        seed(database)
        val repo = SqlDelightTransactionRepository(database)
        val facade = SqlDelightBatchTransactionFacade(database)

        repo.create(transaction("expense", TransactionType.EXPENSE, Money(100)))
        repo.create(transaction("income", TransactionType.INCOME, Money(200)))

        val catResult = facade.updateCategory(
            listOf("expense", "income"),
            "cat-expense-2",
        ).getOrThrow()
        assertEquals(2, catResult.totalCount)
        assertEquals(1, catResult.processedCount)
        assertEquals(1, catResult.skippedCount)
    }

    @Test
    fun batchOperationIsAtomicAndRollsBackOnFailure() = runBlocking {
        val database = createJvmDatabase()
        seed(database)
        val repo = SqlDelightTransactionRepository(database)
        val facade = SqlDelightBatchTransactionFacade(database)

        repo.create(transaction("valid-expense", TransactionType.EXPENSE, Money(100)))
        val balanceBefore = database.accountQueries.accountBalance("account-a").executeAsOne()
        assertEquals(-100L, balanceBefore)

        // 传入有效 ID 和不存在的 ID，触发事务中途失败
        val result = facade.delete(listOf("valid-expense", "non-existent-id"))
        assertTrue(result.isFailure)

        // 验证整体回滚：valid-expense 未被删除，余额未被改变
        val validItem = database.transactionQueries.activeTransaction("valid-expense").executeAsOneOrNull()
        assertTrue(validItem != null)
        assertEquals(balanceBefore, database.accountQueries.accountBalance("account-a").executeAsOne())
    }

    @Test
    fun missingPathsAreCreatedSeparatelyAndTagsFollowTransactions() = runBlocking {
        val db = createJvmDatabase()
        seed(db)
        val repo = SqlDelightTransactionRepository(db)
        val batch = SqlDelightBatchTransactionFacade(db)
        db.tagQueries.insertTag("tag", "ledger-1", "测试", 1, 1)
        val ids = listOf("公交", "地铁")
        ids.forEach { name ->
            db.categoryQueries.insertCategory(name, "ledger-1", "cat-expense-2", name, null, "EXPENSE", 1, 1)
            repo.create(transaction(name, TransactionType.EXPENSE, Money(100), name).copy(tagIds = setOf("tag")))
        }
        db.ledgerQueries.insertLedger("empty", "空账本", null, 1, 1)
        for (ledger in listOf("ledger-2", "empty")) {
            assertEquals(2, batch.updateLedger(ids, ledger).getOrThrow().processedCount)
            ids.forEach { id ->
                val detail = repo.recordDetail(id).getOrThrow()!!
                assertEquals("交通", detail.primaryCategoryName)
                assertEquals(id, detail.secondaryCategoryName)
                assertEquals(listOf("测试"), detail.tagNames)
            }
            assertEquals(-200L, db.accountQueries.accountBalance("account-a").executeAsOne())
        }
    }

    private fun seed(database: com.omniflow.core.db.OmniFlowDatabase) {
        database.ledgerQueries.insertLedger("ledger-1", "日常账本", null, 1, 1)
        database.ledgerQueries.insertLedger("ledger-2", "旅游账本", null, 1, 1)
        database.accountQueries.insertAccount(
            id = "account-a",
            name = "现金账户",
            type = "CASH",
            icon_key = "wallet",
            note = null,
            balance_minor = 0,
            credit_limit_minor = 0,
            available_limit_minor = null,
            profit_loss_minor = 0,
            owner_role = "HUSBAND",
            include_in_total_assets = 1L,
            sort_order = 0,
            created_at = 1,
            updated_at = 1,
        )
        database.accountQueries.insertAccount(
            id = "account-b",
            name = "银行卡账户",
            type = "BANK",
            icon_key = "landmark",
            note = null,
            balance_minor = 0,
            credit_limit_minor = 0,
            available_limit_minor = null,
            profit_loss_minor = 0,
            owner_role = "HUSBAND",
            include_in_total_assets = 1L,
            sort_order = 0,
            created_at = 1,
            updated_at = 1,
        )
        database.categoryQueries.insertCategory("cat-expense-1", "ledger-1", null, "餐饮", "utensils", "EXPENSE", 1, 1)
        database.categoryQueries.insertCategory("cat-expense-2", "ledger-1", null, "交通", "bus", "EXPENSE", 2, 1)
        database.categoryQueries.insertCategory("cat-income", "ledger-1", null, "工资", "banknote", "INCOME", 1, 1)
        database.categoryQueries.insertCategory("cat-l2-expense", "ledger-2", null, "餐饮", "utensils", "EXPENSE", 1, 1)
    }

    private fun transaction(
        id: String,
        type: TransactionType,
        amount: Money,
        categoryId: String = if (type == TransactionType.INCOME) "cat-income" else "cat-expense-1",
    ) = Transaction(
        id = id,
        ledgerId = "ledger-1",
        accountId = "account-a",
        categoryId = categoryId,
        amount = amount,
        type = type,
        occurredAt = Instant.fromEpochMilliseconds(1_000),
        note = null,
        isExcluded = false,
        source = null,
        externalId = null,
    )
}
