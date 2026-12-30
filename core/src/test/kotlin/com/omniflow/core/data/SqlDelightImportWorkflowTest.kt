package com.omniflow.core.data

import com.omniflow.core.domain.model.ImportReasonKind
import com.omniflow.core.domain.model.ImportExcludeBatchEdit
import com.omniflow.core.data.facade.SqlDelightBatchTransactionFacade
import com.omniflow.core.domain.facade.ImportWorkflow
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.ByteArrayOutputStream
import kotlin.test.assertFalse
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
        assertEquals(0, result.skippedCount)
        assertEquals(1, result.outsideRangeCount)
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

    private fun jdRequest(
        order: String = "ORDER-TEST",
        channel: String = "微信支付",
        description: String = "测试商品",
        status: String = "交易成功",
    ) = ImportRequest("ledger", "jd.csv", """
        交易时间,商户名称,交易说明,金额,收/付款方式,交易状态,收/支,交易分类,交易订单号,商家订单号,备注
        2026-04-01 12:00:00,京东自营,$description,99.00,$channel,$status,支出,餐饮,JD-TEST,$order,
    """.trimIndent().toByteArray(), ImportFormat.JD)

    private fun wechatRequest(
        order: String = "ORDER-TEST",
        merchant: String = "京东商城",
        direction: String = "支出",
        count: Int = 1,
        time: String = "12:00:25",
    ) = ImportRequest("ledger", "wechat.xlsx", XSSFWorkbook().use { book ->
        val sheet = book.createSheet()
        fun row(index: Int, vararg cells: String) {
            val row = sheet.createRow(index)
            cells.forEachIndexed { i, text -> row.createCell(i).setCellValue(text) }
        }
        row(0, "交易时间", "交易类型", "交易对方", "商品", "收/支", "金额(元)", "支付方式", "当前状态", "交易单号", "商户单号")
        repeat(count) {
            row(it + 1, "2026-04-01 $time", "商户消费", merchant, "订单支付", direction, "99", "零钱",
                "支付成功", "WX-TEST-$it", order)
        }
        ByteArrayOutputStream().also { book.write(it) }.toByteArray()
    }, ImportFormat.WECHAT)

    private suspend fun ImportWorkflow.importFirst(request: ImportRequest, sync: Boolean = true) {
        val state = preview(request).last().getOrThrow()
        editCategories(state.sessionId, ImportCategoryBatchEdit(setOf(state.items.single().id), "expense")).getOrThrow()
        commit(state.sessionId, updateAccountBalances = sync).getOrThrow()
    }

    private fun meituanRequest(channel: String) = ImportRequest("ledger", "shop.csv", """
        交易创建时间,交易成功时间,订单标题,实付金额,支付方式,收/支,交易单号,商户单号,交易状态
        2026-04-01 11:30:00,2026-04-01 12:00:00,模拟外卖,99.00,$channel,支出,MT-TEST,ORDER-TEST,交易成功
    """.trimIndent().toByteArray(), ImportFormat.MEITUAN)

    private fun alipayRequest(shop: String) = ImportRequest("ledger", "wallet.csv", """
        交易时间,交易分类,交易对方,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注
        2026-04-01 12:00:22,餐饮,$shop,购买,支出,99,余额,交易成功,ALI-TEST,ORDER-TEST,
    """.trimIndent().toByteArray(charset("GB18030")), ImportFormat.ALIPAY)

    @Test
    fun bothImportOrdersKeepTwoReceiptsButOnlyOneExpenseAndBalanceChange() = runBlocking {
        val pairs = listOf(
            listOf(jdRequest(), wechatRequest()),
            listOf(jdRequest(channel = "支付宝"), alipayRequest("京东")),
            listOf(meituanRequest("微信"), wechatRequest(merchant = "美团")),
            listOf(meituanRequest("支付宝"), alipayRequest("美团")),
        )
        for (files in pairs + pairs.map { it.reversed() }) {
            val db = seededDatabase()
            val workflow = importWorkflow(db, ImportSession())
            workflow.importFirst(files.first())
            val preview = workflow.preview(files.last()).last().getOrThrow()
            val item = preview.items.single()
            assertEquals(ImportDuplicateStatus.CROSS_PLATFORM, item.duplicateStatus)
            assertTrue(item.isExcluded && !item.isSkipped && item.isReadyForCommit)
            assertEquals(Money.Zero, preview.expenseTotal)
            assertEquals(files.first().selectedFormat!!.transactionSource, item.exclusionReason?.linkedSource)
            workflow.commit(preview.sessionId, updateAccountBalances = true).getOrThrow()
            val store = db.testBackupStore()
            store.restore(store.create("test", "pair", 1))
            val rows = db.transactionQueries.transactionsForLedger("ledger").executeAsList()
            assertEquals(2, rows.size)
            assertEquals(9900L, db.transactionQueries.totalsForAccount("account").executeAsOne().expense)
            assertEquals(-9900L, db.accountQueries.accountBalance("account").executeAsOne())
            assertEquals(-9900L, db.transactionQueries.accountBalanceDeltasForLedger("ledger").executeAsOne().balance_delta)
            val repo = SqlDelightTransactionRepository(db)
            val second = repo.recordDetail(rows.single { it.is_excluded == 1L }.id).getOrThrow()!!.transaction
            assertEquals(rows.single { it.is_excluded == 0L }.id, second.importInfo?.exclusion?.linkedId)
            assertEquals(item.exclusionReason, second.importInfo?.exclusion)
            for (file in files) {
                val repeated = workflow.preview(file).last().getOrThrow().items.single()
                assertTrue(repeated.isImportLocked && repeated.isSkipped)
                assertEquals(ImportReasonKind.EXISTING, repeated.skipReason?.kind)
            }
            repo.update(second.copy(note = "修改备注"))
            assertEquals(-9900L, db.accountQueries.accountBalance("account").executeAsOne())
            repo.update(second.copy(isExcluded = false))
            assertNull(repo.activeTransaction(second.id)!!.importInfo?.exclusion)
            assertEquals(-19800L, db.accountQueries.accountBalance("account").executeAsOne())
            repo.delete(second.id)
            assertEquals(-9900L, db.accountQueries.accountBalance("account").executeAsOne())
        }
    }

    @Test
    fun changingAndDeletingDuplicateAccountNeverReversesNonexistentDebits() = runBlocking {
        for (sync in listOf(true, false)) {
            val db = seededDatabase()
            db.accountQueries.insertAccount("other", "零钱", "CASH", "wallet", null, 0, 0, null, 0, "HUSBAND", 1, 1, 1, 1)
            val workflow = importWorkflow(db, ImportSession())
            workflow.importFirst(jdRequest(order = ""), sync)
            val state = workflow.preview(wechatRequest(order = "")).last().getOrThrow()
            assertTrue(state.items.single().isExcluded)
            workflow.commit(state.sessionId, updateAccountBalances = sync).getOrThrow()
            val batch = SqlDelightBatchTransactionFacade(db)
            val ids = db.transactionQueries.transactionsForLedger("ledger").executeAsList()
            val duplicate = ids.single { it.is_excluded == 1L }.id
            batch.updateAccount(listOf(duplicate), "account").getOrThrow()
            assertEquals(0L, db.accountQueries.accountBalance("other").executeAsOne())
            batch.delete(listOf(duplicate)).getOrThrow()
            assertEquals(if (sync) -9900L else 0L, db.accountQueries.accountBalance("account").executeAsOne())
            batch.delete(listOf(ids.single { it.is_excluded == 0L }.id)).getOrThrow()
            assertEquals(0L, db.accountQueries.accountBalance("account").executeAsOne())
        }
    }

    @Test
    fun uncertainMatchesDoNotSilentlyExcludePaymentsOrRefunds() = runBlocking {
        val db = seededDatabase()
        val workflow = importWorkflow(db, ImportSession())
        workflow.importFirst(jdRequest())
        suspend fun check(request: ImportRequest, status: ImportDuplicateStatus) {
            val items = workflow.preview(request).last().getOrThrow().items
            assertTrue(items.all { !it.isExcluded && !it.isSkipped && it.duplicateStatus == status })
        }
        check(wechatRequest(order = "OTHER-TEST"), ImportDuplicateStatus.SUSPECTED)
        check(wechatRequest(order = "", merchant = "另一家商户"), ImportDuplicateStatus.SUSPECTED)
        check(wechatRequest(count = 2), ImportDuplicateStatus.SUSPECTED)
        check(wechatRequest(direction = "收入"), ImportDuplicateStatus.NONE)
        check(wechatRequest(time = "12:03:01"), ImportDuplicateStatus.NONE)
        check(wechatRequest().copy(ownerRoleId = "WIFE"), ImportDuplicateStatus.NONE)
        val preview = workflow.preview(wechatRequest()).last().getOrThrow()
        val item = preview.items.single()
        val manual = workflow.editItem(ImportPreviewEdit(preview.sessionId, item.id, item.type, "expense",
            item.accountId, item.note, emptyList(), isExcluded = false, isSkipped = false)).getOrThrow()
        assertNull(manual.items.single().exclusionReason)
        assertEquals(Money(9900), manual.expenseTotal)
        assertFalse(workflow.reapplyRules(preview.sessionId).getOrThrow().items.single().isExcluded)
    }

    @Test
    fun orderEvidenceAndChannelEvidenceWorkIndependently() = runBlocking {
        val db = seededDatabase()
        val workflow = importWorkflow(db, ImportSession())
        workflow.importFirst(jdRequest(channel = ""))
        val fromOrder = workflow.preview(wechatRequest(merchant = "测试店")).last().getOrThrow().items.single()
        assertEquals(ImportDuplicateStatus.CROSS_PLATFORM, fromOrder.duplicateStatus)

        val second = importWorkflow(seededDatabase(), ImportSession())
        second.importFirst(wechatRequest(order = ""))
        val fromChannels = second.preview(jdRequest(order = "")).last().getOrThrow().items.single()
        assertEquals(ImportDuplicateStatus.CROSS_PLATFORM, fromChannels.duplicateStatus)
        val conflict = second.preview(jdRequest(order = "", channel = "支付宝")).last().getOrThrow().items.single()
        assertFalse(conflict.isExcluded || conflict.isSkipped)
    }

    @Test
    fun twoNearbyRealPurchasesRemainDistinctAndOnlyMatchingOrderIsLinked() = runBlocking {
        val db = seededDatabase()
        val workflow = importWorkflow(db, ImportSession())
        val request = jdRequest()
        val csv = request.bytes.decodeToString()
        val second = csv.substringAfterLast('\n').replace("JD-TEST", "JD-SECOND")
            .replace("ORDER-TEST", "ORDER-SECOND").replace("12:00:00", "12:00:10")
        val state = workflow.preview(request.copy(bytes = "$csv\n$second".toByteArray())).last().getOrThrow()
        assertEquals(Money(19800), state.expenseTotal)
        workflow.commit(state.sessionId).getOrThrow()
        val ambiguous = workflow.preview(wechatRequest(order = "")).last().getOrThrow().items.single()
        assertEquals(ImportDuplicateStatus.SUSPECTED, ambiguous.duplicateStatus)
        assertFalse(ambiguous.isExcluded || ambiguous.isSkipped)
        val exact = workflow.preview(wechatRequest(order = "ORDER-SECOND")).last().getOrThrow()
        val linked = exact.items.single().exclusionReason!!.linkedId!!
        assertEquals("JD-SECOND", db.transactionQueries.activeTransaction(linked).executeAsOne().external_id)
        workflow.commit(exact.sessionId).getOrThrow()
        assertEquals(-19800L, db.accountQueries.accountBalance("account").executeAsOne())
    }

    @Test
    fun changedOwnerOrDirectionInvalidatesAssociationAndStaleCommitIsAtomic() = runBlocking {
        val db = seededDatabase()
        val workflow = importWorkflow(db, ImportSession())
        workflow.importFirst(jdRequest())
        db.accountQueries.insertAccount("second", "备用", "CASH", "wallet", null, 0, 0, null, 0, "WIFE", 1, 1, 1, 1)
        db.categoryQueries.insertCategory("income", "ledger", null, "收入", null, "INCOME", 1, 1)
        suspend fun preview() = workflow.preview(wechatRequest().copy(ownerRoleId = "HUSBAND")).last().getOrThrow()
        val changed = preview()
        val item = changed.items.single()
        assertTrue(item.isExcluded)
        val edited = workflow.editCategories(changed.sessionId,
            ImportCategoryBatchEdit(setOf(item.id), "income", TransactionType.INCOME)).getOrThrow()
        assertNull(edited.items.single().exclusionReason)
        assertEquals(Money(9900), edited.incomeTotal)
        val next = preview()
        val moved = workflow.editAccounts(next.sessionId,
            ImportAccountBatchEdit(setOf(next.items.single().id), "second")).getOrThrow()
        assertNull(moved.items.single().exclusionReason)
        val stale = preview()
        val repo = SqlDelightTransactionRepository(db)
        val original = repo.activeTransaction(stale.items.single().match.transactionId!!)!!
        repo.update(original.copy(amount = Money(4300)))
        assertTrue(workflow.commit(stale.sessionId).isFailure)
        assertEquals(1, db.transactionQueries.transactionsForLedger("ledger").executeAsList().size)
        assertEquals(-4300L, db.accountQueries.accountBalance("account").executeAsOne())
    }

    @Test
    fun removedOriginalDoesNotTurnSecondReceiptIntoANewExpense() = runBlocking {
        val db = seededDatabase()
        val workflow = importWorkflow(db, ImportSession())
        workflow.importFirst(wechatRequest())
        val state = workflow.preview(jdRequest()).last().getOrThrow()
        workflow.commit(state.sessionId).getOrThrow()
        val repo = SqlDelightTransactionRepository(db)
        repo.delete(state.items.single().match.transactionId!!)
        val left = db.transactionQueries.transactionsForLedger("ledger").executeAsOne()
        val saved = repo.activeTransaction(left.id)!!
        assertTrue(saved.isExcluded)
        assertNull(saved.importInfo?.exclusion?.linkedId)
        assertEquals(0L, db.accountQueries.accountBalance("account").executeAsOne())
        repo.delete(left.id)
        assertEquals(0L, db.accountQueries.accountBalance("account").executeAsOne())
    }

    @Test
    fun decisionReasonsFollowRulesEditsAndTransactionDetails() = runBlocking {
        val db = seededDatabase()
        val workflow = importWorkflow(db, ImportSession())
        val closed = workflow.preview(jdRequest(status = "交易关闭")).last().getOrThrow().items.single()
        assertEquals(ImportReasonKind.CLOSED, closed.skipReason?.kind)
        val repayment = workflow.preview(jdRequest(description = "信用卡还款")).last().getOrThrow().items.single()
        assertEquals(ImportReasonKind.REPAYMENT, repayment.exclusionReason?.kind)
        assertFalse(repayment.isSkipped)
        val rules = SqlDelightRuleRepository(db)
        val rule = Rule("r", "ledger", "测试规则", RuleConditionType.NOTE_CONTAINS, "商品", RuleActionType.EXCLUDE, "", 0)
        rules.create(rule)
        val preview = workflow.preview(jdRequest()).last().getOrThrow()
        val item = preview.items.single()
        assertEquals(rule.name, item.skipReason?.ruleName)
        val restored = workflow.editSkipped(preview.sessionId, ImportExcludeBatchEdit(setOf(item.id), false)).getOrThrow()
        assertNull(restored.items.single().skipReason)
        rules.update(rule.copy(actionType = RuleActionType.SET_EXCLUDED))
        val changed = workflow.reapplyRules(preview.sessionId, rule.id).getOrThrow().items.single()
        assertFalse(changed.isSkipped)
        assertEquals(ImportReasonKind.RULE, changed.exclusionReason?.kind)
        workflow.commit(preview.sessionId).getOrThrow()
        val id = db.transactionQueries.transactionsForLedger("ledger").executeAsOne().id
        val saved = SqlDelightTransactionRepository(db).recordDetail(id).getOrThrow()!!.transaction
        assertEquals(rule.name, saved.importInfo?.exclusion?.ruleName)
        assertEquals(-9900L, db.accountQueries.accountBalance("account").executeAsOne())
    }

    @Test
    fun restoringAutomaticExclusionAlsoRestoresBalanceProtection() = runBlocking {
        val db = seededDatabase()
        val workflow = importWorkflow(db, ImportSession())
        workflow.importFirst(jdRequest())
        val preview = workflow.preview(wechatRequest()).last().getOrThrow()
        val item = preview.items.single()
        suspend fun edit(excluded: Boolean) = workflow.editItem(ImportPreviewEdit(preview.sessionId,
            item.id, item.type, "expense", item.accountId, item.note, emptyList(), excluded, false)).getOrThrow().items.single()
        assertFalse(edit(false).isExcluded)
        assertEquals(item.exclusionReason, edit(true).exclusionReason)
        workflow.commit(preview.sessionId).getOrThrow()
        assertEquals(-9900L, db.accountQueries.accountBalance("account").executeAsOne())
    }

    @Test
    fun fallbackAccountIsNotEvidenceUntilExplicitlyAssigned() = runBlocking {
        val db = seededDatabase()
        val workflow = importWorkflow(db, ImportSession())
        workflow.importFirst(wechatRequest())
        db.accountQueries.insertAccount("other", "备用", "CASH", "wallet", null, 0, 0, null, 0, "WIFE", 1, 1, 1, 1)
        val preview = workflow.preview(jdRequest().withExtraRow {
            it.replace("JD-TEST", "JD-OTHER").replace("99.00", "12.00")
        }).last().getOrThrow()
        val row = preview.items.first()
        assertEquals("account", row.accountId)
        assertEquals(ImportDuplicateStatus.SUSPECTED, row.duplicateStatus)
        val skipped = workflow.editSkipped(preview.sessionId,
            ImportExcludeBatchEdit(setOf(preview.items.last().id), true)).getOrThrow()
        assertFalse(skipped.items.first().isExcluded)
        val assigned = workflow.editAccounts(preview.sessionId,
            ImportAccountBatchEdit(setOf(row.id), "account")).getOrThrow()
        assertTrue(assigned.items.first().isExcluded)
        assertEquals(ImportReasonKind.MANUAL, assigned.items.last().skipReason?.kind)
    }

    @Test
    fun forcedRuleRechecksCompetingCandidates() = runBlocking {
        val db = seededDatabase()
        db.categoryQueries.insertCategory("income", "ledger", null, "收入", null, "INCOME", 1, 1)
        val workflow = importWorkflow(db, ImportSession())
        workflow.importFirst(wechatRequest())
        val preview = workflow.preview(jdRequest().withExtraRow {
            it.replace("JD-TEST", "JD-OTHER").replace("测试商品", "第二笔")
        }).last().getOrThrow()
        assertTrue(preview.items.all { it.duplicateStatus == ImportDuplicateStatus.SUSPECTED })
        val rules = SqlDelightRuleRepository(db)
        val rule = Rule("rule", "ledger", "变更方向", RuleConditionType.NOTE_CONTAINS, "第二笔",
            RuleActionType.SET_CATEGORY, "income", 0)
        rules.create(rule)
        val edited = workflow.reapplyRules(preview.sessionId, rule.id).getOrThrow()
        assertTrue(edited.items.first().isExcluded)
        assertEquals(TransactionType.INCOME, edited.items.last().type)
        rules.update(rule.copy(actionValue = "expense"))
        val reset = workflow.reapplyRules(preview.sessionId, rule.id).getOrThrow()
        assertTrue(reset.items.all { !it.isExcluded && it.duplicateStatus == ImportDuplicateStatus.SUSPECTED })
        rules.update(rule.copy(actionType = RuleActionType.EXCLUDE, actionValue = ""))
        val initial = workflow.preview(jdRequest().withExtraRow {
            it.replace("JD-TEST", "JD-OTHER").replace("测试商品", "第二笔")
        }).last().getOrThrow()
        assertTrue(initial.items.first().isExcluded)
        assertTrue(initial.items.last().isSkipped)
    }

    @Test
    fun excludedOriginalStillPreventsDoubleDebit() = runBlocking {
        for (sync in listOf(true, false)) {
            val db = seededDatabase()
            val workflow = importWorkflow(db, ImportSession())
            SqlDelightRuleRepository(db).create(Rule("r", "ledger", "测试规则", RuleConditionType.NOTE_CONTAINS,
                "测试商品", RuleActionType.SET_EXCLUDED, "", 0))
            workflow.importFirst(jdRequest(), sync)
            val original = db.transactionQueries.transactionsForLedger("ledger").executeAsOne()
            assertEquals(1L, original.is_excluded)
            val preview = workflow.preview(wechatRequest()).last().getOrThrow()
            assertEquals(original.id, preview.items.single().exclusionReason?.linkedId)
            workflow.commit(preview.sessionId, updateAccountBalances = true).getOrThrow()
            assertEquals(if (sync) -9900L else 0L, db.accountQueries.accountBalance("account").executeAsOne())
            assertEquals(0L, db.transactionQueries.totalsForAccount("account").executeAsOne().expense)
        }
    }

    @Test
    fun changingDirectionBackRestoresMatchUnlessManuallyIncluded() = runBlocking {
        val db = seededDatabase()
        db.categoryQueries.insertCategory("income", "ledger", null, "收入", null, "INCOME", 1, 1)
        val workflow = importWorkflow(db, ImportSession())
        workflow.importFirst(jdRequest())
        for (override in listOf(true, false)) {
            val preview = workflow.preview(wechatRequest()).last().getOrThrow()
            val item = preview.items.single()
            if (override) workflow.editItem(ImportPreviewEdit(preview.sessionId, item.id, item.type,
                "expense", item.accountId, item.note, emptyList(), false, false)).getOrThrow()
            suspend fun change(category: String, type: TransactionType) = workflow.editCategories(preview.sessionId,
                ImportCategoryBatchEdit(setOf(item.id), category, type)).getOrThrow().items.single()
            assertFalse(change("income", TransactionType.INCOME).isExcluded)
            val again = change("expense", TransactionType.EXPENSE)
            assertEquals(!override, again.isExcluded)
            assertEquals(ImportCategoryOrigin.USER, again.categoryOrigin)
            if (!override) workflow.commit(preview.sessionId).getOrThrow()
        }
        assertEquals(-9900L, db.accountQueries.accountBalance("account").executeAsOne())
    }

    @Test
    fun assigningCorrectOwnerRechecksSingleAndBatchEdits() = runBlocking {
        val db = seededDatabase()
        val workflow = importWorkflow(db, ImportSession())
        workflow.importFirst(jdRequest().copy(ownerRoleId = "HUSBAND"))
        db.accountQueries.insertAccount("other", "零钱", "CASH", "wallet", null, 0, 0, null, 0, "WIFE", 1, 1, 1, 1)
        for (single in listOf(true, false)) {
            val preview = workflow.preview(wechatRequest()).last().getOrThrow()
            val item = preview.items.single()
            assertEquals("other", item.accountId)
            val corrected = if (single) {
                workflow.editItem(ImportPreviewEdit(preview.sessionId, item.id, item.type, "expense",
                    "account", item.note, emptyList(), false, false))
            } else {
                workflow.editAccounts(preview.sessionId, ImportAccountBatchEdit(setOf(item.id), "account"))
            }.getOrThrow().items.single()
            assertEquals(ImportReasonKind.CROSS_PLATFORM, corrected.exclusionReason?.kind)
            if (!single) workflow.commit(preview.sessionId).getOrThrow()
        }
        assertEquals(-9900L, db.accountQueries.accountBalance("account").executeAsOne())
    }

    @Test
    fun changingOriginalOrMovingOneReceiptBreaksLinkWithoutDebitingCopy() = runBlocking {
        for (edit in listOf("amount", "ledger", "owner", "time", "account")) {
            val db = seededDatabase()
            val workflow = importWorkflow(db, ImportSession())
            workflow.importFirst(jdRequest())
            db.accountQueries.insertAccount("other", "零钱", "CASH", "wallet", null, 0, 0, null, 0, "HUSBAND", 1, 1, 1, 1)
            workflow.importFirst(wechatRequest())
            val repo = SqlDelightTransactionRepository(db)
            val pair = db.transactionQueries.transactionsForLedger("ledger").executeAsList()
            val original = repo.activeTransaction(pair.single { it.is_excluded == 0L }.id)!!
            val duplicate = pair.single { it.is_excluded == 1L }.id
            val batch = SqlDelightBatchTransactionFacade(db)
            val accounts = SqlDelightAccountRepository(db)
            when (edit) {
                "amount" -> repo.update(original.copy(amount = Money(1300)))
                "time" -> repo.update(original.copy(occurredAt = Instant.parse("2026-04-02T00:00:00Z")))
                "ledger" -> {
                    db.ledgerQueries.insertLedger("b", "第二本", null, 1, 1)
                    batch.updateLedger(pair.map { it.id }, "b").getOrThrow()
                    assertEquals(original.id, repo.activeTransaction(duplicate)!!.importInfo?.exclusion?.linkedId)
                    batch.updateLedger(listOf(duplicate), "ledger").getOrThrow()
                }
                "owner" -> accounts.update(accounts.account("other")!!.copy(ownerRole = "WIFE"))
                "account" -> {
                    db.accountQueries.insertAccount("third", "备用", "CASH", "wallet", null, 0, 0, null, 0, "WIFE", 1, 1, 1, 1)
                    batch.updateAccount(listOf(duplicate), "third").getOrThrow()
                }
            }
            val saved = repo.recordDetail(duplicate).getOrThrow()!!.transaction
            assertTrue(saved.isExcluded)
            assertNull(saved.importInfo?.exclusion?.linkedId, edit)
            assertEquals(ImportReasonKind.LINK_CHANGED, saved.importInfo?.exclusion?.kind)
            assertFalse(saved.importInfo!!.affectsBalance)
            batch.delete(listOf(duplicate)).getOrThrow()
            assertEquals(0L, accounts.account(saved.accountId)!!.balance.minor)
            assertEquals(if (edit == "amount") -1300L else -9900L, accounts.account("account")!!.balance.minor)
        }
    }

    private fun ImportRequest.withExtraRow(transform: (String) -> String): ImportRequest {
        val csv = bytes.decodeToString()
        return copy(bytes = (csv + "\n" + transform(csv.substringAfterLast('\n'))).toByteArray())
    }

    @Test
    fun fullRefundCancelsOnlyAnUnbookedMatchingPurchase() = runBlocking {
        val db = seededDatabase()
        val workflow = importWorkflow(db, ImportSession())
        db.categoryQueries.insertCategory("income", "ledger", null, "收入", null, "INCOME", 1, 1)
        fun pair(amount: String) = jdRequest(status = "已全额退款").withExtraRow {
            it.replace("JD-TEST", "JD-RETURN").replace("已全额退款,支出", "退款成功,收入").replace("99.00", amount)
        }
        val preview = workflow.preview(pair("99.00")).last().getOrThrow()
        assertTrue(preview.items.all { it.isSkipped })
        assertEquals(ImportReasonKind.REFUND, preview.items.last().skipReason?.kind)
        workflow.commit(preview.sessionId).getOrThrow()
        assertEquals(0L, db.accountQueries.accountBalance("account").executeAsOne())
        assertEquals(100L, workflow.preview(pair("1.00")).last().getOrThrow().incomeTotal.minor)
        assertEquals(9900L, workflow.preview(jdRequest(status = "未全额退款")).last().getOrThrow().expenseTotal.minor)
        workflow.importFirst(jdRequest())
        val refund = workflow.preview(pair("99.00")).last().getOrThrow()
        assertEquals(9900L, refund.incomeTotal.minor)
        workflow.editCategories(refund.sessionId, ImportCategoryBatchEdit(setOf(refund.items.last().id), "income")).getOrThrow()
        workflow.commit(refund.sessionId).getOrThrow()
        assertEquals(0L, db.accountQueries.accountBalance("account").executeAsOne())
    }

    @Test
    fun sameFilePrefersSuccessfulPaymentRegardlessOfOrder() = runBlocking {
        for (first in listOf("支付失败", "交易成功")) {
            val db = seededDatabase()
            val workflow = importWorkflow(db, ImportSession())
            val other = if (first == "支付失败") "交易成功" else "支付失败"
            val preview = workflow.preview(jdRequest(status = first).withExtraRow { it.replace(first, other) }).last().getOrThrow()
            assertEquals(ImportReasonKind.FAILED, preview.items.single { it.isSkipped }.skipReason?.kind)
            assertEquals(9900L, preview.expenseTotal.minor)
            assertEquals(1, workflow.commit(preview.sessionId).getOrThrow().importedCount)
        }
    }

    @Test
    fun conflictingSuccessfulRowsRequireOneExplicitChoice() = runBlocking {
        val workflow = importWorkflow(seededDatabase(), ImportSession())
        val preview = workflow.preview(jdRequest().withExtraRow { it.replace("99.00", "13.00") }).last().getOrThrow()
        assertTrue(preview.items.all { it.isSkipped && !it.isImportLocked })
        suspend fun restore(item: ImportPreviewItem) =
            workflow.editSkipped(preview.sessionId, ImportExcludeBatchEdit(setOf(item.id), false))
        assertEquals(1300L, restore(preview.items.last()).getOrThrow().expenseTotal.minor)
        assertTrue(restore(preview.items.first()).isFailure)
        assertEquals(1, workflow.commit(preview.sessionId).getOrThrow().importedCount)
    }

    @Test
    fun repaymentFeesRemainExpenses() = runBlocking {
        val workflow = importWorkflow(seededDatabase(), ImportSession())
        for (description in listOf("信用卡还款手续费", "还信用卡服务费")) {
            val preview = workflow.preview(jdRequest(description = description)).last().getOrThrow()
            assertEquals(9900L, preview.expenseTotal.minor)
        }
    }

    @Test
    fun exactOrderWinsOverChannelAndShortConflictsStayUncertain() = runBlocking {
        val workflow = importWorkflow(seededDatabase(), ImportSession())
        workflow.importFirst(wechatRequest())
        val request = jdRequest().withExtraRow { it.replace("JD-TEST", "JD-SECOND").replace("ORDER-TEST", "") }
        val preview = workflow.preview(request).last().getOrThrow()
        assertEquals(ImportDuplicateStatus.CROSS_PLATFORM, preview.items.first().duplicateStatus)
        assertEquals(ImportDuplicateStatus.SUSPECTED, preview.items.last().duplicateStatus)
        val another = importWorkflow(seededDatabase(), ImportSession())
        another.importFirst(jdRequest(order = "A12"))
        val item = another.preview(wechatRequest(order = "B23")).last().getOrThrow().items.single()
        assertEquals(ImportDuplicateStatus.SUSPECTED, item.duplicateStatus)
        assertFalse(item.isExcluded)
    }

    @Test
    fun splitOrdersSharingExternalIdWithDifferentMerchantOrdersBothImport() = runBlocking {
        val db = seededDatabase()
        val workflow = importWorkflow(db, ImportSession())
        val csv = """
            交易时间,商户名称,交易说明,金额,收/付款方式,交易状态,收/支,交易分类,交易订单号,商家订单号,备注
            2026-06-17 22:43:02,京东平台商户,商品A,100.00,微信支付,交易成功,支出,食品酒饮,SHARED-TRADE,ORDER-A,
            2026-06-17 22:43:53,京东平台商户,商品B,200.00,微信支付,交易成功,支出,食品酒饮,SHARED-TRADE,ORDER-B,
        """.trimIndent()

        val preview = workflow.preview(ImportRequest("ledger", "jd.csv", csv.toByteArray(), ImportFormat.JD)).last().getOrThrow()
        assertTrue(preview.items.none { it.isSkipped })
        assertEquals(30_000L, preview.expenseTotal.minor)
        assertEquals(2, workflow.commit(preview.sessionId).getOrThrow().importedCount)

        // 再次导入同一文件时应全部识别为已存在
        val reimport = workflow.preview(ImportRequest("ledger", "jd.csv", csv.toByteArray(), ImportFormat.JD)).last().getOrThrow()
        assertTrue(reimport.items.all { it.duplicateStatus == ImportDuplicateStatus.CONFIRMED })
    }

    @Test
    fun wechatFullRefundIncomeOnlySkipsWhenMatchedAndPartialRefundsStayVisible() = runBlocking {
        val db = seededDatabase()
        db.categoryQueries.insertCategory("income", "ledger", null, "收入", null, "INCOME", 1, 1)
        val workflow = importWorkflow(db, ImportSession())
        val bytes = ByteArrayOutputStream().use { out ->
            XSSFWorkbook().use { wb ->
                val sheet = wb.createSheet()
                listOf(
                    listOf("交易时间", "交易类型", "交易对方", "商品", "收/支", "金额(元)", "支付方式", "当前状态", "交易单号", "商户单号", "备注"),
                    listOf("2026-01-02 10:00:00", "商户消费", "示例店A", "商品", "支出", "¥50.00", "零钱", "已全额退款", "WX1", "M1", ""),
                    listOf("2026-01-02 11:00:00", "示例店A-退款", "示例店A", "商品", "收入", "¥50.00", "零钱", "已全额退款", "WX2", "M-NEW", ""),
                    listOf("2026-01-03 10:00:00", "示例店B-退款", "示例店B", "跨期退款", "收入", "¥30.00", "零钱", "已全额退款", "WX3", "M-CROSS", ""),
                    listOf("2026-01-04 10:00:00", "商户消费", "示例店C", "商品", "支出", "¥40.00", "零钱", "已退款(¥10.00)", "WX4", "M4", ""),
                    listOf("2026-01-04 11:00:00", "示例店C-退款", "示例店C", "商品", "收入", "¥10.00", "零钱", "已退款¥10.00", "WX5", "", ""),
                    listOf("2026-01-05 10:00:00", "转账", "示例好友", "转账", "支出", "¥20.00", "零钱", "对方已退还", "WX6", "M6", ""),
                ).forEachIndexed { r, row ->
                    val excelRow = sheet.createRow(r)
                    row.forEachIndexed { c, value -> excelRow.createCell(c).setCellValue(value) }
                }
                wb.write(out)
            }
            out.toByteArray()
        }

        val items = workflow.preview(ImportRequest("ledger", "wechat.xlsx", bytes, ImportFormat.WECHAT)).last().getOrThrow().items
        val byId = items.associateBy { it.raw.externalId }
        assertTrue(byId.getValue("WX1").isSkipped)
        assertTrue(byId.getValue("WX2").isSkipped)
        assertEquals(ImportReasonKind.REFUNDED, byId.getValue("WX2").skipReason?.kind)
        assertFalse(byId.getValue("WX3").isSkipped, "无同文件原单的跨期全额退款收入应保留待核对")
        assertFalse(byId.getValue("WX4").isSkipped)
        assertFalse(byId.getValue("WX5").isSkipped)
        assertEquals(ImportReasonKind.REVERSAL, byId.getValue("WX6").exclusionReason?.kind)
    }

    @Test
    fun subdividedNeutralReasonsAndAlipayCompositeAccountMatch() = runBlocking {
        val db = seededDatabase()
        db.accountQueries.insertAccount("psbc", "邮储银行储蓄卡", "BANK", "landmark", null, 0, 0, null, 0, "HUSBAND", 1, 0, 1, 1)
        val workflow = importWorkflow(db, ImportSession())
        val csv = """
            交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注
            2026-01-01 10:00:00,投资理财,示例基金,a,申购,不计收支,100.00,余额宝,交易成功,A1,O1,
            2026-01-01 11:00:00,账户存取,示例银行,a,提现,不计收支,200.00,账户余额,交易成功,A2,O2,
            2026-01-01 12:00:00,信用借还,示例免押,a,解冻,不计收支,50.00,花呗,解冻成功,A3,O3,
            2026-01-01 13:00:00,餐饮美食,示例餐厅,a,午餐,支出,30.00,邮储银行储蓄卡(0000)&红包,交易成功,A4,ORDER-4,
            2026-01-01 14:00:00,餐饮美食,示例餐厅,a,退款,不计收支,10.00,邮储银行储蓄卡(0000),退款成功,A5,ORDER-4,
        """.trimIndent()

        val items = workflow.preview(
            ImportRequest("ledger", "alipay.csv", csv.toByteArray(charset("GB18030")), ImportFormat.ALIPAY),
        ).last().getOrThrow().items.associateBy { it.raw.externalId }

        assertEquals(ImportReasonKind.INVESTMENT, items.getValue("A1").skipReason?.kind)
        assertEquals(ImportReasonKind.INTERNAL_TRANSFER, items.getValue("A2").skipReason?.kind)
        assertEquals(ImportReasonKind.CREDIT, items.getValue("A3").skipReason?.kind)
        assertEquals("psbc", items.getValue("A4").accountId)
        assertEquals(ImportReasonKind.PARTIAL_REFUND, items.getValue("A5").skipReason?.kind)
    }

    @Test
    fun alipayFamilyCardConsumptionImportsAsExpenseWhileRefundClosedCreditStaySkipped() = runBlocking {
        val db = seededDatabase()
        val workflow = importWorkflow(db, ImportSession())
        val csv = """
            交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注
            2026-04-01 10:00:00,餐饮美食,示例餐厅,a,午餐,不计收支,35.00,亲情卡,交易成功,FC-1,ORDER-FC1,
            2026-04-01 11:00:00,餐饮美食,示例餐厅,a,部分退,不计收支,10.00,亲情卡,退款成功,FC-2,ORDER-FC1,
            2026-04-01 12:00:00,餐饮美食,示例餐厅,a,取消,不计收支,15.00,亲情卡,交易关闭,FC-3,ORDER-FC3,
            2026-04-01 13:00:00,信用借还,示例免押,a,免押,不计收支,5.00,亲情卡,交易成功,FC-4,ORDER-FC4,
        """.trimIndent()

        val preview = workflow.preview(
            ImportRequest("ledger", "alipay.csv", csv.toByteArray(charset("GB18030")), ImportFormat.ALIPAY),
        ).last().getOrThrow()
        val byId = preview.items.associateBy { it.raw.externalId }

        val expense = byId.getValue("FC-1")
        assertFalse(expense.isSkipped)
        assertFalse(expense.isExcluded)
        assertEquals(TransactionType.EXPENSE, expense.type)
        assertEquals("expense", expense.categoryId)
        assertEquals(3_500L, preview.expenseTotal.minor)

        assertEquals(ImportReasonKind.PARTIAL_REFUND, byId.getValue("FC-2").skipReason?.kind)
        assertEquals(ImportReasonKind.CLOSED, byId.getValue("FC-3").skipReason?.kind)
        assertEquals(ImportReasonKind.CREDIT, byId.getValue("FC-4").skipReason?.kind)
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
    )
}
