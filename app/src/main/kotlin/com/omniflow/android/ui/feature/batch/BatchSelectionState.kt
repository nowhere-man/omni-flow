package com.omniflow.android.ui.feature.batch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

internal enum class BatchDialog { DELETE, CATEGORY, ACCOUNT, LEDGER }

@Stable
class BatchSelectionState(private val ids: () -> Set<String>) {
    private var allIds = emptySet<String>()
    internal var dialog by mutableStateOf<BatchDialog?>(null)
    private var selectedIds by mutableStateOf<Set<String>?>(null)

    val isActive: Boolean get() = selectedIds != null
    val count: Int get() = selectedIds.orEmpty().size
    val isAllSelected: Boolean get() = count > 0 && selectedIds == allIds

    fun isSelected(id: String): Boolean = id in selectedIds.orEmpty()

    fun startSelection(id: String) {
        if (!isActive) allIds = ids()
        if (id in allIds) selectedIds = setOf(id)
    }

    fun toggle(id: String) {
        val selected = selectedIds ?: return
        if (id in allIds) selectedIds = if (id in selected) selected - id else selected + id
    }

    fun toggleAll() {
        selectedIds = if (isAllSelected) emptySet() else allIds
    }

    fun takeSelected(): List<String> = selectedIds.orEmpty().toList().also { clear() }

    fun clear() {
        dialog = null
        allIds = emptySet()
        selectedIds = null
    }
}

// 选择和弹窗只属于当前结果，换账本、月份或搜索结果时一同重置。
@Composable
internal fun <T : Any> rememberBatchSelectionState(source: T?, ids: (T) -> Set<String>): BatchSelectionState =
    remember(source) { BatchSelectionState { source?.let(ids).orEmpty() } }
