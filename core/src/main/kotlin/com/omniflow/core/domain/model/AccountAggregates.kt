package com.omniflow.core.domain.model

/**
 * 账户按类型分组聚合结果。
 */
data class AccountGroup(
    val type: AccountType,
    val accounts: List<Account>,
    val subtotal: Money,
)

/**
 * 单一角色的授信额度与占比份额。
 */
data class RoleCreditPortion(
    val roleId: RoleId,
    val roleName: String,
    val limit: Money,
    val ratio: Float,
    val percentage: Int,
)

/**
 * 家庭授信总储备及各角色构成汇总。
 */
data class CreditBufferSummary(
    val totalLimit: Money,
    val portions: List<RoleCreditPortion> = emptyList(),
) {
    fun portionFor(roleId: RoleId): RoleCreditPortion? = portions.firstOrNull { it.roleId == roleId }

    companion object {
        val EMPTY = CreditBufferSummary(
            totalLimit = Money.Zero,
            portions = emptyList(),
        )
    }
}

object AccountAggregator {

    /**
     * 将账户按类型分组，并计算每组的余额小计。
     * 过滤已软删除的账户；没有账户的分组不返回。
     */
    fun groupByType(accounts: List<Account>): List<AccountGroup> {
        val active = accounts.filter { it.deletedAt == null }
        return AccountType.entries.mapNotNull { type ->
            val matching = active.filter { it.type == type }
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
     * 仅统计 includeInTotalAssets 为 true 且未软删除的账户。
     */
    fun calculateSummary(accounts: List<Account>): AccountSummary {
        val included = accounts.filter { it.includeInTotalAssets && it.deletedAt == null }
        var assetsMinor = 0L
        var liabilitiesMinor = 0L
        for (account in included) {
            val debtMinor = account.debt.minor
            if (debtMinor > 0) {
                liabilitiesMinor += debtMinor
            }
            if (account.type != AccountType.CREDIT_CARD && account.balance.minor > 0) {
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
     * 计算各角色授信储备及各自占比。
     */
    fun calculateCreditPortions(
        roleLimits: List<Pair<AccountRole, Money>>,
    ): CreditBufferSummary {
        val totalMinor = roleLimits.sumOf { it.second.minor }
        val portions = roleLimits.map { (role, limit) ->
            val ratio = if (totalMinor > 0L) (limit.minor.toDouble() / totalMinor.toDouble()).toFloat() else 0f
            val percentage = kotlin.math.round(ratio * 100).toInt()
            RoleCreditPortion(
                roleId = role.id,
                roleName = role.name,
                limit = limit,
                ratio = ratio,
                percentage = percentage,
            )
        }
        return CreditBufferSummary(
            totalLimit = Money(totalMinor),
            portions = portions,
        )
    }

    /**
     * 从账户列表提取信用卡并按动态角色聚合授信储备及占比。
     * 仅统计 type == CREDIT_CARD 且未软删除的账户。
     */
    fun calculateCreditBuffer(
        accounts: List<Account>,
        roles: List<AccountRole> = AccountRole.DefaultRoles,
    ): CreditBufferSummary {
        val activeCreditCards = accounts.filter { it.type == AccountType.CREDIT_CARD && it.deletedAt == null }
        val limitByRole = mutableMapOf<RoleId, Long>()
        for (a in activeCreditCards) {
            limitByRole[a.ownerRole] = (limitByRole[a.ownerRole] ?: 0L) + a.creditLimit.minor
        }
        val effectiveRoles = resolveEffectiveRoles(roles, limitByRole.keys)
        val pairs = effectiveRoles.map { role -> role to Money(limitByRole[role.id] ?: 0L) }
        return calculateCreditPortions(pairs)
    }

    /**
     * 计算家庭资产全景视图所需的结构化指标（分类构成、成员对比、分类小计、未计入账户）。
     */
    fun buildAssetOverview(
        allAccounts: List<Account>,
        roleId: RoleId?,
        roles: List<AccountRole> = AccountRole.DefaultRoles,
    ): AssetOverview {
        val activeAll = allAccounts.filter { it.deletedAt == null }
        val roleScoped = if (roleId == null) activeAll else activeAll.filter { it.ownerRole == roleId }
        val included = roleScoped.filter { it.includeInTotalAssets }
        val excluded = roleScoped.filterNot { it.includeInTotalAssets }

        val summary = calculateSummary(included)

        val liquidAccounts = included.filter {
            it.type == AccountType.DEBIT_CARD || it.type == AccountType.E_WALLET || it.type == AccountType.CASH
        }
        val investmentAccounts = included.filter { it.type == AccountType.INVESTMENT }
        val creditCards = included.filter { it.type == AccountType.CREDIT_CARD }

        val liquidTotal = Money(liquidAccounts.sumOf { it.balance.minor.coerceAtLeast(0L) })
        val investmentTotal = Money(investmentAccounts.sumOf { it.balance.minor.coerceAtLeast(0L) })
        val investmentProfitLoss = Money(investmentAccounts.sumOf { it.profitLoss.minor })
        val creditCardDebt = Money(creditCards.sumOf { it.debt.minor })
        val totalCreditLimit = Money(creditCards.sumOf { it.creditLimit.minor })
        val totalDebt = summary.liabilities

        val totalVolumeMinor = summary.assets.minor + totalDebt.minor
        val breakdown = buildList {
            val typeOrder = listOf(
                AccountType.DEBIT_CARD to "储蓄卡",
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
                        label = "负债欠款",
                        amount = totalDebt,
                        ratio = ratio,
                        isLiability = true,
                    ),
                )
            }
        }

        // Per-role comparison across all included accounts (regardless of active role filter)
        val allIncluded = activeAll.filter { it.includeInTotalAssets }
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

    internal fun resolveEffectiveRoles(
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
    val hasActiveAccounts: Boolean
        get() = liquidAccounts.isNotEmpty() || investmentAccounts.isNotEmpty() || creditCards.isNotEmpty()
    val availableCreditBuffer: Money
        get() = Money((totalCreditLimit.minor - creditCardDebt.minor).coerceAtLeast(0L))
    val creditUtilization: Float
        get() = if (totalCreditLimit.minor > 0L) {
            (creditCardDebt.minor.toFloat() / totalCreditLimit.minor.toFloat()).coerceIn(0f, 1f)
        } else 0f
}
