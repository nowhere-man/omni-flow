package com.omniflow.core.data.repository

import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountAggregator
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountSummary
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.AppPreferenceKey
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.RoleId
import com.omniflow.core.domain.repository.AccountRepository
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

class SqlDelightAccountRepository(
    private val database: OmniFlowDatabase,
    private val now: () -> Instant = { Clock.System.now() },
) : AccountRepository {
    override fun account(id: AccountId): Account? =
        database.accountQueries.accountById(id).executeAsOneOrNull()?.toDomainAccount()

    override suspend fun activeAccounts(): List<Account> =
        database.accountQueries.activeAccounts().executeAsList().map { it.toDomainAccount() }

    override suspend fun create(account: Account) {
        require(account.name.isNotBlank()) { "账户名称不能为空" }
        require(account.iconKey.isNotBlank()) { "请选择账户图标" }
        val normalized = account.normalizeCreditForType()
        val timestamp = now().toEpochMilliseconds()
        database.transaction {
            val nextSortOrder = if (normalized.sortOrder > 0) {
                normalized.sortOrder.toLong()
            } else {
                database.accountQueries.maxSortOrder().executeAsOne() + 1L
            }
            database.accountQueries.insertAccount(
                id = normalized.id,
                name = normalized.name.trim(),
                type = normalized.type.name,
                icon_key = normalized.iconKey,
                note = normalized.note?.trim()?.takeIf(String::isNotEmpty),
                balance_minor = normalized.balance.minor,
                credit_limit_minor = normalized.creditLimit.minor,
                available_limit_minor = normalized.availableLimit?.minor,
                profit_loss_minor = normalized.profitLoss.minor,
                owner_role = AccountRole.normalizeId(normalized.ownerRole),
                include_in_total_assets = if (normalized.includeInTotalAssets) 1L else 0L,
                sort_order = nextSortOrder,
                created_at = timestamp,
                updated_at = timestamp,
            )
        }
    }

    override suspend fun update(account: Account) {
        require(account.name.isNotBlank()) { "账户名称不能为空" }
        require(account.iconKey.isNotBlank()) { "请选择账户图标" }
        val normalized = account.normalizeCreditForType()
        val timestamp = now().toEpochMilliseconds()
        database.transaction {
            val changed = database.accountQueries.updateAccount(
                name = normalized.name.trim(),
                type = normalized.type.name,
                icon_key = normalized.iconKey,
                note = normalized.note?.trim()?.takeIf(String::isNotEmpty),
                balance_minor = normalized.balance.minor,
                credit_limit_minor = normalized.creditLimit.minor,
                available_limit_minor = normalized.availableLimit?.minor,
                profit_loss_minor = normalized.profitLoss.minor,
                owner_role = AccountRole.normalizeId(normalized.ownerRole),
                include_in_total_assets = if (normalized.includeInTotalAssets) 1L else 0L,
                sort_order = normalized.sortOrder.toLong(),
                updated_at = timestamp,
                id = normalized.id,
            ).value
            check(changed == 1L) { "账户不存在或已删除" }
            database.transactionQueries.invalidateChangedLinks(PAYMENT_WINDOW_MS)
        }
    }

    override fun quickUpdateFinance(
        accountId: AccountId,
        balance: Money,
        availableLimit: Money?,
        profitLoss: Money,
    ) {
        val timestamp = now().toEpochMilliseconds()
        val changed = database.accountQueries.quickUpdateAccountFinance(
            balance_minor = balance.minor,
            available_limit_minor = availableLimit?.minor,
            profit_loss_minor = profitLoss.minor,
            updated_at = timestamp,
            id = accountId,
        ).value
        check(changed == 1L) { "账户不存在或已删除" }
    }

    override suspend fun calibrate(accountId: AccountId, balance: Money) {
        val timestamp = now().toEpochMilliseconds()
        val changed = database.accountQueries.setAccountBalance(
            balance_minor = balance.minor,
            updated_at = timestamp,
            id = accountId,
        ).value
        check(changed == 1L) { "账户不存在或已删除" }
    }

    override suspend fun summary(roleId: RoleId?): AccountSummary {
        val accounts = activeAccounts()
        val filtered = if (roleId == null) accounts else accounts.filter { it.ownerRole == roleId }
        return AccountAggregator.calculateSummary(filtered)
    }

    override suspend fun totalCreditLimit(roleId: RoleId?): Money {
        val accounts = activeAccounts()
        val filtered = if (roleId == null) accounts else accounts.filter { it.ownerRole == roleId }
        val sum = filtered.filter { it.hasCredit }
            .sumOf { it.creditLimit.minor }
        return Money(sum)
    }

    override suspend fun reorder(orderedIds: List<AccountId>) {
        if (orderedIds.isEmpty()) return
        val timestamp = now().toEpochMilliseconds()
        database.transaction {
            val allIds = database.accountQueries.activeAccounts().executeAsList().map { it.id }
            val allIdSet = allIds.toSet()
            val validOrdered = orderedIds.distinct().filter { it in allIdSet }
            if (validOrdered.size <= 1) return@transaction
            val targetSet = validOrdered.toSet()
            val queue = ArrayDeque(validOrdered)
            val merged = allIds.map { id -> if (id in targetSet) queue.removeFirst() else id }
            merged.forEachIndexed { index, id ->
                database.accountQueries.updateAccountSortOrder(
                    sort_order = index.toLong(),
                    updated_at = timestamp,
                    id = id,
                )
            }
        }
    }

    override suspend fun delete(accountId: AccountId) {
        database.transaction {
            require(database.transactionQueries.transactionForAccount(accountId).executeAsOneOrNull() == null) {
                "该账户仍有流水，请先迁移流水"
            }
            database.accountQueries.deleteAccountEntries(accountId)
            database.appPreferenceQueries.deleteMatchingPreference(AppPreferenceKey.DefaultAccountId, accountId)
            database.accountQueries.deleteAccount(accountId)
        }
    }
}

private fun Account.normalizeCreditForType(): Account =
    if (type == AccountType.BANK && creditLimit.minor > 0L) {
        copy(availableLimit = availableLimit ?: creditLimit)
    } else {
        copy(creditLimit = Money.Zero, availableLimit = null)
    }

internal fun com.omniflow.core.db.Account.toDomainAccount() =
    Account(
        id = id,
        name = name,
        type = AccountType.valueOf(type),
        iconKey = icon_key,
        note = note,
        balance = Money(balance_minor),
        creditLimit = Money(credit_limit_minor),
        availableLimit = available_limit_minor?.let(::Money),
        profitLoss = Money(profit_loss_minor),
        ownerRole = AccountRole.normalizeId(owner_role),
        includeInTotalAssets = include_in_total_assets != 0L,
        sortOrder = sort_order.toInt(),
    )
