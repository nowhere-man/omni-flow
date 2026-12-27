package com.omniflow.core.data.facade

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.facade.BudgetFacade
import com.omniflow.core.domain.model.Budget
import com.omniflow.core.domain.model.BudgetId
import com.omniflow.core.domain.model.BudgetProgress
import com.omniflow.core.domain.model.CategoryId
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.LedgerId
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.util.UuidGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

class SqlDelightBudgetFacade(
    private val database: OmniFlowDatabase,
    private val ids: UuidGenerator = UuidGenerator(),
    private val now: () -> Instant = { Clock.System.now() },
) : BudgetFacade {
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override fun observeProgress(ledgerId: LedgerId, month: DateRange): Flow<List<BudgetProgress>> =
        database.budgetQueries.budgetsForLedger(ledgerId).asFlow().mapToList(Dispatchers.IO)
            .flatMapLatest { budgets ->
                if (budgets.isEmpty()) return@flatMapLatest flowOf(emptyList())
                database.budgetQueries.budgetSpending(
                    ledgerId, month.startInclusive.toEpochMilliseconds(), month.endExclusive.toEpochMilliseconds(),
                ).asFlow().mapToList(Dispatchers.IO).map { totals ->
                    val spent = totals.associate { it.primary_id to it.spent }
                    val overall = spent.values.sum()
                    budgets.map { row ->
                        BudgetProgress(
                            budget = Budget(row.id, row.ledger_id, row.category_id, Money(row.amount_minor)),
                            name = row.name ?: "总预算",
                            iconKey = row.icon_key,
                            spent = Money(if (row.category_id == null) overall else spent[row.category_id] ?: 0L),
                        )
                    }
                }
            }

    override suspend fun save(
        id: BudgetId?,
        ledgerId: LedgerId,
        categoryId: CategoryId?,
        amount: Money,
    ): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            require(amount.minor > 0) { "预算金额需要大于 0" }
            val timestamp = now().toEpochMilliseconds()
            database.transaction {
                require(database.ledgerQueries.activeLedgerId(ledgerId).executeAsOneOrNull() != null) {
                    "账本不存在或已删除"
                }
                if (categoryId != null) {
                    require(
                        database.categoryQueries.activePrimaryCategoryTypeForLedger(categoryId, ledgerId)
                            .executeAsOneOrNull() != null,
                    ) {
                        "分类不存在、已删除或不属于当前账本"
                    }
                }
                // 同一个范围（总预算或某个一级分类）只保留一条，重复新建当成改额度
                val target = id ?: database.budgetQueries.budgetIdForCategory(ledgerId, categoryId).executeAsOneOrNull()
                if (target == null) {
                    database.budgetQueries.insertBudget(
                        id = ids.next(),
                        ledger_id = ledgerId,
                        category_id = categoryId,
                        amount_minor = amount.minor,
                        created_at = timestamp,
                        updated_at = timestamp,
                    )
                } else {
                    database.budgetQueries.updateBudget(
                        amount_minor = amount.minor,
                        updated_at = timestamp,
                        id = target,
                    )
                }
            }
            Unit
        }
    }

    override suspend fun delete(id: BudgetId): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            database.budgetQueries.deleteBudget(id)
            Unit
        }
    }
}
