package com.omniflow.core.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountDebtAndRoleTest {

    private fun buildAccount(
        type: AccountType,
        balance: Money,
        creditLimit: Money = Money.Zero,
        availableLimit: Money? = null,
        ownerRole: RoleId = AccountRole.DEFAULT_HUSBAND_ID,
    ) = Account(
        id = "test-acc",
        name = "测试账户",
        type = type,
        iconKey = "wallet",
        balance = balance,
        creditLimit = creditLimit,
        availableLimit = availableLimit,
        ownerRole = ownerRole,
        includeInTotalAssets = true,
    )

    @Test
    fun testBankCreditDebtWithAvailableLimit() {
        // 纯信用银行账户：额度 10,000，可用 6,000 => 待还 4,000
        val acc1 = buildAccount(
            type = AccountType.BANK,
            balance = Money.Zero,
            creditLimit = Money(10_000_00),
            availableLimit = Money(6_000_00),
        )
        assertTrue(acc1.hasCredit)
        assertTrue(acc1.isCreditOnly)
        assertEquals(Money(4_000_00), acc1.debt)

        // 双栖银行账户：储蓄 20,000 + 额度 10,000，可用 6,000 => 余额与待还独立
        val dual = buildAccount(
            type = AccountType.BANK,
            balance = Money(20_000_00),
            creditLimit = Money(10_000_00),
            availableLimit = Money(6_000_00),
        )
        assertTrue(dual.hasCredit)
        assertFalse(dual.isCreditOnly)
        assertEquals(Money(20_000_00), dual.balance)
        assertEquals(Money(4_000_00), dual.debt)

        // 满额可用 => debt = 0
        val acc2 = buildAccount(
            type = AccountType.BANK,
            balance = Money.Zero,
            creditLimit = Money(10_000_00),
            availableLimit = Money(10_000_00),
        )
        assertEquals(Money.Zero, acc2.debt)

        // 溢缴款 => debt = 0
        val acc3 = buildAccount(
            type = AccountType.BANK,
            balance = Money(2_000_00),
            creditLimit = Money(10_000_00),
            availableLimit = Money(12_000_00),
        )
        assertEquals(Money.Zero, acc3.debt)
    }

    @Test
    fun testNonBankIgnoresCreditCapabilityAndHandlesOverdraft() {
        val wallet = buildAccount(
            type = AccountType.E_WALLET,
            balance = Money(5_000_00),
            creditLimit = Money(10_000_00),
            availableLimit = Money(6_000_00),
        )
        assertFalse(wallet.hasCredit)
        assertEquals(Money.Zero, wallet.debt)

        val bankOverdraft = buildAccount(
            type = AccountType.BANK,
            balance = Money(-200_00),
        )
        assertEquals(Money(200_00), bankOverdraft.debt)

        val bankNormal = buildAccount(
            type = AccountType.BANK,
            balance = Money(5_000_00),
        )
        assertFalse(bankNormal.hasCredit)
        assertEquals(Money.Zero, bankNormal.debt)

        val investNormal = buildAccount(
            type = AccountType.INVESTMENT,
            balance = Money(100_000_00),
        )
        assertEquals(Money.Zero, investNormal.debt)

        val cashZero = buildAccount(
            type = AccountType.CASH,
            balance = Money.Zero,
        )
        assertEquals(Money.Zero, cashZero.debt)
    }

    @Test
    fun testAccountRoleNormalizeId() {
        assertEquals(AccountRole.DEFAULT_HUSBAND_ID, AccountRole.normalizeId("HUSBAND"))
        assertEquals(AccountRole.DEFAULT_HUSBAND_ID, AccountRole.normalizeId("  HUSBAND  "))
        assertEquals(AccountRole.DEFAULT_WIFE_ID, AccountRole.normalizeId("WIFE"))
        assertEquals(AccountRole.DEFAULT_FAMILY_ID, AccountRole.normalizeId("FAMILY"))
        assertEquals(AccountRole.DEFAULT_HUSBAND_ID, AccountRole.normalizeId(null))
        assertEquals(AccountRole.DEFAULT_HUSBAND_ID, AccountRole.normalizeId(""))
        assertEquals(AccountRole.DEFAULT_HUSBAND_ID, AccountRole.normalizeId("   "))
        assertEquals("custom_role_1", AccountRole.normalizeId("custom_role_1"))
    }
}
