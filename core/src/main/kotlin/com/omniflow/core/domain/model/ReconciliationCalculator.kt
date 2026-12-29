package com.omniflow.core.domain.model

import kotlinx.datetime.Instant
import kotlin.math.max

class ReconciliationHistory internal constructor(
    val roles: List<AccountRole>,
    private val snapshots: Map<String, PeriodReconciliationSnapshot>,
    private val roleId: RoleId?,
    private val now: () -> Instant,
) {
    val recordedPeriods = snapshots.values.filter { it.isRecorded }.map { it.period }.sortedDescending()

    fun period(key: String) = snapshots[key] ?: ReconciliationCalculator.emptySnapshot(key, now, roles)

    fun auditAccounts(period: String, accounts: List<Account>, current: Boolean): List<Account> {
        val entries = snapshots.values.lastOrNull { it.isRecorded && it.period <= period }
            ?.allAccountItems.orEmpty().associate { it.accountId to it.entry }
        return accounts.mapNotNull { live ->
            val entry = entries[live.id]
            val account = if (current || entry == null) live else entry.restoreAccount(live)
            account.takeIf {
                (it.includeInTotalAssets || (!current && entry != null)) &&
                    (roleId == null || it.ownerRole == roleId)
            }
        }
    }

    fun annualReport(year: Int) = ReconciliationCalculator.buildAnnualReport(year, roleId, snapshots, now, roles)

    fun latest() = snapshots.values.lastOrNull(ReconciliationCalculator::isRecordedSnapshot)
}

internal object ReconciliationCalculator {

    fun computeChronologicalSnapshots(
        allEntries: List<ReconciliationEntry>,
        allMetas: Map<String, MonthlyReconciliationMeta>,
        roleId: RoleId?,
        now: () -> Instant,
        roles: List<AccountRole> = AccountRole.DefaultRoles,
    ): Map<String, PeriodReconciliationSnapshot> {
        val entriesByPeriod: Map<String, List<ReconciliationEntry>> = allEntries.groupBy { it.period }
        val allPeriodsSorted: List<String> = (entriesByPeriod.keys + allMetas.keys).toSet().toList().sorted()

        var previousNetAssets: Money? = null
        val latestEntryByAccount = mutableMapOf<AccountId, ReconciliationEntry>()
        val previousPeriodNetByAccount = mutableMapOf<AccountId, Money>()
        val periodSnapshots = mutableMapOf<String, PeriodReconciliationSnapshot>()

        for (p in allPeriodsSorted) {
            val rawEntries = entriesByPeriod[p] ?: emptyList()
            val directEntriesByAccount: Map<AccountId, ReconciliationEntry> = rawEntries.associateBy { it.accountId }

            val meta = allMetas[p] ?: MonthlyReconciliationMeta(
                period = p,
                roleIncomes = emptyMap(),
                notes = "",
                updatedAt = now(),
            )

            val hasDirectEntries = directEntriesByAccount.isNotEmpty()
            val hasIncome = meta.totalIncome.minor > 0L
            val isRecorded = hasDirectEntries || hasIncome

            if (!isRecorded) {
                periodSnapshots[p] = emptySnapshot(p, now, roles).copy(meta = meta)
                continue
            }

            val effectiveAccountIds = latestEntryByAccount.keys + directEntriesByAccount.keys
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

            latestEntryByAccount.putAll(directEntriesByAccount)

            val referencedRoleIds = buildSet {
                allAccountItems.forEach { add(it.entry.ownerRole) }
                meta.roleIncomes.keys.forEach { add(it) }
                if (roleId != null) add(roleId)
            }
            val effectiveRoles = AccountAggregator.resolveEffectiveRoles(roles, referencedRoleIds)
            val roleSummaries = effectiveRoles.map { r ->
                aggregateRole(r, allAccountItems, meta.incomeFor(r.id))
            }

            val scoped = if (roleId != null) {
                val target = roleSummaries.firstOrNull { it.roleId == roleId }
                    ?: RoleReconciliationSummary.empty(roleId, AccountRole.displayNameFor(roleId, effectiveRoles))
                SnapshotScopeMetrics(
                    deposit = target.depositAssets,
                    investment = target.investmentValue,
                    assets = target.totalAssets,
                    liabilities = target.totalLiabilities,
                    netAssets = target.netAssets,
                    creditLimit = target.creditLimit,
                    income = target.income,
                    items = allAccountItems.filter { it.entry.ownerRole == roleId },
                )
            } else {
                val dep = roleSummaries.sumOf { it.depositAssets.minor }
                val inv = roleSummaries.sumOf { it.investmentValue.minor }
                val liab = roleSummaries.sumOf { it.totalLiabilities.minor }
                val limit = roleSummaries.sumOf { it.creditLimit.minor }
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

            val prevNet = previousNetAssets
            val netSavings = if (prevNet != null) {
                scoped.netAssets - prevNet
            } else {
                scoped.income
            }
            previousNetAssets = scoped.netAssets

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
                roleSummaries = roleSummaries,
                meta = meta,
                derivedExpense = derivedExpense,
                netSavings = netSavings,
                savingsRatePercent = savingsRate,
                accountItems = scoped.items,
                allAccountItems = allAccountItems,
                isRecorded = true,
            )
        }

        return periodSnapshots
    }

