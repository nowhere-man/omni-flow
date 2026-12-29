package com.omniflow.core.domain.model

/**
 * 账户按类型分组聚合结果。
 */
data class AccountGroup(
    val type: AccountType,
    val accounts: List<Account>,
    val subtotal: Money,
)

object AccountAggregator {

    /**
     * 将账户按类型分组，并计算每组的余额小计。
     * 没有账户的分组不返回。
     */
    fun groupByType(accounts: List<Account>): List<AccountGroup> {
        return AccountType.entries.mapNotNull { type ->
            val matching = accounts.filter { it.type == type }
            if (matching.isEmpty()) {
                null
            } else {
                val subtotal = matching.fold(Money.Zero) { acc, a -> acc + a.balance }
                AccountGroup(type = type, accounts = matching, subtotal = subtotal)
            }
        }
    }

    /**
     * 计算净资产汇总（资产、负债、净资产）。
     * 仅统计 includeInTotalAssets 为 true 的账户。
     */
    fun calculateSummary(accounts: List<Account>): AccountSummary {
        val included = accounts.filter { it.includeInTotalAssets }
        var assetsMinor = 0L
        var liabilitiesMinor = 0L
        for (account in included) {
            val debtMinor = account.debt.minor
            if (debtMinor > 0) {
                liabilitiesMinor += debtMinor
            }
            if (account.balance.minor > 0) {
                assetsMinor += account.balance.minor
            }
        }
        return AccountSummary(
            assets = Money(assetsMinor),
            liabilities = Money(liabilitiesMinor),
        )
    }

    /**
     * 隐私遮罩：当启用了隐藏金额时，将金额格式化为星号遮罩，否则原样返回 RMB 格式。
     */
    fun formatAmount(amount: Money, masked: Boolean): String {
        return if (masked) "••••••" else amount.asFormattedRmb()
    }

    /**
     * 计算家庭资产全景视图所需的结构化指标（分类构成、成员对比、分类小计、未计入账户）。
     */
    fun buildAssetOverview(
        allAccounts: List<Account>,
        roleId: RoleId?,
        roles: List<AccountRole> = AccountRole.DefaultRoles,
    ): AssetOverview {
        val roleScoped = if (roleId == null) allAccounts else allAccounts.filter { it.ownerRole == roleId }
        val included = roleScoped.filter { it.includeInTotalAssets }
        val excluded = roleScoped.filterNot { it.includeInTotalAssets }
            .sortedByDescending { it.balance.minor }

        val summary = calculateSummary(included)

        val liquidAccounts = included.filter { account ->
            when (account.type) {
                AccountType.E_WALLET, AccountType.CASH -> true
                AccountType.BANK -> !account.isCreditOnly
                AccountType.INVESTMENT -> false
            }
        }.sortedByDescending { it.balance.minor }
        val investmentAccounts = included.filter { it.type == AccountType.INVESTMENT }
            .sortedByDescending { it.balance.minor }
        val creditCards = included.filter { it.hasCredit || it.debt > Money.Zero }
            .sortedWith(compareByDescending<Account> { it.debt.minor }.thenByDescending { it.creditLimit.minor })

        val liquidTotal = Money(liquidAccounts.sumOf { it.balance.minor.coerceAtLeast(0L) })
        val investmentTotal = Money(investmentAccounts.sumOf { it.balance.minor.coerceAtLeast(0L) })
        val investmentProfitLoss = Money(investmentAccounts.sumOf { it.profitLoss.minor })
        val creditCardDebt = Money(creditCards.sumOf { it.debt.minor })
        val totalCreditLimit = Money(creditCards.sumOf { it.creditLimit.minor })
        val totalDebt = summary.liabilities

        val totalVolumeMinor = summary.assets.minor + totalDebt.minor
        val breakdown = buildList {
            val typeOrder = listOf(
                AccountType.BANK to "银行存款",
                AccountType.E_WALLET to "电子钱包",
                AccountType.CASH to "现金",
                AccountType.INVESTMENT to "理财投资",
            )
            for ((type, label) in typeOrder) {
                val sumMinor = included
                    .filter { it.type == type && it.balance.minor > 0 }
                    .sumOf { it.balance.minor }
                if (sumMinor > 0L) {
                    val ratio = if (totalVolumeMinor > 0L) sumMinor.toFloat() / totalVolumeMinor.toFloat() else 0f
                    add(
                        AssetBreakdownItem(
                            key = type.name,
                            label = label,
                            amount = Money(sumMinor),
                            ratio = ratio,
                            isLiability = false,
                        ),
                    )
                }
            }
            if (totalDebt.minor > 0L) {
                val ratio = if (totalVolumeMinor > 0L) totalDebt.minor.toFloat() / totalVolumeMinor.toFloat() else 0f
                add(
                    AssetBreakdownItem(
                        key = "LIABILITY",
                        label = "负债",
                        amount = totalDebt,
                        ratio = ratio,
                        isLiability = true,
                    ),
                )
            }
        }

        // Per-role comparison across all included accounts (regardless of active role filter)
        val allIncluded = allAccounts.filter { it.includeInTotalAssets }
        val effectiveRoles = resolveEffectiveRoles(roles, allIncluded.map { it.ownerRole }.toSet())
        val rawRoleSummaries = effectiveRoles.map { r ->
            val rAccounts = allIncluded.filter { it.ownerRole == r.id }
            val rSummary = calculateSummary(rAccounts)
            r to rSummary
        }
        val positiveNetTotal = rawRoleSummaries.sumOf { (_, s) -> s.netAssets.minor.coerceAtLeast(0L) }
        val roleBreakdowns = rawRoleSummaries.mapNotNull { (r, s) ->
            if (s.assets.minor == 0L && s.liabilities.minor == 0L) {
                null
            } else {
                val share = if (positiveNetTotal > 0L && s.netAssets.minor > 0L) {
                    s.netAssets.minor.toFloat() / positiveNetTotal.toFloat()
                } else 0f
                RoleAssetBreakdown(
                    roleId = r.id,
                    roleName = r.name,
                    assets = s.assets,
                    liabilities = s.liabilities,
                    netAssets = s.netAssets,
                    netShareRatio = share,
                )
            }
        }

        val debtRatio = if (summary.assets.minor > 0L) {
            (summary.liabilities.minor.toFloat() / summary.assets.minor.toFloat()).coerceAtLeast(0f)
        } else 0f

        return AssetOverview(
            summary = summary,
            debtRatio = debtRatio,
            liquidAccounts = liquidAccounts,
            liquidTotal = liquidTotal,
            investmentAccounts = investmentAccounts,
            investmentTotal = investmentTotal,
            investmentProfitLoss = investmentProfitLoss,
            creditCards = creditCards,
            creditCardDebt = creditCardDebt,
            totalCreditLimit = totalCreditLimit,
            excludedAccounts = excluded,
            breakdown = breakdown,
            roleBreakdowns = roleBreakdowns,
        )
    }

