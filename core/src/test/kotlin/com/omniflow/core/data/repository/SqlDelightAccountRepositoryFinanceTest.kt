package com.omniflow.core.data.repository

import com.omniflow.core.data.local.createJvmDatabase
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.RoleId
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class SqlDelightAccountRepositoryFinanceTest {

    private fun createRepository(): SqlDelightAccountRepository {
        val db = createJvmDatabase()
        val initialRepo = SqlDelightInitialDataRepository(db) { Instant.fromEpochMilliseconds(1_000) }
        runBlocking { initialRepo.seedIfNeeded() }
        return SqlDelightAccountRepository(db) { Instant.fromEpochMilliseconds(1_000) }
    }

    private suspend fun createTestAccount(
        repo: SqlDelightAccountRepository,
        name: String,
        type: AccountType,
        balance: Money,
        creditLimit: Money = Money.Zero,
        availableLimit: Money? = null,
        ownerRole: RoleId = AccountRole.DEFAULT_HUSBAND_ID,
        id: String = "acc-" + name.hashCode(),
    ): Account {
        val acc = Account(
            id = id,
            name = name,
            type = type,
            iconKey = "card",
            note = null,
            balance = balance,
            creditLimit = creditLimit,
            availableLimit = availableLimit,
            profitLoss = Money.Zero,
            ownerRole = ownerRole,
            includeInTotalAssets = true,
        )
        repo.create(acc)
        return acc
    }

    @Test
    fun testQuickUpdateFinanceUpdatesAllFields() = runBlocking {
        val repo = createRepository()
        val account = repo.activeAccounts().first()

        val newBalance = Money(123_456_00)
        val newAvailable = Money(88_000_00)
        val newProfitLoss = Money(15_000_00)

        repo.quickUpdateFinance(
            accountId = account.id,
            balance = newBalance,
            availableLimit = newAvailable,
            profitLoss = newProfitLoss,
        )

        val updated = repo.activeAccounts().first { it.id == account.id }
        assertEquals(newBalance, updated.balance)
        assertEquals(newAvailable, updated.availableLimit)
        assertEquals(newProfitLoss, updated.profitLoss)
    }

    @Test
    fun testSummaryAndTotalCreditLimitByRoleWithDualBankAccounts() = runBlocking {
        val db = createJvmDatabase()
        val repo = SqlDelightAccountRepository(db) { Instant.fromEpochMilliseconds(1_000) }

        // 丈夫：1 个双栖银行账户（存款 50k + 授信 100k / 可用 70k => 欠款 30k）
        createTestAccount(
            repo = repo,
            name = "丈夫招商银行",
            type = AccountType.BANK,
            balance = Money(50_000_00),
            creditLimit = Money(100_000_00),
            availableLimit = Money(70_000_00),
            ownerRole = AccountRole.DEFAULT_HUSBAND_ID,
        )
        // 妻子：纯信用 + 纯储蓄两个银行账户
        createTestAccount(
            repo = repo,
            name = "妻子建行",
            type = AccountType.BANK,
            balance = Money.Zero,
            creditLimit = Money(80_000_00),
            availableLimit = Money(60_000_00),
            ownerRole = AccountRole.DEFAULT_WIFE_ID,
        )
        createTestAccount(
            repo = repo,
            name = "妻子工行",
            type = AccountType.BANK,
            balance = Money(120_000_00),
            ownerRole = AccountRole.DEFAULT_WIFE_ID,
        )
        // 家庭：储蓄账户
        createTestAccount(
            repo = repo,
            name = "家庭公共账户",
            type = AccountType.BANK,
            balance = Money(200_000_00),
            ownerRole = AccountRole.DEFAULT_FAMILY_ID,
        )

        val hSummary = repo.summary(AccountRole.DEFAULT_HUSBAND_ID)
        assertEquals(Money(50_000_00), hSummary.assets)
        assertEquals(Money(30_000_00), hSummary.liabilities)
        assertEquals(Money(20_000_00), hSummary.netAssets)
        assertEquals(Money(100_000_00), repo.totalCreditLimit(AccountRole.DEFAULT_HUSBAND_ID))

        val wSummary = repo.summary(AccountRole.DEFAULT_WIFE_ID)
        assertEquals(Money(120_000_00), wSummary.assets)
        assertEquals(Money(20_000_00), wSummary.liabilities)
        assertEquals(Money(100_000_00), wSummary.netAssets)
        assertEquals(Money(80_000_00), repo.totalCreditLimit(AccountRole.DEFAULT_WIFE_ID))

        val fSummary = repo.summary(AccountRole.DEFAULT_FAMILY_ID)
        assertEquals(Money(200_000_00), fSummary.assets)
        assertEquals(Money.Zero, fSummary.liabilities)
        assertEquals(Money(200_000_00), fSummary.netAssets)
        assertEquals(Money.Zero, repo.totalCreditLimit(AccountRole.DEFAULT_FAMILY_ID))

        val totalSummary = repo.summary(null)
        assertEquals(Money(370_000_00), totalSummary.assets)
        assertEquals(Money(50_000_00), totalSummary.liabilities)
        assertEquals(Money(320_000_00), totalSummary.netAssets)
        assertEquals(Money(180_000_00), repo.totalCreditLimit(null))
    }

    @Test
    fun testReorderSubsetPreservesOtherRolesAndPersistsSortOrder() = runBlocking {
        val db = createJvmDatabase()
        val repo = SqlDelightAccountRepository(db) { Instant.fromEpochMilliseconds(1_000) }

        createTestAccount(repo, "丈夫1", AccountType.BANK, Money.Zero, ownerRole = AccountRole.DEFAULT_HUSBAND_ID, id = "h1")
        createTestAccount(repo, "妻子1", AccountType.BANK, Money.Zero, ownerRole = AccountRole.DEFAULT_WIFE_ID, id = "w1")
        createTestAccount(repo, "丈夫2", AccountType.E_WALLET, Money.Zero, ownerRole = AccountRole.DEFAULT_HUSBAND_ID, id = "h2")
        createTestAccount(repo, "妻子2", AccountType.BANK, Money.Zero, ownerRole = AccountRole.DEFAULT_WIFE_ID, id = "w2")
        createTestAccount(repo, "丈夫3", AccountType.CASH, Money.Zero, ownerRole = AccountRole.DEFAULT_HUSBAND_ID, id = "h3")

        assertEquals(listOf("h1", "w1", "h2", "w2", "h3"), repo.activeAccounts().map { it.id })

        // 仅在丈夫角色内把 h3 拖到最前，妻子角色顺序不受干扰
        repo.reorder(listOf("h3", "h1", "h2"))

        val after = repo.activeAccounts()
        assertEquals(listOf("h3", "h1", "h2"), after.filter { it.ownerRole == AccountRole.DEFAULT_HUSBAND_ID }.map { it.id })
        assertEquals(listOf("w1", "w2"), after.filter { it.ownerRole == AccountRole.DEFAULT_WIFE_ID }.map { it.id })
    }
}
