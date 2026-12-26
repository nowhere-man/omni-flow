package com.omniflow.core.domain.model

import kotlinx.datetime.Instant

enum class AccountRole(val label: String) {
    HUSBAND("丈夫"),
    WIFE("妻子"),
    FAMILY("家庭公用");

    companion object {
        fun fromString(value: String?): AccountRole = when (value?.trim()?.uppercase()) {
            "WIFE", "妻子", "女主人" -> WIFE
            "FAMILY", "家庭", "家庭公用" -> FAMILY
            else -> HUSBAND
        }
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
    val ownerRole: AccountRole,
    val createdAt: Instant,
) {
    val netValue: Money get() = Money(deposit.minor + investment.minor - debt.minor)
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
    val husbandIncome: Money,
    val wifeIncome: Money,
    val notes: String,
    val updatedAt: Instant,
) {
    val totalIncome: Money get() = husbandIncome + wifeIncome
}

data class MonthlyLedgerIncomeReference(
    val period: String,
    val husbandIncome: Money,
    val wifeIncome: Money,
    val familyIncome: Money,
) {
    val totalIncome: Money get() = husbandIncome + wifeIncome + familyIncome
}

data class RoleReconciliationSummary(
    val role: AccountRole,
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
        fun empty(role: AccountRole) = RoleReconciliationSummary(
            role = role,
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
    val husbandSummary: RoleReconciliationSummary,
    val wifeSummary: RoleReconciliationSummary,
    val familySummary: RoleReconciliationSummary = RoleReconciliationSummary.empty(AccountRole.FAMILY),
    val meta: MonthlyReconciliationMeta,
    val derivedExpense: Money,
    val netSavings: Money,
    val savingsRatePercent: Double,
    val accountItems: List<AccountSnapshotItem> = emptyList(),
    val isRecorded: Boolean = false,
) {
    val accountEntries: List<ReconciliationEntry> get() = accountItems.map { it.entry }
    val confirmedAccountCount: Int get() = accountItems.count { !it.isCarriedForward }
    val carriedForwardAccountCount: Int get() = accountItems.count { it.isCarriedForward }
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
    val husbandAnnualIncome: Money = Money.Zero,
    val wifeAnnualIncome: Money = Money.Zero,
    val totalAnnualExpense: Money,
    val totalAnnualSavings: Money,
    val yearStartNetAssets: Money?,
    val yearEndNetAssets: Money,
    val annualNetWorthGrowth: Money,
    val totalCreditLimit: Money,
    val averageSavingsRate: Double,
    val recordedMonthsCount: Int,
)
