package com.omniflow.core.domain.model

/**
 * 账本周期收支概览聚合结果。
 */
data class LedgerOverview(
    val transactionCount: Int,
    val totalIncome: Money,
    val totalExpense: Money,
) {
    val netBalance: Money get() = totalIncome - totalExpense
}

object LedgerAggregator {

    /**
     * 计算账本的交易笔数与周期收支汇总。
     * 规则：跳过标记为不计收支的交易。
     */
    fun calculateOverview(groups: List<DayTransactionGroup>) = LedgerOverview(
        transactionCount = groups.sumOf { group -> group.items.count { !it.isExcluded } },
        totalIncome = Money(groups.sumOf { it.incomeTotal.minor }),
        totalExpense = Money(groups.sumOf { it.expenseTotal.minor }),
    )
}
