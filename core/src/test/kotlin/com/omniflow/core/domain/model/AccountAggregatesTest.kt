package com.omniflow.core.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AccountAggregatesTest {

    @Test
    fun creditDebtRequiresValidLimits() {
        val limit = Money(500)
        assertEquals(null, Account.creditDebtOrNull(limit, Money(501)))
        assertEquals(null, Account.creditDebtOrNull(limit, null))
        assertEquals(null, Account.creditDebtOrNull(Money.Zero, Money.Zero))
        assertEquals(Money.Zero, Account.creditDebtOrNull(limit, limit))
        assertEquals(Money(300), Account.creditDebtOrNull(limit, Money(200)))
    }

    @Test
    fun breakdownSelectionFiltersOnlyMatchingAmountsAndPreservesOverview() {
        val dual = createTestAccount("dual", "测试甲", AccountType.BANK, Money(600), Money(500), Money(125))
        val cash = createTestAccount("cash", "测试乙", AccountType.CASH, Money(75))
        val excluded = cash.copy(id = "excluded", includeInTotalAssets = false)
        val original = AccountAggregator.buildAssetOverview(listOf(dual, cash, excluded), null)
        val bank = original.filterAccounts(AccountType.BANK.name)
        assertEquals(listOf(dual), bank.liquidAccounts)
        assertEquals(Money(600), bank.liquidTotal)
        assertTrue(bank.creditCards.isEmpty() && bank.excludedAccounts.isEmpty())
        val liability = original.filterAccounts(original.breakdown.single { it.isLiability }.key)
        assertEquals(listOf(dual), liability.creditCards)
        assertEquals(Money(375), liability.creditCardDebt)
        assertTrue(liability.liquidAccounts.isEmpty())
        assertEquals(original.summary, liability.summary)
        assertEquals(original.breakdown, bank.breakdown)
        assertEquals(original, original.filterAccounts(null))
    }

    private fun createTestAccount(
        id: String,
        name: String,
        type: AccountType,
        balance: Money,
        creditLimit: Money = Money.Zero,
        availableLimit: Money? = null,
        included: Boolean = true,
    ) = Account(
        id = id,
        name = name,
        type = type,
        iconKey = "wallet",
        balance = balance,
        creditLimit = creditLimit,
        availableLimit = availableLimit,
        includeInTotalAssets = included,
    )

    @Test
    fun groupByType_correctlyGroupsAndCalculatesSubtotals() {
        val accounts = listOf(
            createTestAccount("1", "零钱", AccountType.CASH, Money(10000)),
            createTestAccount("2", "钱包", AccountType.CASH, Money(5000)),
            createTestAccount("3", "工行账户", AccountType.BANK, Money(500000)),
            createTestAccount("4", "招行账户", AccountType.BANK, Money(200000), Money(500000), Money(300000)),
        )

        val groups = AccountAggregator.groupByType(accounts)

        assertEquals(2, groups.size)

        val cashGroup = groups.first { it.type == AccountType.CASH }
        assertEquals(2, cashGroup.accounts.size)
        assertEquals(Money(15000), cashGroup.subtotal)

        val bankGroup = groups.first { it.type == AccountType.BANK }
        assertEquals(2, bankGroup.accounts.size)
        assertEquals(Money(700000), bankGroup.subtotal)
    }

    @Test
    fun groupByType_emptyAccountsReturnsEmptyList() {
        assertTrue(AccountAggregator.groupByType(emptyList()).isEmpty())
    }

    @Test
    fun calculateSummary_computesAssetsLiabilitiesAndNetAssetsWithDualBankAccount() {
        val accounts = listOf(
            // 双栖银行账户：同时拥有 10,000 储蓄与 3,500 信用欠款
            createTestAccount(
                id = "1",
                name = "招商银行",
                type = AccountType.BANK,
                balance = Money(1_000_000),
                creditLimit = Money(5_000_000),
                availableLimit = Money(4_650_000),
            ),
            createTestAccount("2", "支付宝", AccountType.E_WALLET, Money(200_000)),
            createTestAccount("3", "私房钱", AccountType.CASH, Money(50_000), included = false),
        )

        val summary = AccountAggregator.calculateSummary(accounts)

        assertEquals(Money(1_200_000), summary.assets)
        assertEquals(Money(350_000), summary.liabilities)
        assertEquals(Money(850_000), summary.netAssets)

        val overview = AccountAggregator.buildAssetOverview(accounts, roleId = null)
        assertEquals(2, overview.liquidAccounts.size)
        assertEquals(1, overview.creditCards.size)
        assertEquals(Money(350_000), overview.creditCardDebt)
        assertEquals(Money(5_000_000), overview.totalCreditLimit)
    }

    @Test
    fun formatAmount_masksWhenEnabled() {
        val money = Money(12345)
        assertEquals("••••••", AccountAggregator.formatAmount(money, masked = true))
        assertEquals("¥123.45", AccountAggregator.formatAmount(money, masked = false))
    }
}
