package com.omniflow.core.domain.model

import kotlinx.datetime.Instant

enum class TimeGranularity { DAY, WEEK, MONTH }

data class AnalyticsQuery(
    val scope: LedgerScope,
    val range: DateRange,
    val rankingType: TransactionType = TransactionType.EXPENSE,
    val categoryShareType: TransactionType = TransactionType.EXPENSE,
    val tagAnalysisType: TransactionType = TransactionType.EXPENSE,
    val trendGranularity: TimeGranularity = TimeGranularity.DAY,
    val trendRange: DateRange? = null,
)

data class ChartPoint(
    val start: Instant,
    val label: String,
    val expense: Money,
    val income: Money,
)

data class ChartData(
    val range: DateRange,
    val granularity: TimeGranularity,
    val points: List<ChartPoint>,
) {
    fun pointRange(index: Int): DateRange = DateRange(
        startInclusive = maxOf(range.startInclusive, points[index].start),
        endExclusive = minOf(range.endExclusive, points.getOrNull(index + 1)?.start ?: range.endExclusive),
    )
}

data class TransactionRankingItem(
    val transactionId: TransactionId,
    val ledgerId: LedgerId,
    val ledgerName: String,
    val accountId: AccountId,
    val accountName: String,
    val categoryId: CategoryId,
    val categoryName: String,
    val occurredAt: Instant,
    val primaryCategoryName: String,
    val secondaryCategoryName: String?,
    val iconKey: String?,
    val note: String?,
    val type: TransactionType,
    val amount: Money,
    val source: TransactionSource?,
) {
    val categoryDisplayName: String
        get() = secondaryCategoryName?.let { "$primaryCategoryName - $it" } ?: primaryCategoryName
}

data class TagAnalysisItem(
    val tagId: String,
    val tagName: String,
    val amount: Money,
    val transactionCount: Int,
)

data class CategoryShareItem(
    val categoryId: CategoryId,
    val categoryName: String,
    val iconKey: String?,
    val amount: Money,
    val shareRatio: Double = 0.0,
    val primaryCategoryName: String = categoryName,
    val secondaryCategoryName: String? = null,
    val directPrimaryOnly: Boolean = false,
)

data class CategoryBreakdownItem(
    val primaryCategoryId: CategoryId,
    val primaryCategoryName: String,
    val iconKey: String?,
    val amount: Money,
    val secondaryCategories: List<CategoryShareItem>,
    val shareRatio: Double = 0.0,
)

/** 展开二级分类时，直接记在一级分类上的金额仍单独计入。 */
fun List<CategoryBreakdownItem>.categoryShares(includeSecondary: Boolean): List<CategoryShareItem> {
    val total = sumOf { it.amount.minor }
    if (total == 0L) return emptyList()
    return flatMap { primary ->
        val children = if (includeSecondary) primary.secondaryCategories else emptyList()
        val direct = primary.amount.minor - children.sumOf { it.amount.minor }
        buildList {
            if (direct > 0) {
                add(
                    CategoryShareItem(
                        categoryId = primary.primaryCategoryId,
                        categoryName = primary.primaryCategoryName,
                        iconKey = primary.iconKey,
                        amount = Money(direct),
                        shareRatio = direct.toDouble() / total,
                        primaryCategoryName = primary.primaryCategoryName,
                        secondaryCategoryName = null,
                        directPrimaryOnly = includeSecondary,
                    ),
                )
            }
            children.forEach { child ->
                add(
                    child.copy(
                        categoryName = "${primary.primaryCategoryName} - ${child.categoryName}",
                        iconKey = child.iconKey ?: primary.iconKey,
                        shareRatio = child.amount.minor.toDouble() / total,
                        primaryCategoryName = primary.primaryCategoryName,
                        secondaryCategoryName = child.categoryName,
                        directPrimaryOnly = false,
                    ),
                )
            }
        }
    }.sortedByDescending { it.amount }
}

data class CategoryDiffItem(
    val categoryId: CategoryId,
    val categoryName: String,
    val iconKey: String?,
    val currentAmount: Money,
    val previousAmount: Money,
) {
    val diffAmount: Money get() = currentAmount - previousAmount
    val isIncrease: Boolean get() = currentAmount > previousAmount
    val isDecrease: Boolean get() = currentAmount < previousAmount
    val absoluteDiffAmount: Money get() = if (diffAmount.minor >= 0L) diffAmount else Money(-diffAmount.minor)
}

data class FinancialHealthSummary(
    val income: Money,
    val expense: Money,
    val daysCount: Int,
) {
    val netSavings: Money get() = income - expense
    val savingsRatePercentage: Double?
        get() = if (income.minor > 0L) {
            (netSavings.minor.toDouble() / income.minor.toDouble()) * 100.0
        } else {
            null
        }
    val dailyAverageExpense: Money
        get() = if (daysCount > 0) Money(expense.minor / daysCount) else Money.Zero
}

enum class InsightType {
    ANOMALY_INCREASE,
    SAVINGS_ACHIEVEMENT,
    LARGE_EXPENSE_ALERT,
    CONCENTRATED_CATEGORY,
    DEFICIT_WARNING,
    BALANCED_DEFAULT,
}

data class FinancialInsight(
    val type: InsightType,
    val title: String,
    val message: String,
    val highlightCategory: String? = null,
    val highlightAmount: Money? = null,
    val categoryId: CategoryId? = null,
    val transactionId: TransactionId? = null,
)

data class StatementMonth(
    val month: Int,
    val expense: Money,
    val income: Money,
) {
    val netIncome: Money get() = income - expense
}

data class StatementTable(
    val year: Int,
    val months: List<StatementMonth>,
    val total: TransactionSummary,
) {
    fun monthDetail(scope: LedgerScope, month: Int, type: TransactionType?): TransactionDetailQuery =
        TransactionDetailQuery(scope, DateRange.ofMonth(year, month), type)
}

data class AnalyticsDashboardState(
    val query: AnalyticsQuery,
    val summary: TransactionSummary,
    val previousSummary: TransactionSummary,
    val trend: ChartData,
    val ranking: List<TransactionRankingItem>,
    val categoryBreakdowns: List<CategoryBreakdownItem>,
    val tagAnalysis: List<TagAnalysisItem>,
    val yearStatement: StatementTable,
    val healthSummary: FinancialHealthSummary = FinancialHealthSummary(
        income = summary.incomeTotal,
        expense = summary.expenseTotal,
        daysCount = query.range.daysCount(),
    ),
    val categoryDiffs: List<CategoryDiffItem> = emptyList(),
    val insight: FinancialInsight = FinancialInsight(
        type = InsightType.BALANCED_DEFAULT,
        title = "收支节奏平稳",
        message = "收支节奏平稳。",
    ),
)
