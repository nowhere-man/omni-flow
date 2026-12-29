package com.omniflow.core.domain.model

import kotlinx.datetime.Instant

/**
 * 动态账户归属角色（可自由增删改名称；默认预置 丈夫/妻子/家庭公用）。
 */
data class AccountRole(
    val id: RoleId,
    val name: String,
    val sortOrder: Int = 0,
) {
    companion object {
        const val DEFAULT_HUSBAND_ID: RoleId = "HUSBAND"
        const val DEFAULT_WIFE_ID: RoleId = "WIFE"
        const val DEFAULT_FAMILY_ID: RoleId = "FAMILY"

        val DefaultRoles: List<AccountRole> = listOf(
            AccountRole(DEFAULT_HUSBAND_ID, "丈夫", 0),
            AccountRole(DEFAULT_WIFE_ID, "妻子", 1),
            AccountRole(DEFAULT_FAMILY_ID, "家庭公用", 2),
        )

        fun normalizeId(value: String?): RoleId =
            value?.trim()?.takeIf(String::isNotEmpty) ?: DEFAULT_HUSBAND_ID

        fun displayNameFor(roleId: RoleId, roles: List<AccountRole>): String =
            roles.firstOrNull { it.id == roleId }?.name
                ?: DefaultRoles.firstOrNull { it.id == roleId }?.name
                ?: roleId
    }
}

data class ReconciliationEntry(
    val id: String,
    val accountId: AccountId,
    val period: String, // "YYYY-MM"
    val date: Instant,
    val creditLimit: Money,
    val availableLimit: Money?,
    val debt: Money,
    val deposit: Money,
    val investment: Money,
    val profitLoss: Money,
    val ownerRole: RoleId,
    val createdAt: Instant,
) {
    val netValue: Money get() = Money(deposit.minor + investment.minor - debt.minor)

    val restoredBalance: Money get() = if (creditLimit > Money.Zero) deposit else netValue

    fun restoreAccount(account: Account): Account = account.copy(
        type = when {
            investment > Money.Zero -> AccountType.INVESTMENT
            creditLimit > Money.Zero || (deposit > Money.Zero && account.type == AccountType.INVESTMENT) -> AccountType.BANK
            else -> account.type
        },
        balance = restoredBalance,
        creditLimit = creditLimit,
        availableLimit = availableLimit,
        profitLoss = profitLoss,
        ownerRole = ownerRole,
    )
}

data class AccountSnapshotItem(
    val entry: ReconciliationEntry,
    val isCarriedForward: Boolean,
    val previousNetValue: Money?,
    val deltaFromPrevious: Money?,
) {
    val accountId: AccountId get() = entry.accountId
    val netValue: Money get() = entry.netValue
}

data class MonthlyReconciliationMeta(
    val period: String, // "YYYY-MM"
    val roleIncomes: Map<RoleId, Money> = emptyMap(),
    val notes: String,
    val updatedAt: Instant,
) {
    val totalIncome: Money get() = Money(roleIncomes.values.sumOf { it.minor })
    fun incomeFor(roleId: RoleId): Money = roleIncomes[roleId] ?: Money.Zero
}

data class MonthlyLedgerIncomeReference(
    val period: String,
    val roleIncomes: Map<RoleId, Money> = emptyMap(),
) {
    val totalIncome: Money get() = Money(roleIncomes.values.sumOf { it.minor })
    fun incomeFor(roleId: RoleId): Money = roleIncomes[roleId] ?: Money.Zero
}

data class RoleReconciliationSummary(
    val roleId: RoleId,
    val roleName: String,
    val depositAssets: Money,
    val investmentValue: Money,
    val totalAssets: Money,
    val totalLiabilities: Money,
    val netAssets: Money,
    val income: Money,
    val profitLoss: Money,
    val creditLimit: Money,
) {
    companion object {
        fun empty(roleId: RoleId, roleName: String = roleId) = RoleReconciliationSummary(
            roleId = roleId,
            roleName = roleName,
            depositAssets = Money.Zero,
            investmentValue = Money.Zero,
            totalAssets = Money.Zero,
            totalLiabilities = Money.Zero,
            netAssets = Money.Zero,
            income = Money.Zero,
            profitLoss = Money.Zero,
            creditLimit = Money.Zero,
        )
    }
}

