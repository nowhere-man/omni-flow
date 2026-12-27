package com.omniflow.core.data

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.omniflow.core.data.facade.SqlDelightBatchTransactionFacade
import com.omniflow.core.data.facade.SqlDelightCsvExportFacade
import com.omniflow.core.data.facade.SqlDelightManagementFacade
import com.omniflow.core.data.local.createJvmDatabase
import com.omniflow.core.data.repository.SqlDelightAccountRepository
import com.omniflow.core.data.repository.SqlDelightCategoryRepository
import com.omniflow.core.data.repository.SqlDelightLedgerRepository
import com.omniflow.core.data.repository.SqlDelightTagRepository
import com.omniflow.core.data.repository.SqlDelightTransactionRepository
import com.omniflow.core.data.sync.SqlDelightBackupStore
import com.omniflow.core.data.usecase.SqlDelightSearchTransactionsUseCase
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.model.AppPreferenceKey
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.Transaction
import com.omniflow.core.domain.model.TransactionSearchQuery
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.repository.ImportCommitTransaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.Instant

class SqlDelightStorageTest {
    private fun OmniFlowDatabase.seed() {
        for (id in listOf("a", "b")) {
            ledgerQueries.insertLedger(id, id, null, 1, 1)
            categoryQueries.insertCategory("cat-$id", id, null, "test", "tag", "EXPENSE", 1, 1)
            accountQueries.insertAccount(id, id, "CASH", "banknote", null, null, 0, 0, null, 0, "HUSBAND", 1, 1, 1)
        }
    }

    private fun entry(index: Int) = Transaction(
        "tx-$index", "a", "a", "cat-a", Money(1), TransactionType.EXPENSE,
        Instant.fromEpochMilliseconds(1000L + index), null, false, null, null,
    )

    @Test
    fun referencedAccountAndCategoryRequireMigrationAndMonthlyMetaSurvives() = runBlocking {
        val db = createJvmDatabase().apply { seed() }
        val accounts = SqlDelightAccountRepository(db)
        val categories = SqlDelightCategoryRepository(db)
        val batch = SqlDelightBatchTransactionFacade(db)
        SqlDelightTransactionRepository(db).create(entry(1))
        db.appPreferenceQueries.upsertPreference(AppPreferenceKey.DefaultAccountId, "a", 1)
        db.reconciliationQueries.insertEntry("e", "a", "2026-01", 1, 0, null, 0, 7, 0, 0, "HUSBAND", 1)
        db.reconciliationQueries.upsertMeta("2026-01", """{"HUSBAND":7}""", "test-note", 1, 1)
        val meta = db.reconciliationQueries.allMetas().executeAsOne()
        assertFailsWith<IllegalArgumentException> { accounts.delete("a") }
        assertFailsWith<IllegalArgumentException> { categories.delete("cat-a") }
        assertEquals("e", db.reconciliationQueries.allEntries().executeAsOne().id)
        assertEquals(-1L, db.accountQueries.accountBalance("a").executeAsOne())

        batch.updateAccount(listOf("tx-1"), "b").getOrThrow()
        batch.updateLedger(listOf("tx-1"), "b").getOrThrow()
        accounts.delete("a")
        categories.delete("cat-a")
        assertNull(accounts.account("a"))
        assertNull(db.categoryQueries.activeCategory("cat-a").executeAsOneOrNull())
        assertNull(db.appPreferenceQueries.preference(AppPreferenceKey.DefaultAccountId).executeAsOneOrNull())
        assertTrue(db.reconciliationQueries.allEntries().executeAsList().isEmpty())
        assertEquals(meta, db.reconciliationQueries.allMetas().executeAsOne())
        assertEquals("cat-b", db.transactionQueries.activeTransaction("tx-1").executeAsOne().category_id)
        assertEquals(-1L, db.accountQueries.accountBalance("b").executeAsOne())
    }

