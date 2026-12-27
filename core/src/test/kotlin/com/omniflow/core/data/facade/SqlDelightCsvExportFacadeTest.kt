package com.omniflow.core.data.facade

import com.omniflow.core.data.local.createJvmDatabase
import com.omniflow.core.domain.model.CsvExportRequest
import com.omniflow.core.domain.model.TransactionType
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SqlDelightCsvExportFacadeTest {
    @Test
    fun exportsCsvWithUtf8BomAndEscaping() = runBlocking {
        val database = createJvmDatabase()
        database.ledgerQueries.insertLedger("ledger", "日常", null, 1, 1)
        database.accountQueries.insertAccount("account", "现金", "CASH", "banknote", null, null, 0, 0, null, 0, "HUSBAND", 1, 1, 1)
        database.categoryQueries.insertCategory("category", "ledger", null, "餐饮", "utensils", "EXPENSE", 1, 1)
        database.tagQueries.insertTag("tag1", "ledger", "工作餐", 1, 1)
        database.transactionQueries.insertTransaction(
            "tx1", "ledger", "account", "category", 1_234, "EXPENSE", 1_700_000_000_000L,
            "午餐, \"特惠\"", 0, null, null, 1, 1,
        )
        database.tagQueries.insertTransactionTag("tx1", "tag1")

        val result = SqlDelightCsvExportFacade(database, TimeZone.of("Asia/Shanghai")).export().getOrThrow()

        assertEquals(1, result.exportedCount)
        assertEquals(1_234L, result.totalExpenseMinor)
        assertEquals(0L, result.totalIncomeMinor)
        assertTrue(result.csvContent.startsWith("\uFEFF时间,账本,收支类型,分类,账户,金额,标签,备注\n"))
        assertTrue(result.csvContent.contains("日常,支出,餐饮,现金,12.34,工作餐,\"午餐, \"\"特惠\"\"\""))
        assertEquals(1, result.previewRows.size)
        assertEquals("餐饮", result.previewRows.single().categoryName)
    }

    @Test
    fun filtersByLedgerAndTransactionType() = runBlocking {
        val database = createJvmDatabase()
        database.ledgerQueries.insertLedger("ledger", "日常", null, 1, 1)
        database.ledgerQueries.insertLedger("other-ledger", "旅行", null, 1, 1)
        database.accountQueries.insertAccount("account", "现金", "CASH", "banknote", null, null, 0, 0, null, 0, "HUSBAND", 1, 1, 1)
        database.categoryQueries.insertCategory("expense", "ledger", null, "餐饮", "utensils", "EXPENSE", 1, 1)
        database.categoryQueries.insertCategory("income", "ledger", null, "工资", "banknote", "INCOME", 1, 1)
        database.categoryQueries.insertCategory("other-expense", "other-ledger", null, "交通", "car", "EXPENSE", 1, 1)
        database.transactionQueries.insertTransaction(
            "expense", "ledger", "account", "expense", 100, "EXPENSE", 1_000,
            null, 0, null, null, 1, 1,
        )
        database.transactionQueries.insertTransaction(
            "income", "ledger", "account", "income", 200, "INCOME", 2_000,
            null, 0, null, null, 1, 1,
        )
        database.transactionQueries.insertTransaction(
            "other-expense", "other-ledger", "account", "other-expense", 300, "EXPENSE", 3_000,
            null, 0, null, null, 1, 1,
        )

        val result = SqlDelightCsvExportFacade(database).export(
            CsvExportRequest(ledgerIds = setOf("ledger"), type = TransactionType.INCOME),
        ).getOrThrow()

        assertEquals(1, result.exportedCount)
        assertEquals(200L, result.totalIncomeMinor)
        assertEquals(0L, result.totalExpenseMinor)
        assertEquals("income", result.previewRows.single().id)
    }

    @Test
    fun escapesCsvSpecialCharacters() {
        assertEquals("normal", SqlDelightCsvExportFacade.escapeCsv("normal"))
        assertEquals("\"hello,world\"", SqlDelightCsvExportFacade.escapeCsv("hello,world"))
        assertEquals("\"he said \"\"hi\"\"\"", SqlDelightCsvExportFacade.escapeCsv("he said \"hi\""))
        assertEquals("\"line1\nline2\"", SqlDelightCsvExportFacade.escapeCsv("line1\nline2"))
    }
}
