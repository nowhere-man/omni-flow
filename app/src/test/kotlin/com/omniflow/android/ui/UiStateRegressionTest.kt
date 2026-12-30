package com.omniflow.android.ui

import com.omniflow.android.AiCredentials
import com.omniflow.android.AiProviderProfile
import com.omniflow.android.AiSettings
import com.omniflow.android.ui.feature.analytics.AnalyticsUiState
import com.omniflow.android.ui.feature.search.SearchController
import com.omniflow.core.domain.model.*
import com.omniflow.core.domain.usecase.CreateImportPreviewUseCase
import com.omniflow.core.parser.ImportFormat
import com.omniflow.core.parser.RawTransaction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlin.test.*

class UiStateRegressionTest {
    @Test
    fun staleDashboardCannotProvideAmountsOrYearTable() {
        val range = DateRange.ofMonth(2026, 11)
        val query = AnalyticsQuery(LedgerScope.Single("a"), range)
        val total = TransactionSummary(Money(12500), Money(100000))
        val dashboard = AnalyticsDashboardState(
            query, total, total, ChartData(range, TimeGranularity.DAY, emptyList()),
            emptyList(), emptyList(), emptyList(), StatementTable(2026, emptyList(), total),
        )
        val state = AnalyticsUiState(dashboard = dashboard, scope = query.scope, range = range)
        assertEquals(dashboard, state.currentDashboard)
        val opened = state.openStatement(2026)
        assertEquals(dashboard.yearStatement, opened.statement?.table)
        val switched = opened.openStatement(2025)
        val loading = assertNotNull(switched.statement)
        assertTrue(loading.loading)
        assertEquals(2025, loading.year)
        assertNull(loading.table)
        val failed = switched.copy(statement = loading.copy(error = "加载失败"))
        assertFalse(failed.statement!!.loading)
        assertNull(failed.statement.table)
        assertTrue(failed.openStatement(2025).statement!!.loading)
        assertNull(failed.copy(scope = LedgerScope.Single("b")).openStatement(2026).statement?.table)
        assertNull(state.copy(scope = LedgerScope.Single("b")).currentDashboard)
        assertNull(state.copy(range = DateRange.ofMonth(2026, 12)).currentDashboard)
    }

    @Test
    fun onlyOneCommitCanAdvanceTheCurrentFile() = runBlocking {
        val first = ImportPreviewState("one", "ledger", ImportFormat.JD, emptyList())
        val second = first.copy(sessionId = "two")
        val state = MutableStateFlow(MoreUiState(importPreview = first, importBatchTotal = 2))
        val gate = CompletableDeferred<Unit>()
        var writes = 0
        var advances = 0
        suspend fun commit() = state.commitCurrentImport({ _, _, _ ->
            writes++
            gate.await()
            Result.success(ImportCommitResult(1, 0, 0))
        }) {
            advances++
            state.value = state.value.copy(importPreview = second, isImporting = false)
        }
        val job = launch { commit() }
        yield()
        assertTrue(state.value.importLocked)
        assertFalse(state.value.copy(importPreview = first.copy(phase = ImportPreviewPhase.PARSING)).importLocked)
        repeat(3) { commit() }
        gate.complete(Unit)
        job.join()
        assertEquals(1, writes)
        assertEquals(1, advances)
        assertEquals(second, state.value.importPreview)
        assertFalse(state.value.importLocked)
        state.commitCurrentImport({ _, _, _ ->
            state.value = state.value.copy(importPreview = null)
            Result.success(ImportCommitResult(1, 0, 0))
        }) { fail("已结束的会话不能推进队列") }
    }

    @Test
    fun failedImportUnlocksTheSamePreviewForRetry() = runBlocking {
        val preview = ImportPreviewState("one", "ledger", ImportFormat.JD, emptyList())
        val state = MutableStateFlow(MoreUiState(importPreview = preview))
        state.commitCurrentImport({ _, _, _ -> Result.failure(IllegalStateException("未入账")) }) { fail() }
        assertFalse(state.value.importLocked)
        assertEquals(preview, state.value.importPreview)
        assertEquals("未入账", state.value.error)
    }

