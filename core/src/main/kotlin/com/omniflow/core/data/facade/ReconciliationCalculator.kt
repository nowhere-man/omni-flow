package com.omniflow.core.data.facade

import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountSnapshotItem
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.MonthlyReconciliationMeta
import com.omniflow.core.domain.model.NetWorthPoint
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot
import com.omniflow.core.domain.model.ReconciliationAnnualReport
import com.omniflow.core.domain.model.ReconciliationEntry
import com.omniflow.core.domain.model.RoleReconciliationSummary
import kotlinx.datetime.Instant
import kotlin.math.max

internal object ReconciliationCalculator {

    fun computeChronologicalSnapshots(
        allEntries: List<ReconciliationEntry>,
        allMetas: Map<String, MonthlyReconciliationMeta>,
        role: AccountRole?,
        now: () -> Instant,
        activeAccountIds: Set<AccountId>? = null,
    ): Map<String, PeriodReconciliationSnapshot> {
        val entriesByPeriod: Map<String, List<ReconciliationEntry>> = allEntries.groupBy { it.period }
        val allPeriodsSorted: List<String> = (entriesByPeriod.keys + allMetas.keys).toSet().toList().sorted()

        var previousNetAssets: Money? = null
        val latestEntryByAccount = mutableMapOf<AccountId, ReconciliationEntry>()
        val previousPeriodNetByAccount = mutableMapOf<AccountId, Money>()
        val periodSnapshots = mutableMapOf<String, PeriodReconciliationSnapshot>()

        for (p in allPeriodsSorted) {
            val rawEntries = entriesByPeriod[p] ?: emptyList()
            // Deduplicate per account within each period, keeping the latest by date
            val directEntriesByAccount: Map<AccountId, ReconciliationEntry> = rawEntries
                .groupBy { it.accountId }
                .mapValues { (_, list) -> list.maxBy { it.date } }

            val meta = allMetas[p] ?: MonthlyReconciliationMeta(
                period = p,
                husbandIncome = Money.Zero,
                wifeIncome = Money.Zero,
                notes = "",
                updatedAt = now(),
            )

            val hasDirectEntries = directEntriesByAccount.isNotEmpty()
            val hasIncome = meta.husbandIncome.minor > 0L || meta.wifeIncome.minor > 0L
            val isRecorded = hasDirectEntries || hasIncome

            if (!isRecorded) {
                // Notes-only period: keep as unrecorded so it never zeroes out year-end net worth or corrupts delta
                periodSnapshots[p] = emptySnapshot(p, now).copy(meta = meta)
                continue
            }

            // Build effective account items with carry-forward for active accounts not updated this period
            val carriedKeys = if (activeAccountIds != null) {
                latestEntryByAccount.keys.filterTo(mutableSetOf()) { it in activeAccountIds }
            } else {
                latestEntryByAccount.keys
            }
            val effectiveAccountIds = (carriedKeys + directEntriesByAccount.keys)
            val allAccountItems = effectiveAccountIds.mapNotNull { accountId ->
                val direct = directEntriesByAccount[accountId]
                val carried = latestEntryByAccount[accountId]
                val entry = direct ?: carried ?: return@mapNotNull null
                val isCarriedForward = direct == null
                val prevNet = previousPeriodNetByAccount[accountId]
                val delta = prevNet?.let { entry.netValue - it }
                AccountSnapshotItem(
                    entry = entry,
                    isCarriedForward = isCarriedForward,
                    previousNetValue = prevNet,
                    deltaFromPrevious = delta,
                )
            }

            // Advance carry-forward state with direct entries
            latestEntryByAccount.putAll(directEntriesByAccount)

            val husbandSummary = aggregateRole(AccountRole.HUSBAND, allAccountItems, meta.husbandIncome)
            val wifeSummary = aggregateRole(AccountRole.WIFE, allAccountItems, meta.wifeIncome)
            val familySummary = aggregateRole(AccountRole.FAMILY, allAccountItems, Money.Zero)

            val scoped = when (role) {
                AccountRole.HUSBAND -> SnapshotScopeMetrics(
                    deposit = husbandSummary.depositAssets,
                    investment = husbandSummary.investmentValue,
                    assets = husbandSummary.totalAssets,
                    liabilities = husbandSummary.totalLiabilities,
                    netAssets = husbandSummary.netAssets,
                    creditLimit = husbandSummary.creditLimit,
                    income = husbandSummary.income,
                    items = allAccountItems.filter { it.entry.ownerRole == AccountRole.HUSBAND },
                )
                AccountRole.WIFE -> SnapshotScopeMetrics(
                    deposit = wifeSummary.depositAssets,
                    investment = wifeSummary.investmentValue,
                    assets = wifeSummary.totalAssets,
                    liabilities = wifeSummary.totalLiabilities,
                    netAssets = wifeSummary.netAssets,
                    creditLimit = wifeSummary.creditLimit,
                    income = wifeSummary.income,
                    items = allAccountItems.filter { it.entry.ownerRole == AccountRole.WIFE },
                )
                AccountRole.FAMILY -> SnapshotScopeMetrics(
                    deposit = familySummary.depositAssets,
                    investment = familySummary.investmentValue,
                    assets = familySummary.totalAssets,
                    liabilities = familySummary.totalLiabilities,
                    netAssets = familySummary.netAssets,
                    creditLimit = familySummary.creditLimit,
                    income = Money.Zero,
                    items = allAccountItems.filter { it.entry.ownerRole == AccountRole.FAMILY },
                )
                null -> {
                    val dep = husbandSummary.depositAssets.minor + wifeSummary.depositAssets.minor + familySummary.depositAssets.minor
                    val inv = husbandSummary.investmentValue.minor + wifeSummary.investmentValue.minor + familySummary.investmentValue.minor
                    val liab = husbandSummary.totalLiabilities.minor + wifeSummary.totalLiabilities.minor + familySummary.totalLiabilities.minor
                    val limit = husbandSummary.creditLimit.minor + wifeSummary.creditLimit.minor + familySummary.creditLimit.minor
                    SnapshotScopeMetrics(
                        deposit = Money(dep),
                        investment = Money(inv),
                        assets = Money(dep + inv),
                        liabilities = Money(liab),
                        netAssets = Money((dep + inv) - liab),
                        creditLimit = Money(limit),
                        income = meta.totalIncome,
                        items = allAccountItems,
                    )
                }
            }

            val prevNet = previousNetAssets
            val netSavings = if (prevNet != null) {
                scoped.netAssets - prevNet
            } else {
                scoped.income
            }
            previousNetAssets = scoped.netAssets

            // Update per-account previous net map for next recorded period
            allAccountItems.forEach { item ->
                previousPeriodNetByAccount[item.accountId] = item.netValue
            }

            val derivedExpense = if (scoped.income.minor > 0L || netSavings.minor > 0L) {
                Money(max(0L, scoped.income.minor - netSavings.minor))
            } else {
                Money.Zero
            }

            val savingsRate = if (scoped.income.minor > 0L) {
                (netSavings.minor.toDouble() / scoped.income.minor.toDouble()) * 100.0
            } else 0.0

            periodSnapshots[p] = PeriodReconciliationSnapshot(
                period = p,
                depositAssets = scoped.deposit,
                investmentValue = scoped.investment,
                totalAssets = scoped.assets,
                totalLiabilities = scoped.liabilities,
                netAssets = scoped.netAssets,
                previousNetAssets = prevNet,
                effectiveIncome = scoped.income,
                totalCreditLimit = scoped.creditLimit,
                husbandSummary = husbandSummary,
                wifeSummary = wifeSummary,
                familySummary = familySummary,
                meta = meta,
                derivedExpense = derivedExpense,
                netSavings = netSavings,
                savingsRatePercent = savingsRate,
                accountItems = scoped.items,
                isRecorded = true,
            )
        }

        return periodSnapshots
    }

