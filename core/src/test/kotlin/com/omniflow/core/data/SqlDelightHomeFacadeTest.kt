package com.omniflow.core.data

import com.omniflow.core.data.facade.SqlDelightHomeFacade
import com.omniflow.core.data.local.createJvmDatabase
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.HomeQuery
import com.omniflow.core.domain.model.LedgerScope
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionDetailQuery
import com.omniflow.core.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class SqlDelightHomeFacadeTest {
    @Test
    fun calendarDayCarriesBothIncomeAndExpenseTotals() = runBlocking {
        val database = createJvmDatabase()
        seed(database)
        val facade = SqlDelightHomeFacade(database)
        val month = DateRange(
            startInclusive = Instant.fromEpochMilliseconds(1_000),
            endExclusive = Instant.fromEpochMilliseconds(4_000),
        )

        val state = facade.observeHome(
            HomeQuery(
                scope = LedgerScope.All,
                month = month,
            ),
        ).first().getOrThrow()

        assertEquals(Money(500), state.summary.expenseTotal)
        assertEquals(Money(800), state.summary.incomeTotal)
        assertEquals(2, state.groups.single().items.size)
        // 日历格子现在同时展示当天收入和支出，不再按筛选只留一个方向
        assertEquals(Money(500), state.calendar.single().expenseTotal)
        assertEquals(Money(800), state.calendar.single().incomeTotal)
    }

    @Test
    fun dateDetailUsesItsOwnRange() = runBlocking {
        val database = createJvmDatabase()
        seed(database)
        val facade = SqlDelightHomeFacade(database)

        val state = facade.observeTransactionDetails(
            TransactionDetailQuery(
                scope = LedgerScope.Single("ledger"),
                date = DateRange(
                    startInclusive = Instant.fromEpochMilliseconds(1_000),
                    endExclusive = Instant.fromEpochMilliseconds(2_000),
                ),
            ),
        ).first().getOrThrow()

        assertEquals(1, state.items.size)
        assertEquals(Money(500), state.summary.expenseTotal)
        assertEquals(Money.Zero, state.summary.incomeTotal)
    }

    @Test
    fun rangeDetailFiltersItemsAndSummaryByTransactionType() = runBlocking {
        val database = createJvmDatabase()
        seed(database)
        val facade = SqlDelightHomeFacade(database)

        val state = facade.observeTransactionDetails(
            TransactionDetailQuery(
                scope = LedgerScope.All,
                date = DateRange(
                    startInclusive = Instant.fromEpochMilliseconds(1_000),
                    endExclusive = Instant.fromEpochMilliseconds(4_000),
                ),
                type = TransactionType.INCOME,
            ),
        ).first().getOrThrow()

        assertEquals(listOf(TransactionType.INCOME), state.items.map { it.type })
        assertEquals(Money.Zero, state.summary.expenseTotal)
        assertEquals(Money(800), state.summary.incomeTotal)
    }

    @Test
    fun excludedTransactionsDoNotChangeDayGroupTotals() = runBlocking {
        val database = createJvmDatabase()
        seed(database)
        database.transactionQueries.insertTransaction(
            "excluded", "ledger", "account", "expense", 300, "EXPENSE", 1_600,
            "不计入统计", 1, null, null, 1, 1,
        )

        val state = SqlDelightHomeFacade(database).observeHome(
            HomeQuery(
                scope = LedgerScope.All,
                month = DateRange(Instant.fromEpochMilliseconds(1_000), Instant.fromEpochMilliseconds(4_000)),
            ),
        ).first().getOrThrow()

        assertEquals(Money(500), state.groups.single().expenseTotal)
        assertEquals(
            setOf("expense-transaction", "income-transaction", "excluded"),
            state.groups.single().items.map { it.id }.toSet(),
        )
        assertEquals(1, state.calendar.size)
    }

    @Test
    fun rangeDetailFiltersByCategoryPathAcrossLedgersAndDirectPrimary() = runBlocking {
        val database = createJvmDatabase()
        seed(database)
        database.ledgerQueries.insertLedger("ledger-2", "账本二", null, 1, 1)
        database.categoryQueries.insertCategory("expense-2", "ledger-2", null, "餐饮", "utensils", "EXPENSE", 1, 1)
        database.categoryQueries.insertCategory("expense-sub", "ledger", "expense", "外卖", null, "EXPENSE", 2, 1)
        database.transactionQueries.insertTransaction(
            "tx-l2", "ledger-2", "account", "expense-2", 700, "EXPENSE", 1_500, null, 0, null, null, 1, 1,
        )
        database.transactionQueries.insertTransaction(
            "tx-sub", "ledger", "account", "expense-sub", 400, "EXPENSE", 1_800, null, 0, null, null, 1, 1,
        )
        val range = DateRange(Instant.fromEpochMilliseconds(1_000), Instant.fromEpochMilliseconds(4_000))
        val facade = SqlDelightHomeFacade(database)

        val allFood = facade.observeTransactionDetails(
            TransactionDetailQuery(LedgerScope.All, range, TransactionType.EXPENSE, primaryCategoryName = "餐饮"),
        ).first().getOrThrow()
        assertEquals(Money(1_600), allFood.summary.expenseTotal)
        assertEquals(setOf("expense-transaction", "tx-l2", "tx-sub"), allFood.items.map { it.id }.toSet())

        val directOnly = facade.observeTransactionDetails(
            TransactionDetailQuery(
                LedgerScope.All, range, TransactionType.EXPENSE,
                primaryCategoryName = "餐饮", directPrimaryOnly = true,
            ),
        ).first().getOrThrow()
        assertEquals(Money(1_200), directOnly.summary.expenseTotal)
        assertEquals(setOf("expense-transaction", "tx-l2"), directOnly.items.map { it.id }.toSet())

        val subOnly = facade.observeTransactionDetails(
            TransactionDetailQuery(
                LedgerScope.All, range, TransactionType.EXPENSE,
                primaryCategoryName = "餐饮", secondaryCategoryName = "外卖",
            ),
        ).first().getOrThrow()
        assertEquals(Money(400), subOnly.summary.expenseTotal)
        assertEquals(listOf("tx-sub"), subOnly.items.map { it.id })
    }

    private fun seed(database: com.omniflow.core.db.OmniFlowDatabase) {
        database.ledgerQueries.insertLedger("ledger", "账本", null, 1, 1)
        database.accountQueries.insertAccount(
            id = "account",
            name = "现金",
            type = "CASH",
            icon_key = "banknote",
            note = null,
            balance_minor = 0,
            credit_limit_minor = 0,
            available_limit_minor = null,
            profit_loss_minor = 0,
            owner_role = "HUSBAND",
            include_in_total_assets = 1,
            sort_order = 0,
            created_at = 1,
            updated_at = 1,
        )
        database.categoryQueries.insertCategory("expense", "ledger", null, "餐饮", "utensils", "EXPENSE", 1, 1)
        database.categoryQueries.insertCategory("income", "ledger", null, "工资", "banknote", "INCOME", 1, 1)
        database.transactionQueries.insertTransaction(
            id = "expense-transaction",
            ledger_id = "ledger",
            account_id = "account",
            category_id = "expense",
            amount_minor = 500,
            type = "EXPENSE",
            occurred_at = 1_500,
            note = "午餐",
            is_excluded = 0,
            external_source = null,
            external_id = null,
            created_at = 1,
            updated_at = 1,
        )
        database.transactionQueries.insertTransaction(
            id = "income-transaction",
            ledger_id = "ledger",
            account_id = "account",
            category_id = "income",
            amount_minor = 800,
            type = "INCOME",
            occurred_at = 2_500,
            note = "工资",
            is_excluded = 0,
            external_source = null,
            external_id = null,
            created_at = 1,
            updated_at = 1,
        )
    }
}
