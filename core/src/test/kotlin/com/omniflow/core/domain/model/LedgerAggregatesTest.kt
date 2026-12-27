package com.omniflow.core.domain.model

import kotlinx.datetime.Clock
import kotlin.test.Test
import kotlin.test.assertEquals

class LedgerAggregatesTest {

    private fun createTx(
        id: String,
        amount: Money,
        type: TransactionType,
        isExcluded: Boolean = false,
    ) = TransactionListItem(
        id = id,
        ledgerId = "ledger-1",
        accountId = "acc-1",
        categoryId = "cat-1",
        ledgerName = "test",
        accountName = "test",
        categoryName = "test",
        primaryCategoryName = "test",
        categoryIconKey = null,
        amount = amount,
        type = type,
        occurredAt = Clock.System.now(),
        note = null,
        isExcluded = isExcluded,
        source = null,
    )

    @Test
    fun calculateOverview_aggregatesIncomeExpenseAndExcludesExcluded() {
        val txs = listOf(
            createTx("1", Money(3500), TransactionType.EXPENSE), // 35.00
            createTx("2", Money(1500), TransactionType.EXPENSE), // 15.00
            createTx("3", Money(10000), TransactionType.INCOME), // 100.00
            createTx("5", Money(2000), TransactionType.EXPENSE, isExcluded = true), // 排除的交易
        )

        val overview = LedgerAggregator.calculateOverview(txs.groupByDay())

        assertEquals(3, overview.transactionCount)
        assertEquals(Money(10000), overview.totalIncome)
        assertEquals(Money(5000), overview.totalExpense)
        assertEquals(Money(5000), overview.netBalance) // 100.00 - 50.00 = 50.00
    }

    @Test
    fun calculateOverview_emptyTransactionsReturnsZeros() {
        val overview = LedgerAggregator.calculateOverview(emptyList())
        assertEquals(0, overview.transactionCount)
        assertEquals(Money.Zero, overview.totalIncome)
        assertEquals(Money.Zero, overview.totalExpense)
        assertEquals(Money.Zero, overview.netBalance)
    }
}