data class PeriodReconciliationSnapshot(
    val period: String,
    val depositAssets: Money,
    val investmentValue: Money,
    val totalAssets: Money,
    val totalLiabilities: Money,
    val netAssets: Money,
    val previousNetAssets: Money?,
    val effectiveIncome: Money,
    val totalCreditLimit: Money,
    val roleSummaries: List<RoleReconciliationSummary> = emptyList(),
    val meta: MonthlyReconciliationMeta,
    val derivedExpense: Money,
    val netSavings: Money,
    val savingsRatePercent: Double,
    val accountItems: List<AccountSnapshotItem> = emptyList(),
    val isRecorded: Boolean = false,
    internal val allAccountItems: List<AccountSnapshotItem> = accountItems,
) {
    val accountEntries: List<ReconciliationEntry> get() = accountItems.map { it.entry }
    val confirmedAccountCount: Int get() = accountItems.count { !it.isCarriedForward }
    val carriedForwardAccountCount: Int get() = accountItems.count { it.isCarriedForward }
    val totalProfitLoss: Money get() = Money(accountItems.sumOf { it.entry.profitLoss.minor })
    fun summaryFor(roleId: RoleId): RoleReconciliationSummary? = roleSummaries.firstOrNull { it.roleId == roleId }
}

data class NetWorthPoint(
    val period: String, // "2025-01"
    val label: String,  // "25-01" or "01月"
    val totalAssets: Money,
    val totalLiabilities: Money,
    val netAssets: Money,
    val isRecorded: Boolean = true,
)

data class ReconciliationAnnualReport(
    val year: Int,
    val monthlySnapshots: List<PeriodReconciliationSnapshot>,
    val netWorthPoints: List<NetWorthPoint>,
    val totalAnnualIncome: Money,
    val roleAnnualIncomes: Map<RoleId, Money> = emptyMap(),
    val totalAnnualExpense: Money,
    val totalAnnualSavings: Money,
    val yearStartNetAssets: Money?,
    val yearEndNetAssets: Money,
    val annualNetWorthGrowth: Money,
    val totalCreditLimit: Money,
    val averageSavingsRate: Double,
    val recordedMonthsCount: Int,
    val previousYearIncome: Money? = null,
    val previousYearExpense: Money? = null,
) {
    val averageMonthlyIncome: Money
        get() = if (recordedMonthsCount > 0) Money(totalAnnualIncome.minor / recordedMonthsCount) else Money.Zero

    val averageMonthlyExpense: Money
        get() = if (recordedMonthsCount > 0) Money(totalAnnualExpense.minor / recordedMonthsCount) else Money.Zero

    val averageMonthlySavings: Money
        get() = if (recordedMonthsCount > 0) Money(totalAnnualSavings.minor / recordedMonthsCount) else Money.Zero

    val annualIncomeGrowthPercent: Double?
        get() = previousYearIncome?.takeIf { it.minor > 0L }?.let { prev ->
            ((totalAnnualIncome.minor - prev.minor).toDouble() / prev.minor.toDouble()) * 100.0
        }

    val annualExpenseGrowthPercent: Double?
        get() = previousYearExpense?.takeIf { it.minor > 0L }?.let { prev ->
            ((totalAnnualExpense.minor - prev.minor).toDouble() / prev.minor.toDouble()) * 100.0
        }

    val annualGrowthRatePercent: Double?
        get() = yearStartNetAssets?.takeIf { it.minor > 0L }?.let { start ->
            (annualNetWorthGrowth.minor.toDouble() / start.minor.toDouble()) * 100.0
        }
}
