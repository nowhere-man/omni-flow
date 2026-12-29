package com.omniflow.core.domain.model

import kotlinx.datetime.Instant

typealias LedgerId = String
typealias AccountId = String
typealias RoleId = String
typealias CategoryId = String
typealias TagId = String
typealias TransactionId = String

enum class TransactionType { EXPENSE, INCOME }

enum class AccountType { BANK, E_WALLET, INVESTMENT, CASH }

enum class TransactionSource { MANUAL, ALIPAY, WECHAT, JD, MEITUAN, CCB, BOC, CMB }

sealed interface LedgerScope {
    data object All : LedgerScope
    data class Single(val ledgerId: LedgerId) : LedgerScope
}

data class Ledger(
    val id: LedgerId,
    val name: String,
    val coverKey: String?,
)

data class Account(
    val id: AccountId,
    val name: String,
    val type: AccountType,
    val iconKey: String,
    val note: String? = null,
    val balance: Money,
    val creditLimit: Money = Money.Zero,
    val availableLimit: Money? = null,
    val profitLoss: Money = Money.Zero,
    val ownerRole: RoleId = AccountRole.DEFAULT_HUSBAND_ID,
    val includeInTotalAssets: Boolean,
    val sortOrder: Int = 0,
) {
    companion object {
        fun creditDebtOrNull(limit: Money?, available: Money?): Money? {
            if (limit == null || limit <= Money.Zero || available == null || available > limit) return null
            return (limit - available).takeIf { it >= Money.Zero }
        }
    }

    /** 仅银行账户支持可选开启信用卡授信额度。 */
    val hasCredit: Boolean
        get() = type == AccountType.BANK && creditLimit.minor > 0L

    /** 仅含信用卡、无储蓄存款余额的银行账户。 */
    val isCreditOnly: Boolean
        get() = hasCredit && balance.minor <= 0L

    val debt: Money
        get() = when {
            hasCredit && availableLimit != null -> Money((creditLimit.minor - availableLimit.minor).coerceAtLeast(0L))
            balance.minor < 0L -> Money(-balance.minor)
            else -> Money.Zero
        }
}

data class Category(
    val id: CategoryId,
    val ledgerId: LedgerId,
    val parentId: CategoryId?,
    val name: String,
    val iconKey: String?,
    val type: TransactionType,
)

data class Tag(
    val id: TagId,
    val ledgerId: LedgerId,
    val name: String,
)

data class Transaction(
    val id: TransactionId,
    val ledgerId: LedgerId,
    val accountId: AccountId,
    val categoryId: CategoryId,
    val amount: Money,
    val type: TransactionType,
    val occurredAt: Instant,
    val note: String?,
    val isExcluded: Boolean,
    val source: TransactionSource?,
    val externalId: String?,
    val tagIds: Set<TagId> = emptySet(),
    val importInfo: TransactionImport? = null,
)

data class AccountSummary(
    val assets: Money,
    val liabilities: Money,
) {
    val netAssets: Money get() = assets - liabilities
}
