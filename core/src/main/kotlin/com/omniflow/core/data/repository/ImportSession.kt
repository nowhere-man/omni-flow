package com.omniflow.core.data.repository

import com.omniflow.core.domain.model.ImportCategoryOrigin
import com.omniflow.core.domain.model.ImportDuplicateStatus
import com.omniflow.core.domain.model.ImportPreviewEdit
import com.omniflow.core.domain.model.ImportPreviewItem
import com.omniflow.core.domain.model.ImportPreviewState
import com.omniflow.core.domain.model.RoleId
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.parser.ImportFormat

/** 只保留正在编辑的预览，原始账单不写入数据库。 */
class ImportSession {
    private var current: ImportPreviewState? = null

    @Synchronized
    fun create(
        sessionId: String,
        ledgerId: String,
        format: ImportFormat,
        items: List<ImportPreviewItem>,
        ownerRoleId: RoleId? = null,
    ) {
        current = ImportPreviewState(sessionId, ledgerId, format, items, ownerRoleId = ownerRoleId)
    }

    @Synchronized
    fun state(sessionId: String) = current?.takeIf { it.sessionId == sessionId }

    @Synchronized
    fun delete(sessionId: String) {
        if (current?.sessionId == sessionId) current = null
    }

    @Synchronized
    private fun update(sessionId: String, ids: Set<String>, edit: (ImportPreviewItem) -> ImportPreviewItem): ImportPreviewState {
        val state = state(sessionId) ?: error("导入会话不存在或已结束")
        var count = 0
        val items = state.items.map { item ->
            if (item.id !in ids) return@map item
            count++
            val updated = edit(item)
            require(updated.duplicateStatus != ImportDuplicateStatus.CONFIRMED || updated.isSkipped) {
                "已确认重复的明细不能入账"
            }
            require(updated.raw.amount.minor > 0L || updated.isSkipped) {
                "零金额明细不能入账"
            }
            updated
        }
        require(count == ids.size) { "导入预览项不存在" }
        return state.copy(items = items).also { current = it }
    }

    fun updateItem(edit: ImportPreviewEdit) = update(edit.sessionId, setOf(edit.itemId)) { existing ->
        existing.copy(
            type = edit.type,
            categoryId = edit.categoryId,
            categoryOrigin = if (edit.categoryId != existing.categoryId) {
                ImportCategoryOrigin.USER
            } else {
                existing.categoryOrigin
            },
            accountId = edit.accountId,
            note = edit.note?.trim()?.takeIf(String::isNotEmpty),
            tags = edit.tags.map(String::trim).filter(String::isNotEmpty).distinct(),
            isExcluded = edit.isExcluded,
            isSkipped = edit.isSkipped,
        )
    }

    fun updateCategories(sessionId: String, itemIds: Set<String>, categoryId: String?, type: TransactionType? = null) =
        update(sessionId, itemIds) {
            it.copy(type = type ?: it.type, categoryId = categoryId, categoryOrigin = ImportCategoryOrigin.USER)
        }

    fun updateAccounts(sessionId: String, itemIds: Set<String>, accountId: String) =
        update(sessionId, itemIds) { it.copy(accountId = accountId) }

    fun updateSkipped(sessionId: String, itemIds: Set<String>, isSkipped: Boolean) =
        update(sessionId, itemIds) { item ->
            if (!isSkipped && item.raw.type == null && item.raw.isExcluded && item.isSkipped) {
                // 从「不计收支」恢复入账时默认解除不计统计标记，避免入账后隐身在首页与统计外；
                // 如需入账但不计统计，可在详情抽屉里单独打开「不计收支」。
                item.copy(isSkipped = false, isExcluded = false)
            } else {
                item.copy(isSkipped = isSkipped)
            }
        }

    @Synchronized
    fun transformItems(sessionId: String, transform: (ImportPreviewItem) -> ImportPreviewItem): ImportPreviewState {
        val state = state(sessionId) ?: error("导入会话不存在或已结束")
        val items = state.items.map { item ->
            val updated = transform(item)
            require(updated.duplicateStatus != ImportDuplicateStatus.CONFIRMED || updated.isSkipped) {
                "已确认重复的明细不能入账"
            }
            require(updated.raw.amount.minor > 0L || updated.isSkipped) {
                "零金额明细不能入账"
            }
            updated
        }
        return state.copy(items = items).also { current = it }
    }

    fun applySuggestions(state: ImportPreviewState): ImportPreviewState {
        val suggestions = state.items.filter { it.categoryOrigin == ImportCategoryOrigin.AI }.associateBy { it.id }
        return update(state.sessionId, suggestions.keys) { item ->
            val suggestion = suggestions.getValue(item.id)
            if (!item.isSkipped && item.categoryId == null && item.type == suggestion.type) {
                item.copy(categoryId = suggestion.categoryId, categoryOrigin = ImportCategoryOrigin.AI)
            } else item
        }
    }
}