    @Test
    fun cancelledDetailsCannotReplaceTheCurrentRecordOrCloseAnotherRoute() = runBlocking {
        fun record(id: String) = TransactionRecordDetailUiState(
            transaction = Transaction(id, "l", "a", "c", Money(100), TransactionType.EXPENSE,
                Instant.fromEpochSeconds(1), null, false, null, null),
        )
        val a = TransactionDetailState("a")
        val b = TransactionDetailState("b")
        val load = CompletableDeferred<Unit>()
        val slow = launch { a.load { id ->
            withContext(NonCancellable) { load.await() }
            record(id)
        } }
        yield()
        slow.cancel()
        b.load { record(it) }
        load.complete(Unit)
        slow.join()
        assertNull(a.state.transaction)
        assertEquals("b", b.state.transaction?.id)
        val wrong = TransactionDetailState("b")
        wrong.load { record("a") }
        wrong.delete({ fail("不能删除其他交易") }) { fail() }
        val saved = CompletableDeferred<Unit>()
        val deletion = launch {
            b.delete({ id ->
                assertEquals("b", id)
                withContext(NonCancellable) { saved.await() }
                Result.success(Unit)
            }) { fail("不能关闭新页面") }
        }
        yield()
        assertTrue(b.state.isDeleting)
        b.delete({ fail("不能重复删除") }) { fail() }
        deletion.cancel()
        saved.complete(Unit)
        deletion.join()
    }

    @Test
    fun budgetMonthChangesOnlyAtTheMonthBoundary() = runBlocking {
        val dates = flowOf(LocalDate(2026, 12, 30), LocalDate(2026, 12, 31), LocalDate(2027, 1, 1))
        assertEquals(listOf(DateRange.ofMonth(2026, 12), DateRange.ofMonth(2027, 1)), dates.monthRanges().toList())
    }

    @Test
    fun importLabelsAndJumpCountsUseTheSameBucketsAsTheList() {
        val raw = RawTransaction(ImportFormat.WECHAT, Instant.fromEpochSeconds(1), Money(9900),
            TransactionType.EXPENSE, false, "零钱", "示例", "w", "商户消费")
        fun item(row: RawTransaction) = CreateImportPreviewUseCase().fromRaw("s", "l", row.format, listOf(row)).items.single()
        val cases = listOf(
            raw.copy(tradeStatus = "交易关闭") to "已跳过 · 交易关闭",
            raw.copy(tradeStatus = "交易失败") to "已跳过 · 交易失败",
            raw.copy(tradeStatus = "已全额退款") to "已跳过 · 已全额退款",
            raw.copy(tradeStatus = "退款成功", type = null, isExcluded = true) to "已跳过 · 退款",
            raw.copy(tradeStatus = "已退款(¥10.00)") to "部分退款",
            raw.copy(tradeStatus = "对方已退还") to "不计收支 · 冲正/退还",
            raw.copy(amount = Money.Zero) to "已跳过 · 零金额",
            raw.copy(type = null, isExcluded = true) to "已跳过 · 中性交易",
            raw.copy(type = null, isExcluded = true, sourceCategory = "投资理财") to "已跳过 · 理财投资",
            raw.copy(type = null, isExcluded = true, sourceCategory = "零钱提现") to "已跳过 · 内部划转",
            raw.copy(type = null, isExcluded = true, sourceCategory = "信用卡还款") to "已跳过 · 信用卡还款",
            raw.copy(sourceCategory = "信用卡还款") to "不计收支 · 信用卡还款",
            raw.copy(format = ImportFormat.CCB, sourceCategory = "银转证") to "不计收支 · 理财投资",
            raw.copy(format = ImportFormat.CMB, sourceCategory = "冲补账处理") to "不计收支 · 冲正/退还",
            raw.copy(format = ImportFormat.CCB, sourceCategory = "收回贷款本息") to "不计收支 · 信用借还",
        )
        cases.forEach { (row, label) -> assertEquals(label, item(row).statusLabel()) }
        val skipped = item(raw).withSkipped(true)
        assertEquals("已跳过 · 手动", skipped.statusLabel())
        assertEquals("不计收支 · 手动", item(raw).withSelection(false, true).statusLabel())
        assertEquals("关联已变更，待核对", ImportReason(ImportReasonKind.LINK_CHANGED).label())
        val existing = item(raw).copy(match = ImportMatch(ImportDuplicateStatus.CONFIRMED),
            skipReason = ImportReason(ImportReasonKind.EXISTING))
        fun target(vararg rows: ImportPreviewItem) =
            ImportFilter.entries.associateWith { filter -> rows.count(filter::matches) }.skippedTarget()
        assertEquals(ImportFilter.EXISTING to 1, target(existing))
        assertEquals(ImportFilter.SKIPPED to 1, target(existing, skipped))
        assertNull(target())
    }

