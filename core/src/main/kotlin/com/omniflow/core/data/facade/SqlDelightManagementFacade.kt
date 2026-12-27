package com.omniflow.core.data.facade

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.omniflow.core.data.local.databaseResult
import com.omniflow.core.data.local.toListItem
import com.omniflow.core.data.repository.toDomainAccount
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.facade.ManagementFacade
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AppPreferenceKey
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerId
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.Rule
import com.omniflow.core.domain.model.RuleActionType
import com.omniflow.core.domain.model.RuleConditionType
import com.omniflow.core.domain.model.Tag
import com.omniflow.core.domain.model.TransactionActivity
import com.omniflow.core.domain.model.TransactionSummary
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.groupByDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.datetime.Instant

class SqlDelightManagementFacade(
    private val database: OmniFlowDatabase,
) : ManagementFacade {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun <T> Flow<T>.shared() =
        shareIn(scope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), replay = 1)

    override fun observeAccountActivity(id: String, limit: Int) = with(database.transactionQueries) {
        totalsForAccount(id).asFlow().map { query ->
            databaseResult {
                val totals = query.executeAsOne()
                TransactionActivity(
                    totals.tx_count.toInt(), TransactionSummary(Money(totals.expense), Money(totals.income)),
                    rowsForAccount(id, limit.toLong()).executeAsList().map { it.toListItem() },
                )
            }
        }
    }

    override suspend fun categoryActivity(id: String, limit: Int) = databaseResult {
        with(database.transactionQueries) {
            val totals = totalsForCategory(id).executeAsOne()
            TransactionActivity(
                totals.tx_count.toInt(), TransactionSummary(Money(totals.expense), Money(totals.income)),
                rowsForCategory(id, limit.toLong()).executeAsList().map { it.toListItem() },
            )
        }
    }

    override suspend fun ledgerGroups(id: LedgerId) = databaseResult {
        database.transactionQueries.rowsForLedger(id, Long.MIN_VALUE, Long.MAX_VALUE)
            .executeAsList().map { it.toListItem() }.groupByDay()
    }

    override fun observeLedgers(): Flow<Result<List<Ledger>>> = ledgers

    private val ledgers = database.ledgerQueries.activeLedgers()
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows -> runCatching { rows.map { Ledger(it.id, it.name, it.cover_key) } } }
        .shared()

    override fun observeDefaultLedgerId(): Flow<Result<LedgerId?>> = database.appPreferenceQueries
        .preference(AppPreferenceKey.DefaultLedgerId)
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows -> runCatching { rows.singleOrNull() } }

    override fun observeAccounts(): Flow<Result<List<Account>>> = accounts

    private val accounts = database.accountQueries.activeAccounts()
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows -> runCatching {
            rows.map { it.toDomainAccount() }
        } }
        .shared()

    override fun observeAccountRoles(): Flow<Result<List<AccountRole>>> = accountRoles

    private val accountRoles = database.accountRoleQueries.activeRoles()
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows ->
            runCatching {
                if (rows.isEmpty()) {
                    AccountRole.DefaultRoles
                } else {
                    rows.map { AccountRole(id = it.id, name = it.name, sortOrder = it.sort_order.toInt()) }
                }
            }
        }
        .shared()

    override fun observeCategories(ledgerId: LedgerId?): Flow<Result<List<Category>>> = with(database.categoryQueries) {
        if (ledgerId == null) categoriesForSearch() else activeCategoriesForLedger(ledgerId)
    }
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows -> runCatching {
            rows.map {
                Category(
                    id = it.id,
                    ledgerId = it.ledger_id,
                    parentId = it.parent_id,
                    name = it.name,
                    iconKey = it.icon_key,
                    type = TransactionType.valueOf(it.type),
                )
            }
        } }

    override fun observeTags(ledgerId: LedgerId?): Flow<Result<List<Tag>>> = with(database.tagQueries) {
        if (ledgerId == null) tagsForSearch() else activeTagsForLedger(ledgerId)
    }
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows -> runCatching {
            rows.map {
                Tag(
                    id = it.id,
                    ledgerId = it.ledger_id,
                    name = it.name,
                )
            }
        } }

    override fun observeRules(ledgerId: LedgerId): Flow<Result<List<Rule>>> = database.ruleQueries
        .activeRulesForLedger(ledgerId)
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows -> runCatching {
            rows.map {
                Rule(
                    id = it.id,
                    ledgerId = it.ledger_id,
                    name = it.name,
                    conditionType = RuleConditionType.valueOf(it.condition_type),
                    conditionValue = it.condition_value,
                    actionType = RuleActionType.valueOf(it.action_type),
                    actionValue = it.action_value,
                    priority = it.priority.toInt(),
                )
            }
        } }

    override fun observeEarliestTransactionOccurredAt(): Flow<Instant?> = database.transactionQueries
        .earliestTransactionOccurredAt()
        .asFlow()
        .mapToOneOrNull(Dispatchers.Default)
        .map { it?.min_occurred_at?.let(Instant::fromEpochMilliseconds) }
}
