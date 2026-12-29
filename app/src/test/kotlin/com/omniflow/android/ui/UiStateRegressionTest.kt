package com.omniflow.android.ui

import com.omniflow.android.AiCredentials
import com.omniflow.android.AiProviderProfile
import com.omniflow.android.AiSettings
import com.omniflow.android.ui.feature.analytics.AnalyticsUiState
import com.omniflow.android.ui.feature.search.SearchController
import com.omniflow.core.domain.model.*
import kotlinx.coroutines.CompletableDeferred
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
        assertNull(state.copy(scope = LedgerScope.Single("b")).currentDashboard)
        assertNull(state.copy(range = DateRange.ofMonth(2026, 12)).currentDashboard)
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
    fun restoreInvalidatesDraftAndToggleUsesRestoredSettings() {
        var json = "{}"
        val store = AiCredentials({ json }, { json = it })
        val old = AiProviderProfile("a", "旧", "", "", "a")
        store.update { AiSettings(providers = listOf(old)) }
        val draft = store.settings.value
        val restored = AiSettings(providers = listOf(old.copy(id = "b", name = "新")))
        store.restoreSettings(Json.encodeToString(AiSettings.serializer(), restored))
        store.update(draft) { draft }
        store.update { it.copy(enabled = true) }
        assertEquals(restored.copy(enabled = true), Json.decodeFromString(AiSettings.serializer(), store.exportSettings()))
        store.restoreSettings("{}")
        assertEquals(AiSettings(), store.settings.value)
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
