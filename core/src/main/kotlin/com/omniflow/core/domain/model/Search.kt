package com.omniflow.core.domain.model

data class AmountFilter(
    val exact: Money? = null,
    val minimum: Money? = null,
    val maximum: Money? = null,
) {
    init {
        require(exact == null || (minimum == null && maximum == null)) {
            "精确金额不能与金额范围同时使用"
        }
        require(minimum == null || maximum == null || minimum <= maximum) {
            "最小金额不能大于最大金额"
        }
    }
}

data class TransactionSearchQuery(
    val scope: LedgerScope = LedgerScope.All,
    val keyword: String = "",
    val primaryCategoryText: String = "",
    val secondaryCategoryText: String = "",
    val tagText: String = "",
    val noteText: String = "",
    val type: TransactionType? = null,
    val categoryType: TransactionType? = null,
    val primaryCategoryId: CategoryId? = null,
    val secondaryCategoryId: CategoryId? = null,
    val tagId: TagId? = null,
    val tagNames: Set<String> = emptySet(),
    val accountId: AccountId? = null,
    val amount: AmountFilter = AmountFilter(),
    val dateRange: DateRange? = null,
) {
    fun withScope(scope: LedgerScope): TransactionSearchQuery {
        if (scope == this.scope) return this
        return copy(scope = scope, primaryCategoryId = null, secondaryCategoryId = null, tagId = null)
    }

    fun withType(type: TransactionType?): TransactionSearchQuery {
        val query = copy(type = type)
        return if (type != null && categoryType != null && categoryType != type) query.withCategory(null) else query
    }

    fun withCategory(primary: Category?, secondary: Category? = null): TransactionSearchQuery = copy(
        primaryCategoryText = primary?.name.orEmpty(),
        secondaryCategoryText = secondary?.name.orEmpty(),
        primaryCategoryId = primary?.id.takeIf { scope is LedgerScope.Single },
        secondaryCategoryId = secondary?.id.takeIf { scope is LedgerScope.Single },
        categoryType = primary?.type,
    )

    val hasFilters: Boolean
        get() = scope is LedgerScope.Single || keyword.isNotBlank() || primaryCategoryText.isNotBlank() ||
            secondaryCategoryText.isNotBlank() || tagText.isNotBlank() || noteText.isNotBlank() ||
            type != null || primaryCategoryId != null ||
            secondaryCategoryId != null || tagId != null || tagNames.isNotEmpty() || accountId != null ||
            amount.exact != null || amount.minimum != null || amount.maximum != null || dateRange != null
}

data class TransactionTag(
    val id: TagId,
    val name: String,
)

data class SearchTransactionItem(
    val transaction: TransactionListItem,
    val primaryCategoryId: CategoryId,
    val primaryCategoryName: String,
    val tags: List<TransactionTag>,
)

data class SearchResult(
    val items: List<SearchTransactionItem>,
    val summary: TransactionSummary,
)

/** 全账本按分类路径合并，同名一级分类下各账本的子项都可选。 */
fun List<Category>.searchCategories(): List<Category> {
    val parents = filter { it.parentId == null }
    val unique = parents.distinctBy { it.type to it.name }
    val ids = unique.associate { (it.type to it.name) to it.id }
    val parentIds = parents.associate { it.id to ids.getValue(it.type to it.name) }
    val children = mapNotNull { child ->
        val id = parentIds[child.parentId] ?: return@mapNotNull null
        child.copy(parentId = id)
    }
    return unique + children.distinctBy { it.parentId to it.name }
}
