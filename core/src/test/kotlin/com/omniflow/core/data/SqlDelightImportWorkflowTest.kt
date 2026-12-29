package com.omniflow.core.data

import com.omniflow.core.data.facade.SqlDelightImportWorkflow
import com.omniflow.core.data.local.createJvmDatabase
import com.omniflow.core.data.repository.SqlDelightAccountRepository
import com.omniflow.core.data.repository.SqlDelightCategoryMemoryRepository
import com.omniflow.core.data.repository.SqlDelightCategoryRepository
import com.omniflow.core.data.repository.ImportSession
import com.omniflow.core.data.repository.SqlDelightRuleRepository
import com.omniflow.core.data.repository.SqlDelightTransactionDedupeRepository
import com.omniflow.core.data.repository.SqlDelightTransactionRepository
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.ImportAccountBatchEdit
import com.omniflow.core.domain.model.ImportCategoryBatchEdit
import com.omniflow.core.domain.model.ImportCategoryOrigin
import com.omniflow.core.domain.model.ImportDuplicateStatus
import com.omniflow.core.domain.model.ImportPreviewEdit
import com.omniflow.core.domain.model.ImportPreviewItem
import com.omniflow.core.domain.model.ImportRequest
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.Rule
import com.omniflow.core.domain.model.RuleActionType
import com.omniflow.core.domain.model.RuleConditionType
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.parser.ImportFormat
import com.omniflow.core.parser.RawTransaction
import com.omniflow.core.parser.pdf.PdfTextRun
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Instant
import kotlin.test.assertEquals
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SqlDelightImportWorkflowTest {
    @Test
    fun pdfDetectionAndParsingShareOneExtractionPerFile() = runBlocking {
        val database = createJvmDatabase()
        database.ledgerQueries.insertLedger("ledger", "测试", null, 1, 1)
        var calls = 0
        val workflow = SqlDelightImportWorkflow(
            sessions = ImportSession(),
            commits = SqlDelightTransactionRepository(database),
            accounts = SqlDelightAccountRepository(database),
            categories = SqlDelightCategoryRepository(database),
            rules = SqlDelightRuleRepository(database),
            categoryMemory = SqlDelightCategoryMemoryRepository(database),
            dedupe = SqlDelightTransactionDedupeRepository(database),
            extractPdf = { bytes ->
                calls++
                val lines = when (bytes.single().toInt()) {
                    1 -> listOf(
                        listOf("中国银行"),
                        listOf("记账日期", "时间", "币种", "金额", "余额", "交易名称"),
                        listOf("2026-02-01", "12:00", "CNY", "-1.23", "0", "测试"),
                    )
                    2 -> listOf(
                        listOf("招商银行"),
                        listOf("记账日期", "货币", "交易金额", "联机余额", "交易摘要"),
                        listOf("2026-03-01", "CNY", "1.23", "0", "测试"),
                    )
                    else -> listOf(listOf("未知银行"))
                }
                listOf(lines.flatMapIndexed { row, cells ->
                    cells.mapIndexed { col, text -> PdfTextRun(col * 50f, 700f - row * 20f, 40f, text) }
                })
            },
        )
        suspend fun preview(file: Int, format: ImportFormat? = null) = workflow.preview(
            ImportRequest("ledger", "test.PDF", byteArrayOf(file.toByte()), format),
        ).last()

        assertEquals(ImportFormat.BOC, preview(1).getOrThrow().items.single().raw.format)
        assertEquals(1, calls)
        assertEquals(ImportFormat.CMB, preview(2).getOrThrow().items.single().raw.format)
        assertEquals(2, calls)
        assertEquals(Money(123), preview(2, ImportFormat.CMB).getOrThrow().items.single().raw.amount)
        assertEquals(3, calls)
        assertTrue(preview(3).isFailure)
        assertEquals(4, calls)
    }

    @Test
    fun cancellingImportDeletesPreviewSession() = runBlocking {
        val database = createJvmDatabase()
        database.ledgerQueries.insertLedger("ledger", "日常", null, 1, 1)
        val sessions = ImportSession()
        sessions.create("session", "ledger", ImportFormat.ALIPAY, emptyList())
        val workflow = SqlDelightImportWorkflow(
            sessions = sessions,
            commits = SqlDelightTransactionRepository(database),
            accounts = SqlDelightAccountRepository(database),
            categories = SqlDelightCategoryRepository(database),
            rules = SqlDelightRuleRepository(database),
            categoryMemory = SqlDelightCategoryMemoryRepository(database),
            dedupe = SqlDelightTransactionDedupeRepository(database),
        )

        assertTrue(workflow.cancel("session").isSuccess)
        assertNull(sessions.state("session"))
    }

    @Test
    fun retryOnlyFillsCategoriesStillMissingAfterEdits() {
        val sessions = ImportSession()
        val pending = previewItem("edited", Instant.fromEpochMilliseconds(1)).copy(categoryId = null)
        val items = listOf(pending, pending.copy(id = "skipped"), pending.copy(id = "manual"), pending.copy(id = "changed"))
        sessions.create("session", "ledger", ImportFormat.MEITUAN, items)
        val snapshot = requireNotNull(sessions.state("session"))
        val edited = pending.copy(note = "新备注", accountId = "other", tags = listOf("标签"))
        sessions.updateItem(
            ImportPreviewEdit("session", edited.id, edited.type, null, edited.accountId, edited.note, edited.tags, false, false),
        )
        sessions.updateSkipped("session", setOf("skipped"), true)
        sessions.updateCategories("session", setOf("manual"), "user")
        val current = sessions.updateCategories("session", setOf("changed"), null, TransactionType.INCOME)

        sessions.applySuggestions(snapshot.copy(items = items.map {
            it.copy(categoryId = "expense", categoryOrigin = ImportCategoryOrigin.AI)
        }))

        val expected = edited.copy(categoryId = "expense", categoryOrigin = ImportCategoryOrigin.AI)
        assertEquals(listOf(expected) + current.items.drop(1), sessions.state("session")?.items)
    }

    @Test
    fun changingCategoryDirectionAlsoChangesTransactionTypeBeforeCommit() = runBlocking {
        val database = createJvmDatabase()
        database.ledgerQueries.insertLedger("ledger", "日常", null, 1, 1)
        database.accountQueries.insertAccount("account", "现金", "CASH", "wallet", null, 0, 0, null, 0, "HUSBAND", 1, 0, 1, 1)
        database.categoryQueries.insertCategory("expense", "ledger", null, "餐饮", "utensils", "EXPENSE", 1, 1)
        database.categoryQueries.insertCategory("income", "ledger", null, "理财", "savings", "INCOME", 1, 1)

        val sessions = ImportSession()
        sessions.create(
            sessionId = "session",
            ledgerId = "ledger",
            format = ImportFormat.MEITUAN,
            items = listOf(
                ImportPreviewItem(
                    id = "item",
                    raw = RawTransaction(
                        format = ImportFormat.MEITUAN,
                        occurredAt = Instant.fromEpochMilliseconds(1),
                        amount = Money(100),
                        type = TransactionType.EXPENSE,
                        isExcluded = false,
                        accountName = "现金",
                        note = "测试",
                        externalId = "external",
                        sourceCategory = null,
                    ),
                    type = TransactionType.EXPENSE,
                    categoryId = "expense",
                    categoryOrigin = ImportCategoryOrigin.NONE,
                    accountId = "account",
                    note = "测试",
                    tags = emptyList(),
                    isExcluded = false,
                    isSkipped = false,
                    duplicateStatus = com.omniflow.core.domain.model.ImportDuplicateStatus.NONE,
                ),
            ),
        )
        val workflow = SqlDelightImportWorkflow(
            sessions = sessions,
            commits = SqlDelightTransactionRepository(database),
            accounts = SqlDelightAccountRepository(database),
            categories = SqlDelightCategoryRepository(database),
            rules = SqlDelightRuleRepository(database),
            categoryMemory = SqlDelightCategoryMemoryRepository(database),
            dedupe = SqlDelightTransactionDedupeRepository(database),
        )

        val edited = workflow.editCategories(
            "session",
            ImportCategoryBatchEdit(setOf("item"), "income", TransactionType.INCOME),
        ).getOrThrow()

        assertEquals(TransactionType.INCOME, edited.items.single().type)
        assertTrue(workflow.commit("session").isSuccess)
        assertTrue(workflow.commit("session").isFailure)
        assertNull(sessions.state("session"))
        assertEquals(1, database.transactionQueries.transactionsForLedger("ledger").executeAsList().size)
    }

    @Test
    fun commitOnlyImportsTransactionsInsideDateRange() = runBlocking {
        val database = seededDatabase()
        val sessions = ImportSession()
        sessions.create(
            sessionId = "session",
            ledgerId = "ledger",
            format = ImportFormat.MEITUAN,
            items = listOf(
                previewItem("inside", Instant.parse("2026-01-06T08:00:00Z")),
                previewItem("outside", Instant.parse("2026-01-05T08:00:00Z")),
            ),
        )
        val workflow = importWorkflow(database, sessions)

        val result = workflow.commit(
            "session",
            DateRange(Instant.parse("2026-01-06T00:00:00Z"), Instant.parse("2026-01-07T00:00:00Z")),
        ).getOrThrow()

        assertEquals(1, result.importedCount)
        assertEquals(1, result.excludedCount, "区间外的可入账条目按跳过计")
        val rows = database.transactionQueries.transactionsForLedger("ledger").executeAsList()
        assertEquals(1, rows.size)
        assertEquals("inside", rows.single().external_id)
    }

    @Test
    fun outOfRangePendingItemDoesNotBlockCommit() = runBlocking {
        // 区间外的待分类明细用户在预览页看不见，不该堵死入账
        val database = seededDatabase()
        val sessions = ImportSession()
        val outside = previewItem("outside", Instant.parse("2026-01-05T08:00:00Z"))
        sessions.create(
            sessionId = "session",
            ledgerId = "ledger",
            format = ImportFormat.MEITUAN,
            items = listOf(
                previewItem("inside", Instant.parse("2026-01-06T08:00:00Z")),
                outside.copy(type = null, categoryId = null),
            ),
        )
        val workflow = importWorkflow(database, sessions)

        val result = workflow.commit(
            "session",
            DateRange(Instant.parse("2026-01-06T00:00:00Z"), Instant.parse("2026-01-07T00:00:00Z")),
        ).getOrThrow()

        assertEquals(1, result.importedCount)
        assertEquals(1, database.transactionQueries.transactionsForLedger("ledger").executeAsList().size)
    }

    @Test
    fun failedCommitKeepsPreviewAndRollsBackTransactionsTagsAndBalance() = runBlocking {
        val database = seededDatabase()
        val sessions = ImportSession()
        val row = previewItem("first", Instant.fromEpochMilliseconds(1000)).copy(tags = listOf("test"))
        val items = listOf(row, previewItem("second", row.raw.occurredAt).copy(accountId = "missing"))
        sessions.create("session", "ledger", ImportFormat.MEITUAN, items)
        val workflow = importWorkflow(database, sessions)
        assertTrue(workflow.commit("session").isFailure)
        assertEquals(items, sessions.state("session")?.items)
        assertTrue(database.backupQueries.allTransactionsForBackup().executeAsList().isEmpty())
        assertTrue(database.backupQueries.allTagsForBackup().executeAsList().isEmpty())
        assertEquals(0L, database.accountQueries.accountBalance("account").executeAsOne())
    }

    @Test
    fun reapplyRulesMatchesCounterpartyAndMultiKeywordRules() = runBlocking {
        val database = seededDatabase()
        database.categoryQueries.insertCategory("coffee", "ledger", null, "咖啡", "coffee", "EXPENSE", 1, 1)
        val ruleRepo = SqlDelightRuleRepository(database)
        ruleRepo.create(
            Rule(
                id = "rule-exclude",
                ledgerId = "ledger",
                name = "排除理财商户",
                conditionType = RuleConditionType.COUNTERPARTY_CONTAINS,
                conditionValue = "余额宝, 理财通",
                actionType = RuleActionType.EXCLUDE,
                actionValue = "",
                priority = 0,
            ),
        )
        ruleRepo.create(
            Rule(
                id = "rule-coffee",
                ledgerId = "ledger",
                name = "咖啡归类",
                conditionType = RuleConditionType.COUNTERPARTY_CONTAINS,
                conditionValue = "星巴克、瑞幸",
                actionType = RuleActionType.SET_CATEGORY,
                actionValue = "coffee",
                priority = 1,
            ),
        )

        val sessions = ImportSession()
        val base = Instant.parse("2026-01-06T08:00:00Z")
        sessions.create(
            sessionId = "session",
            ledgerId = "ledger",
            format = ImportFormat.ALIPAY,
            items = listOf(
                previewItem("invest", base).copy(
                    raw = previewItem("invest", base).raw.copy(counterparty = "理财通基金", note = "自动申购"),
                ),
                previewItem("cafe", base).copy(
                    categoryId = null,
                    raw = previewItem("cafe", base).raw.copy(counterparty = "瑞幸咖啡", note = "生椰拿铁"),
                ),
                previewItem("manual", base).copy(
                    categoryId = "expense",
                    categoryOrigin = ImportCategoryOrigin.USER,
                    raw = previewItem("manual", base).raw.copy(counterparty = "星巴克", note = "早餐"),
                ),
            ),
        )
        val workflow = importWorkflow(database, sessions)

        val updated = workflow.reapplyRules("session").getOrThrow()
        val byId = updated.items.associateBy { it.id }

        assertTrue(byId.getValue("invest").isSkipped)
        assertEquals("coffee", byId.getValue("cafe").categoryId)
        assertEquals(ImportCategoryOrigin.RULE, byId.getValue("cafe").categoryOrigin)
        // 未指定 forceRuleId 时保留用户手动分类
        assertEquals("expense", byId.getValue("manual").categoryId)
        assertEquals(ImportCategoryOrigin.USER, byId.getValue("manual").categoryOrigin)

        // 指定 forceRuleId 时对新建规则命中的条目也生效
        val forced = workflow.reapplyRules("session", forceRuleId = "rule-coffee").getOrThrow()
        assertEquals("coffee", forced.items.first { it.id == "manual" }.categoryId)
    }

    @Test
    fun editAccountsUpdatesBatchOfPreviewItems() = runBlocking {
        val database = seededDatabase()
        database.accountQueries.insertAccount("card", "招行信用卡", "BANK", "card", null, 0, 0, null, 0, "HUSBAND", 1, 0, 1, 1)
        val sessions = ImportSession()
        val base = Instant.parse("2026-01-06T08:00:00Z")
        sessions.create("session", "ledger", ImportFormat.MEITUAN, listOf(previewItem("a", base), previewItem("b", base)))
        val workflow = importWorkflow(database, sessions)

        val updated = workflow.editAccounts("session", ImportAccountBatchEdit(setOf("a", "b"), "card")).getOrThrow()
        assertTrue(updated.items.all { it.accountId == "card" })
    }

    @Test
    fun neutralItemsKeepNullTypeAndZeroAmountItemsStayLocked() = runBlocking {
        val database = seededDatabase()
        val sessions = ImportSession()
        val workflow = importWorkflow(database, sessions)
        val csv = """
            交易时间,商户名称,交易说明,金额,收/付款方式,交易状态,收/支,交易分类,交易订单号,商家订单号,备注
            2026-04-01 10:00:00,某商店,商品A,99.00,银行卡,已全额退款,不计收支,日用百货,ORDER1,M1,
            2026-04-01 10:05:00,某商店,退款-商品A,99.00,银行卡,退款成功,不计收支,日用百货,ORDER2,M2,
            2026-04-01 10:10:00,某商店,零元优惠券,0.00,银行卡,交易成功,支出,日用百货,ORDER3,M3,
        """.trimIndent()

        val preview = workflow.preview(
            ImportRequest("ledger", "jd.csv", csv.toByteArray(), ImportFormat.JD),
        ).last().getOrThrow()

        val neutralFirst = preview.items[0]
        val neutralSecond = preview.items[1]
        val zeroItem = preview.items[2]

        assertNull(neutralFirst.type)
        assertNull(neutralSecond.type)
        assertTrue(neutralFirst.isSkipped)
        assertTrue(neutralFirst.isExcluded)
        assertEquals("已全额退款", neutralFirst.raw.tradeStatus)
        assertEquals("退款成功", neutralSecond.raw.tradeStatus)

        assertEquals(TransactionType.EXPENSE, zeroItem.type)
        assertTrue(zeroItem.isSkipped)
        assertTrue(zeroItem.isImportLocked)
        assertTrue(
            workflow.editSkipped(
                preview.sessionId,
                com.omniflow.core.domain.model.ImportExcludeBatchEdit(setOf(zeroItem.id), isSkipped = false),
            ).isFailure,
        )

        // 从「不计收支」恢复入账时，清除 isExcluded，同时因 type 为 null 而进入待选收支
        val restored = workflow.editSkipped(
            preview.sessionId,
            com.omniflow.core.domain.model.ImportExcludeBatchEdit(setOf(neutralSecond.id), isSkipped = false),
        ).getOrThrow()
        val restoredSecond = restored.items.first { it.id == neutralSecond.id }
        assertTrue(!restoredSecond.isSkipped)
        assertTrue(!restoredSecond.isExcluded)
        assertNull(restoredSecond.type)
        assertTrue(restoredSecond.requiresTypeSelection)
        assertTrue(workflow.commit(preview.sessionId).isFailure)
    }

    @Test
    fun importPreviewFiltersAccountsByOwnerRole() = runBlocking {
        val database = createJvmDatabase().apply {
            ledgerQueries.insertLedger("ledger", "日常", null, 1, 1)
            categoryQueries.insertCategory("expense", "ledger", null, "餐饮", "utensils", "EXPENSE", 1, 1)
            accountQueries.insertAccount("acc-h", "招商银行", "BANK", "brand_cmb", null, 0, 0, null, 0, "HUSBAND", 1, 0, 1, 1)
            accountQueries.insertAccount("acc-w", "招商银行", "BANK", "brand_cmb", null, 0, 0, null, 0, "WIFE", 1, 1, 1, 1)
        }
        val workflow = importWorkflow(database, ImportSession())
        val csv = """
            交易时间,商户名称,交易说明,金额,收/付款方式,交易状态,收/支,交易分类,交易订单号,商家订单号,备注
            2026-04-01 10:00:00,星巴克,咖啡,35.00,招商银行储蓄卡,交易成功,支出,餐饮美食,ORDER_ROLE_1,M1,
        """.trimIndent()

        val wifePreview = workflow.preview(
            ImportRequest("ledger", "jd.csv", csv.toByteArray(), ImportFormat.JD, ownerRoleId = "WIFE"),
        ).last().getOrThrow()
        assertEquals("WIFE", wifePreview.ownerRoleId)
        assertEquals("acc-w", wifePreview.items.single().accountId)

        val familyPreview = workflow.preview(
            ImportRequest("ledger", "jd.csv", csv.toByteArray(), ImportFormat.JD, ownerRoleId = "FAMILY"),
        ).last().getOrThrow()
        assertEquals("FAMILY", familyPreview.ownerRoleId)
        assertNull(familyPreview.items.single().accountId)
    }

    @Test
    fun commitWithoutUpdatingBalancesPreservesLiveAccountBalance() = runBlocking {
        val database = createJvmDatabase().apply {
            ledgerQueries.insertLedger("ledger", "日常", null, 1, 1)
            accountQueries.insertAccount("account", "现金", "CASH", "wallet", null, 100_00, 0, null, 0, "HUSBAND", 1, 0, 1, 1)
            categoryQueries.insertCategory("expense", "ledger", null, "餐饮", "utensils", "EXPENSE", 1, 1)
        }
        val sessions = ImportSession()
        sessions.create(
            sessionId = "session-keep",
            ledgerId = "ledger",
            format = ImportFormat.MEITUAN,
            items = listOf(previewItem("keep-balance", Instant.parse("2026-01-06T08:00:00Z"))),
        )
        val workflow = importWorkflow(database, sessions)

        val result = workflow.commit("session-keep", updateAccountBalances = false).getOrThrow()
        assertEquals(1, result.importedCount)
        assertEquals(1, database.transactionQueries.transactionsForLedger("ledger").executeAsList().size)
        assertEquals(100_00L, database.accountQueries.accountBalance("account").executeAsOne())
    }

    private fun seededDatabase() = createJvmDatabase().apply {
        ledgerQueries.insertLedger("ledger", "日常", null, 1, 1)
        accountQueries.insertAccount("account", "现金", "CASH", "wallet", null, 0, 0, null, 0, "HUSBAND", 1, 0, 1, 1)
        categoryQueries.insertCategory("expense", "ledger", null, "餐饮", "utensils", "EXPENSE", 1, 1)
    }

    private fun importWorkflow(database: com.omniflow.core.db.OmniFlowDatabase, sessions: ImportSession) =
        SqlDelightImportWorkflow(
            sessions = sessions,
            commits = SqlDelightTransactionRepository(database),
            accounts = SqlDelightAccountRepository(database),
            categories = SqlDelightCategoryRepository(database),
            rules = SqlDelightRuleRepository(database),
            categoryMemory = SqlDelightCategoryMemoryRepository(database),
            dedupe = SqlDelightTransactionDedupeRepository(database),
        )

    private fun previewItem(id: String, occurredAt: Instant) = ImportPreviewItem(
        id = id,
        raw = RawTransaction(
            format = ImportFormat.MEITUAN,
            occurredAt = occurredAt,
            amount = Money(100),
            type = TransactionType.EXPENSE,
            isExcluded = false,
            accountName = "现金",
            note = id,
            externalId = id,
            sourceCategory = null,
        ),
        type = TransactionType.EXPENSE,
        categoryId = "expense",
        categoryOrigin = ImportCategoryOrigin.NONE,
        accountId = "account",
        note = id,
        tags = emptyList(),
        isExcluded = false,
        isSkipped = false,
        duplicateStatus = ImportDuplicateStatus.NONE,
    )
}