    fun resolveEffectiveRoles(
        roles: List<AccountRole>,
        referencedRoleIds: Set<RoleId>,
    ): List<AccountRole> {
        val knownIds = roles.map { it.id }.toSet()
        val extras = referencedRoleIds
            .filter { it !in knownIds }
            .sorted()
            .mapIndexed { idx, id ->
                AccountRole(
                    id = id,
                    name = AccountRole.displayNameFor(id, roles),
                    sortOrder = roles.size + idx,
                )
            }
        return roles + extras
    }
}

data class AssetBreakdownItem(
    val key: String,
    val label: String,
    val amount: Money,
    val ratio: Float,
    val isLiability: Boolean,
)

data class RoleAssetBreakdown(
    val roleId: RoleId,
    val roleName: String,
    val assets: Money,
    val liabilities: Money,
    val netAssets: Money,
    val netShareRatio: Float,
)

data class AssetOverview(
    val summary: AccountSummary,
    val debtRatio: Float,
    val liquidAccounts: List<Account>,
    val liquidTotal: Money,
    val investmentAccounts: List<Account>,
    val investmentTotal: Money,
    val investmentProfitLoss: Money,
    val creditCards: List<Account>,
    val creditCardDebt: Money,
    val totalCreditLimit: Money,
    val excludedAccounts: List<Account>,
    val breakdown: List<AssetBreakdownItem>,
    val roleBreakdowns: List<RoleAssetBreakdown>,
) {
    fun filterAccounts(key: String?): AssetOverview {
        val selected = breakdown.firstOrNull { it.key == key } ?: return this
        val liquid = liquidAccounts.filter { it.type.name == key && it.balance > Money.Zero }
        val investments = investmentAccounts.filter { it.type.name == key && it.balance > Money.Zero }
        val debts = creditCards.filter { selected.isLiability && it.debt > Money.Zero }
        return copy(
            liquidAccounts = liquid,
            liquidTotal = Money(liquid.sumOf { it.balance.minor }),
            investmentAccounts = investments,
            investmentTotal = Money(investments.sumOf { it.balance.minor }),
            investmentProfitLoss = Money(investments.sumOf { it.profitLoss.minor }),
            creditCards = debts,
            creditCardDebt = Money(debts.sumOf { it.debt.minor }),
            totalCreditLimit = Money(debts.sumOf { it.creditLimit.minor }),
            excludedAccounts = emptyList(),
        )
    }

    val hasActiveAccounts: Boolean
        get() = liquidAccounts.isNotEmpty() || investmentAccounts.isNotEmpty() || creditCards.isNotEmpty()
    val availableCreditBuffer: Money
        get() = Money((totalCreditLimit.minor - creditCardDebt.minor).coerceAtLeast(0L))
    val creditUtilization: Float
        get() = if (totalCreditLimit.minor > 0L) {
            (creditCardDebt.minor.toFloat() / totalCreditLimit.minor.toFloat()).coerceIn(0f, 1f)
        } else 0f
}