    @Test
    fun tagChangesRequeryOnlyCommittedSearches() = runBlocking {
        val scope = CoroutineScope(coroutineContext + SupervisorJob())
        val tags = MutableStateFlow(Result.success(listOf(Tag("t", "l", "原名"))))
        val controller = SearchController(scope, { query ->
            val amount = if (query.tagNames.isEmpty()) Money(200) else Money(100)
            Result.success(SearchResult(emptyList(), TransactionSummary(amount, Money.Zero)))
        }, { emptyFlow() }, { tags })
        try {
            withTimeout(5000) {
                controller.setSearchScope(LedgerScope.Single("l"))
                controller.searchUiState.first { it.tags.isNotEmpty() }
                controller.toggleSearchTag("原名")
                controller.runSearch()
                controller.searchUiState.first { it.result?.summary?.expenseTotal == Money(100) }
                tags.value = Result.failure(IllegalStateException())
                yield()
                assertEquals(setOf("原名"), controller.searchUiState.value.query.tagNames)
                tags.value = Result.success(listOf(Tag("t", "l", "新名")))
                controller.searchUiState.first { it.result?.summary?.expenseTotal == Money(200) }
                controller.toggleSearchTag("新名")
                tags.value = Result.success(emptyList())
                controller.searchUiState.first { it.tags.isEmpty() }
                assertNull(controller.searchUiState.value.result)
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun restoreInvalidatesDraftAndToggleUsesRestoredSettings() = runBlocking {
        var json = "{}"
        val store = AiCredentials({ json }, { json = it })
        val old = AiProviderProfile("a", "旧", "", "", "a")
        store.update(store.settings.value) { AiSettings(providers = listOf(old)) }.getOrThrow()
        val draft = store.settings.value
        val restored = AiSettings(providers = listOf(old.copy(id = "b", name = "新")))
        store.restoreSettings(Json.encodeToString(AiSettings.serializer(), restored))
        assertTrue(store.update(draft) { draft }.isFailure)
        store.update(store.settings.value) { it.copy(enabled = true) }.getOrThrow()
        assertEquals(restored.copy(enabled = true), Json.decodeFromString(AiSettings.serializer(), store.exportSettings()))
        store.restoreSettings("{}")
        assertEquals(AiSettings(), store.settings.value)
    }

    @Test
    fun aiWriteFailureRetainsSettingsAndCanRetryOffCallerThread() = runBlocking {
        val caller = Thread.currentThread()
        var fail = true
        val store = AiCredentials({ "{}" }, {
            assertNotSame(caller, Thread.currentThread())
            if (fail) error("模拟写入失败")
        })
        val original = store.settings.value
        suspend fun toggle() = store.update(original) { it.copy(enabled = true) }
        assertTrue(toggle().isFailure)
        assertEquals(original, store.settings.value)
        fail = false
        toggle().getOrThrow()
        assertTrue(store.settings.value.enabled)
    }

    @Test
    fun failedWriteKeepsSheetOpenAndCanRetry() = runBlocking {
        val save = SheetSaveState(this)
        val gate = CompletableDeferred<Result<Unit>>()
        var advanced = 0
        save.submit({ gate.await() }) { advanced++ }
        save.submit({ Result.success(Unit) }) { advanced++ }
        assertTrue(save.saving)
        gate.complete(Result.failure(IllegalStateException("未保存")))
        yield()
        assertEquals(0, advanced)
        assertEquals("未保存", save.error)
        save.submit({ Result.success(Unit) }) { advanced++ }
        yield()
        assertEquals(1, advanced)
        assertNull(save.error)
    }
}
