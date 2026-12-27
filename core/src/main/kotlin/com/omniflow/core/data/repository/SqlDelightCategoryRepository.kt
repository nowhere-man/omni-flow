package com.omniflow.core.data.repository

import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.CategoryId
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.repository.CategoryRepository
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

class SqlDelightCategoryRepository(
    private val database: OmniFlowDatabase,
    private val now: () -> Instant = { Clock.System.now() },
) : CategoryRepository {
    override suspend fun activeCategories(ledgerId: String): List<Category> = database.categoryQueries
        .activeCategoriesForLedger(ledgerId)
        .executeAsList()
        .map {
            Category(
                id = it.id,
                ledgerId = it.ledger_id,
                parentId = it.parent_id,
                name = it.name,
                iconKey = it.icon_key,
                type = TransactionType.valueOf(it.type),
            )
        }

    override suspend fun create(category: Category) {
        validateCategory(category)
        val timestamp = now().toEpochMilliseconds()
        database.categoryQueries.insertCategory(
            id = category.id,
            ledger_id = category.ledgerId,
            parent_id = category.parentId,
            name = category.name.trim(),
            icon_key = category.iconKey?.trim()?.takeIf(String::isNotEmpty),
            type = category.type.name,
            created_at = timestamp,
            updated_at = timestamp,
        )
    }

    override suspend fun update(category: Category) {
        validateCategory(category)
        val changed = database.categoryQueries.updateCategory(
            name = category.name.trim(),
            icon_key = category.iconKey?.trim()?.takeIf(String::isNotEmpty),
            updated_at = now().toEpochMilliseconds(),
            id = category.id,
            ledger_id = category.ledgerId,
            type = category.type.name,
        ).value
        require(changed == 1L) { "分类不存在或已删除" }
    }

    override suspend fun reorderPrimary(
        ledgerId: String,
        type: TransactionType,
        categoryIds: List<CategoryId>,
    ) {
        val active = database.categoryQueries.activeCategoriesForLedger(ledgerId).executeAsList()
            .filter { it.parent_id == null && it.type == type.name }.associate { it.id to it.sort_order }
        require(categoryIds.size == active.size && categoryIds.toSet() == active.keys) {
            "分类顺序与当前一级分类不一致"
        }
        val timestamp = now().toEpochMilliseconds()
        database.transaction {
            categoryIds.forEachIndexed { index, id ->
                if (active[id] == index.toLong()) return@forEachIndexed
                database.categoryQueries.updatePrimaryCategorySortOrder(
                    sort_order = index.toLong(),
                    updated_at = timestamp,
                    id = id,
                    ledger_id = ledgerId,
                    type = type.name,
                )
            }
        }
    }

    override suspend fun delete(categoryId: CategoryId) {
        database.transaction {
            require(database.categoryQueries.activeChildCategoryId(categoryId).executeAsOneOrNull() == null) {
                "请先删除二级分类"
            }
            require(database.transactionQueries.transactionForCategory(categoryId).executeAsOneOrNull() == null) {
                "该分类仍有流水，请先迁移流水"
            }
            database.ruleQueries.deleteRulesForCategory(categoryId)
            database.categoryMemoryQueries.deleteCategoryMemoriesForCategory(categoryId)
            database.budgetQueries.deleteBudgetsForCategory(categoryId)
            database.categoryQueries.deleteCategory(categoryId)
        }
    }

    private fun validateCategory(category: Category) {
        require(category.name.isNotBlank()) { "分类名称不能为空" }
        require(database.ledgerQueries.activeLedgerId(category.ledgerId).executeAsOneOrNull() != null) {
            "账本不存在或已删除"
        }
        if (category.parentId == null) {
            require(!category.iconKey.isNullOrBlank()) { "一级分类必须选择图标" }
            return
        }

        require(database.categoryQueries.activePrimaryCategoryTypeForLedger(
            id = category.parentId,
            ledger_id = category.ledgerId,
        ).executeAsOneOrNull() == category.type.name) {
            "二级分类的一级分类不存在或交易类型不一致"
        }
    }
}
