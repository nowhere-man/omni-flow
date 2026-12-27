package com.omniflow.core.data.facade

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.facade.LedgerSummaryStat
import com.omniflow.core.domain.facade.ManagementFacade
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountSummary
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.AppPreferenceKey
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerId
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.Rule
import com.omniflow.core.domain.model.RuleActionType
import com.omniflow.core.domain.model.RuleConditionType
import com.omniflow.core.domain.model.Tag
import com.omniflow.core.domain.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Instant

class SqlDelightManagementFacade(
    private val database: OmniFlowDatabase,
) : ManagementFacade {
    override fun observeLedgers(): Flow<Result<List<Ledger>>> = database.ledgerQueries.activeLedgers()
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows -> runCatching { rows.map { Ledger(it.id, it.name, it.cover_key) } } }

    override fun observeDefaultLedgerId(): Flow<Result<LedgerId?>> = database.appPreferenceQueries
        .preference(AppPreferenceKey.DefaultLedgerId)
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows -> runCatching { rows.singleOrNull() } }

    override fun observeAccounts(): Flow<Result<List<Account>>> = database.accountQueries.activeAccounts()
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows -> runCatching {
            rows.map {
                Account(
                    id = it.id,
                    name = it.name,
                    type = AccountType.valueOf(it.type),
                    iconKey = it.icon_key,
                    cardNumber = it.card_number,
                    note = it.note,
                    balance = Money(it.balance_minor),
                    creditLimit = Money(it.credit_limit_minor),
                    availableLimit = it.available_limit_minor?.let(::Money),
                    profitLoss = Money(it.profit_loss_minor),
                    ownerRole = AccountRole.normalizeId(it.owner_role),
                    includeInTotalAssets = it.include_in_total_assets != 0L,
                    deletedAt = it.deleted_at?.let(Instant::fromEpochMilliseconds),
                )
            }
        } }

    override fun observeAccountRoles(): Flow<Result<List<AccountRole>>> = database.accountRoleQueries.activeRoles()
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

    override fun observeAccountSummary(): Flow<Result<AccountSummary>> = observeAccounts()
        .map { result ->
            result.map { accounts -> AccountAggregator.calculateSummary(accounts) }
        }

    override fun observeCategories(ledgerId: LedgerId): Flow<Result<List<Category>>> = database.categoryQueries
        .activeCategoriesForLedger(ledgerId)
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
                    deletedAt = it.deleted_at?.let(Instant::fromEpochMilliseconds),
                )
            }
        } }

    override fun observeTags(ledgerId: LedgerId): Flow<Result<List<Tag>>> = database.tagQueries
        .activeTagsForLedger(ledgerId)
        .asFlow()
        .mapToList(Dispatchers.Default)
        .map { rows -> runCatching {
            rows.map {
                Tag(
                    id = it.id,
                    ledgerId = it.ledger_id,
                    name = it.name,
                    deletedAt = it.deleted_at?.let(Instant::fromEpochMilliseconds),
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
                    deletedAt = it.deleted_at?.let(Instant::fromEpochMilliseconds),
                )
            }
        } }

    override fun observeEarliestTransactionOccurredAt(): Flow<Instant?> = database.transactionQueries
        .earliestTransactionOccurredAt()
        .asFlow()
        .mapToOneOrNull(Dispatchers.Default)
        .map { it?.min_occurred_at?.let(Instant::fromEpochMilliseconds) }

    override suspend fun ledgerStats(): Result<Map<LedgerId, LedgerSummaryStat>> = runCatching {
        database.transactionQueries.ledgerStatsSummary().executeAsList().associate { row ->
            row.ledger_id to LedgerSummaryStat(
                count = row.tx_count.toInt(),
                expense = Money(row.expense_minor),
                income = Money(row.income_minor),
            )
        }
    }
}