    @Test
    fun deletingTagAndLedgerLeavesNoLinksOrDependentDataInExportOrBackup() = runBlocking {
        val db = createJvmDatabase().apply { seed() }
        db.tagQueries.insertTag("tag", "a", "removed", 1, 1)
        SqlDelightTransactionRepository(db).create(entry(1).copy(tagIds = setOf("tag")))
        SqlDelightTagRepository(db).delete("tag")
        assertEquals("", SqlDelightCsvExportFacade(db).export().getOrThrow().previewRows.single().tags)
        val store = SqlDelightBackupStore(db)
        store.restore(store.create("test", "test", 1))
        assertTrue(db.backupQueries.allTransactionTagsForBackup().executeAsList().isEmpty())
        db.tagQueries.insertTag("tag2", "a", "temporary", 1, 1)
        db.tagQueries.insertTransactionTag("tx-1", "tag2")
        db.categoryMemoryQueries.upsertCategoryMemory("a", "test", "cat-a", 1)
        db.ruleQueries.insertRule("rule", "a", "test", "NOTE_CONTAINS", "test", "SET_CATEGORY", "cat-a", 1, 1, 1)
        db.budgetQueries.insertBudget("budget", "a", "cat-a", 1, 1, 1)
        db.appPreferenceQueries.upsertPreference(AppPreferenceKey.HomeLedgerScope, "ledger:a", 1)
        db.appPreferenceQueries.upsertPreference(AppPreferenceKey.DefaultLedgerId, "a", 1)
        SqlDelightLedgerRepository(db).delete("a")
        store.restore(store.create("test", "test", 2))
        assertEquals(0L, db.accountQueries.accountBalance("a").executeAsOne())
        assertEquals("b", db.ledgerQueries.activeLedgers().executeAsOne().id)
        assertEquals("cat-b", db.backupQueries.allCategoriesForBackup().executeAsOne().id)
        with(db.backupQueries) {
            assertTrue(allTransactionsForBackup().executeAsList().isEmpty())
            assertTrue(allTagsForBackup().executeAsList().isEmpty())
            assertTrue(allTransactionTagsForBackup().executeAsList().isEmpty())
            assertTrue(allBudgetsForBackup().executeAsList().isEmpty())
            assertTrue(allRulesForBackup().executeAsList().isEmpty())
            assertTrue(allCategoryMemoriesForBackup().executeAsList().isEmpty())
            assertTrue(allAppPreferencesForBackup().executeAsList().isEmpty())
        }
    }

    @Test
    fun accountActivityTracksEditsAndRemovalWithoutResubscribing() = runBlocking {
        val db = createJvmDatabase().apply { seed() }
        val transactions = SqlDelightTransactionRepository(db)
        val original = entry(1)
        transactions.create(original)

        withTimeout(5_000) {
            val updates = SqlDelightManagementFacade(db).observeAccountActivity("a", 15).produceIn(this)
            assertEquals(1, updates.receive().getOrThrow().count)
            transactions.update(original.copy(note = "新备注"))
            assertEquals("新备注", updates.receive().getOrThrow().recent.single().note)
            transactions.update(original.copy(amount = Money(200)))
            val changed = updates.receive().getOrThrow()
            assertEquals(Money(200), changed.recent.single().amount)
            assertEquals(Money(200), changed.summary.expenseTotal)
            transactions.delete(original.id)
            assertEquals(0, updates.receive().getOrThrow().count)
            updates.cancel()
        }
    }

    @Test
    fun importAndMoveQueryCountsAreBoundedAndSearchIsComplete() = runBlocking {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            driver.execute(null, "PRAGMA foreign_keys = ON", 0)
            OmniFlowDatabase.Schema.create(driver)
            val counts = CountingDriver(driver)
            val db = OmniFlowDatabase(counts).apply { seed() }
            val imports = (1..1000).map { ImportCommitTransaction(entry(it), emptyList()) }
            counts.statements.clear()
            SqlDelightTransactionRepository(db).commit(imports, emptyList())
            assertEquals(mapOf("SELECT" to 1, "INSERT" to 1000, "UPDATE" to 1), counts.statements)
            val search = SqlDelightSearchTransactionsUseCase(db)
            val result = search(TransactionSearchQuery(scope = LedgerScope.Single("a"))).getOrThrow()
            assertEquals(1000, result.items.size)
            assertEquals(Money(1000), result.summary.expenseTotal)

            val management = SqlDelightManagementFacade(db)
            counts.statements.clear()
            val activity = management.observeAccountActivity("a", 15).first().getOrThrow()
            assertEquals(mapOf("SELECT" to 2), counts.statements)
            assertEquals(1000, activity.count)
            assertEquals(15, activity.recent.size)
            assertEquals(result.summary, activity.summary)
            assertEquals(10, management.categoryActivity("cat-a", 10).getOrThrow().recent.size)
            val batch = SqlDelightBatchTransactionFacade(db)
            counts.statements.clear()
            batch.updateLedger((1..100).map { "tx-$it" }, "b").getOrThrow()
            assertEquals(mapOf("SELECT" to 5, "UPDATE" to 1), counts.statements)
            batch.delete((1..1000).map { "tx-$it" }).getOrThrow()
            assertEquals(0L, db.accountQueries.accountBalance("a").executeAsOne())
        }
    }

    private class CountingDriver(private val delegate: SqlDriver) : SqlDriver by delegate {
        val statements = mutableMapOf<String, Int>()

        private fun count(sql: String) {
            val operation = sql.trimStart().substringBefore(' ').substringBefore('\n')
            statements[operation] = statements.getOrDefault(operation, 0) + 1
        }

        override fun <R> executeQuery(
            identifier: Int?, sql: String, mapper: (SqlCursor) -> QueryResult<R>,
            parameters: Int, binders: (SqlPreparedStatement.() -> Unit)?,
        ): QueryResult<R> {
            count(sql)
            return delegate.executeQuery(identifier, sql, mapper, parameters, binders)
        }

        override fun execute(
            identifier: Int?, sql: String, parameters: Int, binders: (SqlPreparedStatement.() -> Unit)?,
        ): QueryResult<Long> {
            count(sql)
            return delegate.execute(identifier, sql, parameters, binders)
        }
    }
}