    fun buildAnnualReport(
        year: Int,
        roleId: RoleId?,
        periodSnapshots: Map<String, PeriodReconciliationSnapshot>,
        now: () -> Instant,
        roles: List<AccountRole> = AccountRole.DefaultRoles,
    ): ReconciliationAnnualReport {
        val yearPrefix = "$year-"
        val monthlySnapshots = (1..12).map { monthNum ->
            val monthStr = monthNum.toString().padStart(2, '0')
            val periodKey = "$yearPrefix$monthStr"
            periodSnapshots[periodKey] ?: emptySnapshot(periodKey, now, roles)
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
        val roleAnnualIncomes = buildMap {
            val allRoleIds = recordedSnapshots.flatMap { snap -> snap.roleSummaries.map { it.roleId } }.distinct()
            for (rId in allRoleIds) {
                val sum = recordedSnapshots.sumOf { it.summaryFor(rId)?.income?.minor ?: 0L }
                if (sum != 0L) put(rId, Money(sum))
            }
        }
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

        val prevYearPrefix = "${year - 1}-"
        val prevYearRecorded = (1..12).mapNotNull { monthNum ->
            val key = "$prevYearPrefix${monthNum.toString().padStart(2, '0')}"
            periodSnapshots[key]?.takeIf(::isRecordedSnapshot)
        }
        val previousYearIncome = prevYearRecorded
            .takeIf { it.isNotEmpty() }
            ?.let { list -> Money(list.sumOf { it.effectiveIncome.minor }) }
        val previousYearExpense = prevYearRecorded
            .takeIf { it.isNotEmpty() }
            ?.let { list -> Money(list.sumOf { it.derivedExpense.minor }) }

        return ReconciliationAnnualReport(
            year = year,
            monthlySnapshots = monthlySnapshots,
            netWorthPoints = netWorthPoints,
            totalAnnualIncome = totalAnnualIncome,
            roleAnnualIncomes = roleAnnualIncomes,
            totalAnnualExpense = totalAnnualExpense,
            totalAnnualSavings = totalAnnualSavings,
            yearStartNetAssets = yearStartNetAssets,
            yearEndNetAssets = yearEndNetAssets,
            annualNetWorthGrowth = annualNetWorthGrowth,
            totalCreditLimit = totalCreditLimit,
            averageSavingsRate = averageSavingsRate,
            recordedMonthsCount = recordedSnapshots.size,
            previousYearIncome = previousYearIncome,
            previousYearExpense = previousYearExpense,
        )
    }

    fun isRecordedSnapshot(s: PeriodReconciliationSnapshot): Boolean =
        s.isRecorded || s.accountItems.isNotEmpty() || s.meta.totalIncome.minor > 0L

    fun emptySnapshot(
        period: String,
        now: () -> Instant,
        roles: List<AccountRole> = AccountRole.DefaultRoles,
    ): PeriodReconciliationSnapshot =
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
            roleSummaries = roles.map { RoleReconciliationSummary.empty(it.id, it.name) },
            meta = MonthlyReconciliationMeta(
                period = period,
                roleIncomes = emptyMap(),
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
            if (e.ownerRole != role.id) continue
            deposit += e.deposit.minor
            invest += e.investment.minor
            liab += e.debt.minor
            pl += e.profitLoss.minor
            limit += e.creditLimit.minor
        }

        val totalAssets = deposit + invest
        return RoleReconciliationSummary(
            roleId = role.id,
            roleName = role.name,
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