    fun buildAnnualReport(
        year: Int,
        role: AccountRole?,
        periodSnapshots: Map<String, PeriodReconciliationSnapshot>,
        now: () -> Instant,
    ): ReconciliationAnnualReport {
        val yearPrefix = "$year-"
        val monthlySnapshots = (1..12).map { monthNum ->
            val monthStr = monthNum.toString().padStart(2, '0')
            val periodKey = "$yearPrefix$monthStr"
            periodSnapshots[periodKey] ?: emptySnapshot(periodKey, now)
        }

        val netWorthPoints = mutableListOf<NetWorthPoint>()
        val prevYearEndKey = "${year - 1}-12"
        val prevYearEnd = periodSnapshots[prevYearEndKey]?.takeIf(::isRecordedSnapshot)
        if (prevYearEnd != null) {
            netWorthPoints.add(
                NetWorthPoint(
                    period = prevYearEndKey,
                    label = "${(year - 1) % 100}-12",
                    totalAssets = prevYearEnd.totalAssets,
                    totalLiabilities = prevYearEnd.totalLiabilities,
                    netAssets = prevYearEnd.netAssets,
                    isRecorded = true,
                ),
            )
        }

        for (s in monthlySnapshots) {
            val shortLabel = s.period.removePrefix("$year-") + "月"
            netWorthPoints.add(
                NetWorthPoint(
                    period = s.period,
                    label = shortLabel,
                    totalAssets = s.totalAssets,
                    totalLiabilities = s.totalLiabilities,
                    netAssets = s.netAssets,
                    isRecorded = isRecordedSnapshot(s),
                ),
            )
        }

        val recordedSnapshots = monthlySnapshots.filter(::isRecordedSnapshot)
        val totalAnnualIncome = Money(recordedSnapshots.sumOf { it.effectiveIncome.minor })
        val husbandAnnualIncome = Money(recordedSnapshots.sumOf { it.husbandSummary.income.minor })
        val wifeAnnualIncome = Money(recordedSnapshots.sumOf { it.wifeSummary.income.minor })
        val totalAnnualExpense = Money(recordedSnapshots.sumOf { it.derivedExpense.minor })
        val totalAnnualSavings = Money(recordedSnapshots.sumOf { it.netSavings.minor })

        val latestRecordedSnapshot = recordedSnapshots.lastOrNull() ?: monthlySnapshots.last()
        val yearEndNetAssets = latestRecordedSnapshot.netAssets
        val totalCreditLimit = latestRecordedSnapshot.totalCreditLimit

        val yearStartNetAssets = prevYearEnd?.netAssets ?: recordedSnapshots.firstOrNull()?.netAssets
        val annualNetWorthGrowth = if (yearStartNetAssets != null && recordedSnapshots.isNotEmpty()) {
            yearEndNetAssets - yearStartNetAssets
        } else {
            totalAnnualSavings
        }

        val averageSavingsRate = if (totalAnnualIncome.minor > 0L) {
            (totalAnnualSavings.minor.toDouble() / totalAnnualIncome.minor.toDouble()) * 100.0
        } else 0.0

        return ReconciliationAnnualReport(
            year = year,
            monthlySnapshots = monthlySnapshots,
            netWorthPoints = netWorthPoints,
            totalAnnualIncome = totalAnnualIncome,
            husbandAnnualIncome = husbandAnnualIncome,
            wifeAnnualIncome = wifeAnnualIncome,
            totalAnnualExpense = totalAnnualExpense,
            totalAnnualSavings = totalAnnualSavings,
            yearStartNetAssets = yearStartNetAssets,
            yearEndNetAssets = yearEndNetAssets,
            annualNetWorthGrowth = annualNetWorthGrowth,
            totalCreditLimit = totalCreditLimit,
            averageSavingsRate = averageSavingsRate,
            recordedMonthsCount = recordedSnapshots.size,
        )
    }

