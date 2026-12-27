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
        val timestamp = now().toEpochMilliseconds()
        database.transaction {
            database.accountQueries.insertAccount(
                id = account.id,
                name = account.name.trim(),
                type = account.type.name,
                icon_key = account.iconKey,
                card_number = account.cardNumber?.trim()?.takeIf(String::isNotEmpty),
                note = account.note?.trim()?.takeIf(String::isNotEmpty),
                balance_minor = account.balance.minor,
                credit_limit_minor = account.creditLimit.minor,
                available_limit_minor = account.availableLimit?.minor,
                profit_loss_minor = account.profitLoss.minor,
                owner_role = AccountRole.normalizeId(account.ownerRole),
                include_in_total_assets = if (account.includeInTotalAssets) 1L else 0L,
                sort_order = account.sortOrder.toLong(),
                created_at = timestamp,
                updated_at = timestamp,
            )
        }
    }

    override suspend fun update(account: Account) {
        require(account.name.isNotBlank()) { "账户名称不能为空" }
        require(account.iconKey.isNotBlank()) { "请选择账户图标" }
        val timestamp = now().toEpochMilliseconds()
        val changed = database.accountQueries.updateAccount(
            name = account.name.trim(),
            type = account.type.name,
            icon_key = account.iconKey,
            card_number = account.cardNumber?.trim()?.takeIf(String::isNotEmpty),
            note = account.note?.trim()?.takeIf(String::isNotEmpty),
            balance_minor = account.balance.minor,
            credit_limit_minor = account.creditLimit.minor,
            available_limit_minor = account.availableLimit?.minor,
            profit_loss_minor = account.profitLoss.minor,
            owner_role = AccountRole.normalizeId(account.ownerRole),
            include_in_total_assets = if (account.includeInTotalAssets) 1L else 0L,
            sort_order = account.sortOrder.toLong(),
            updated_at = timestamp,
            id = account.id,
        ).value
        check(changed == 1L) { "账户不存在或已删除" }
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
        val sum = filtered.filter { it.type == AccountType.CREDIT_CARD }
            .sumOf { it.creditLimit.minor }
        return Money(sum)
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

internal fun com.omniflow.core.db.Account.toDomainAccount() =
    Account(
        id = id,
        name = name,
        type = AccountType.valueOf(type),
        iconKey = icon_key,
        cardNumber = card_number,
        note = note,
        balance = Money(balance_minor),
        creditLimit = Money(credit_limit_minor),
        availableLimit = available_limit_minor?.let(::Money),
        profitLoss = Money(profit_loss_minor),
        ownerRole = AccountRole.normalizeId(owner_role),
        includeInTotalAssets = include_in_total_assets != 0L,
        sortOrder = sort_order.toInt(),
    )
