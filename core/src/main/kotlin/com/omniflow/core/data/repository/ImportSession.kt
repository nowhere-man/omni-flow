package com.omniflow.core.data.repository

import com.omniflow.core.domain.model.withSkipped
import com.omniflow.core.domain.model.withMatch
import com.omniflow.core.domain.model.orderKey
import com.omniflow.core.domain.repository.TransactionDedupeRepository
import com.omniflow.core.domain.model.forOwnerAndType
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.withSelection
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
    private var dedupe: TransactionDedupeRepository? = null
    private var current: ImportPreviewState? = null
    private var owners: Map<AccountId, RoleId> = emptyMap()

    @Synchronized
    fun create(
        sessionId: String,
        ledgerId: String,
        format: ImportFormat,
        items: List<ImportPreviewItem>,
        ownerRoleId: RoleId? = null,
        dedupe: TransactionDedupeRepository? = null,
        accountOwners: Map<AccountId, RoleId> = emptyMap(),
    ) {
        this.dedupe = dedupe
        owners = accountOwners
        current = ImportPreviewState(sessionId, ledgerId, format, items, ownerRoleId = ownerRoleId)
    }

    @Synchronized
    fun state(sessionId: String) = current?.takeIf { it.sessionId == sessionId }

    @Synchronized
    fun delete(sessionId: String) {
        if (current?.sessionId == sessionId) {
            current = null
            dedupe = null
            owners = emptyMap()
        }
    }

    @Synchronized
    private fun update(sessionId: String, ids: Set<String>?, edit: (ImportPreviewItem) -> ImportPreviewItem): ImportPreviewState {
        val state = state(sessionId) ?: error("导入会话不存在或已结束")
        var count = 0
        var rematch = false
        val items = state.items.map { item ->
            if (ids != null && item.id !in ids) return@map item
            count++
            val updated = edit(item)
            if (item.matchOwnerRole != updated.matchOwnerRole || item.type != updated.type ||
                item.isSkipped != updated.isSkipped || item.isExcluded != updated.isExcluded ||
                item.exclusionOverridden != updated.exclusionOverridden
            ) rematch = true
            require(updated.duplicateStatus != ImportDuplicateStatus.CONFIRMED || updated.isSkipped) {
                "已确认重复的明细不能入账"
            }
            require(updated.raw.amount.minor > 0L || updated.isSkipped) {
                "零金额明细不能入账"
            }
            updated
        }
        require(ids == null || count == ids.size) { "导入预览项不存在" }
        val checked = if (rematch) recheck(state, items) else items
        return state.copy(items = checked).also { current = it }
    }

    private fun recheck(state: ImportPreviewState, items: List<ImportPreviewItem>): List<ImportPreviewItem> {
        val matches = dedupe?.check(state.ledgerId, items) ?: return items
        val includedOrders = mutableMapOf<String, MutableList<String?>>()
        return items.mapIndexed { index, item ->
            val match = matches[index]
            val category = if (item.categoryOrigin == ImportCategoryOrigin.NONE) match.categoryId else null
            val matched = item.withMatch(match)
            val updated = if (category == null) matched else matched.copy(categoryId = category)
            val id = updated.raw.externalId
            if (!updated.isSkipped && id != null) {
                val order = updated.raw.orderKey
                val seen = includedOrders.getOrPut(id) { mutableListOf() }
                require(seen.none { it == null || order == null || it == order }) { "相同交易号只能选择一笔" }
                seen += order
            }
            updated
        }
    }

    fun updateItem(edit: ImportPreviewEdit) = update(edit.sessionId, setOf(edit.itemId)) { existing ->
        existing.forOwnerAndType(owners[edit.accountId], edit.type).copy(
            type = edit.type,
            categoryId = edit.categoryId,
            categoryOrigin = if (edit.categoryId != existing.categoryId) {
                ImportCategoryOrigin.USER
            } else {
                existing.categoryOrigin
            },
            accountId = edit.accountId,
            matchOwnerRole = if (edit.accountId == existing.accountId) existing.matchOwnerRole else owners[edit.accountId],
            note = edit.note?.trim()?.takeIf(String::isNotEmpty),
            tags = edit.tags.map(String::trim).filter(String::isNotEmpty).distinct(),
        ).withSelection(edit.isSkipped, edit.isExcluded)
    }

    fun updateCategories(sessionId: String, itemIds: Set<String>, categoryId: String?, type: TransactionType? = null) =
        update(sessionId, itemIds) {
            it.copy(type = type ?: it.type, categoryId = categoryId, categoryOrigin = ImportCategoryOrigin.USER)
        }

    fun updateAccounts(sessionId: String, itemIds: Set<String>, accountId: String) =
        update(sessionId, itemIds) { it.copy(accountId = accountId, matchOwnerRole = owners[accountId]) }

    fun updateSkipped(sessionId: String, itemIds: Set<String>, isSkipped: Boolean) =
        update(sessionId, itemIds) { it.withSkipped(isSkipped) }

    fun transformItems(sessionId: String, transform: (ImportPreviewItem) -> ImportPreviewItem) =
        update(sessionId, null, transform)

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