    fun isRecordedSnapshot(s: PeriodReconciliationSnapshot): Boolean =
        s.isRecorded || s.accountItems.isNotEmpty() || s.meta.husbandIncome.minor > 0L || s.meta.wifeIncome.minor > 0L

    fun emptySnapshot(period: String, now: () -> Instant): PeriodReconciliationSnapshot =
        PeriodReconciliationSnapshot(
            period = period,
            depositAssets = Money.Zero,
            investmentValue = Money.Zero,
            totalAssets = Money.Zero,
            totalLiabilities = Money.Zero,
            netAssets = Money.Zero,
            previousNetAssets = null,
            effectiveIncome = Money.Zero,
            totalCreditLimit = Money.Zero,
            husbandSummary = RoleReconciliationSummary.empty(AccountRole.HUSBAND),
            wifeSummary = RoleReconciliationSummary.empty(AccountRole.WIFE),
            familySummary = RoleReconciliationSummary.empty(AccountRole.FAMILY),
            meta = MonthlyReconciliationMeta(
                period = period,
                husbandIncome = Money.Zero,
                wifeIncome = Money.Zero,
                notes = "",
                updatedAt = now(),
            ),
            derivedExpense = Money.Zero,
            netSavings = Money.Zero,
            savingsRatePercent = 0.0,
            accountItems = emptyList(),
            isRecorded = false,
        )

    private fun aggregateRole(
        role: AccountRole,
        items: List<AccountSnapshotItem>,
        income: Money,
    ): RoleReconciliationSummary {
        var deposit = 0L
        var invest = 0L
        var liab = 0L
        var pl = 0L
        var limit = 0L

        for (item in items) {
            val e = item.entry
            if (e.ownerRole != role) continue
            deposit += e.deposit.minor
            invest += e.investment.minor
            liab += e.debt.minor
            pl += e.profitLoss.minor
            limit += e.creditLimit.minor
        }

        val totalAssets = deposit + invest
        return RoleReconciliationSummary(
            role = role,
            depositAssets = Money(deposit),
            investmentValue = Money(invest),
            totalAssets = Money(totalAssets),
            totalLiabilities = Money(liab),
            netAssets = Money(totalAssets - liab),
            income = income,
            profitLoss = Money(pl),
            creditLimit = Money(limit),
        )
    }

    private data class SnapshotScopeMetrics(
        val deposit: Money,
        val investment: Money,
        val assets: Money,
        val liabilities: Money,
        val netAssets: Money,
        val creditLimit: Money,
        val income: Money,
        val items: List<AccountSnapshotItem>,
    )
}
