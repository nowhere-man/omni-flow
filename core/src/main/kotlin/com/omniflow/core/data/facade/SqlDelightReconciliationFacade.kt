package com.omniflow.core.data.facade

import kotlinx.datetime.toLocalDateTime
import com.omniflow.core.data.local.databaseResult
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.facade.ManagementFacade
import com.omniflow.core.domain.facade.ReconciliationFacade
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.MonthlyLedgerIncomeReference
import com.omniflow.core.domain.model.MonthlyReconciliationMeta
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot
import com.omniflow.core.domain.model.ReconciliationCalculator
import com.omniflow.core.domain.model.ReconciliationEntry
import com.omniflow.core.domain.model.ReconciliationHistory
import com.omniflow.core.domain.model.RoleId
import com.omniflow.core.domain.repository.AccountRepository
import com.omniflow.core.domain.repository.ReconciliationRepository
import com.omniflow.core.domain.util.UuidGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

class SqlDelightReconciliationFacade(
    private val reconciliationRepository: ReconciliationRepository,
    private val accountRepository: AccountRepository,
    private val database: OmniFlowDatabase,
    private val management: ManagementFacade,
    private val ids: UuidGenerator = UuidGenerator(),
    private val now: () -> Instant = { Clock.System.now() },
) : ReconciliationFacade {

    override fun observeHistory(roleId: RoleId?): Flow<Result<ReconciliationHistory>> =
        combine(
            reconciliationRepository.observeAllEntries(),
            reconciliationRepository.observeAllMetas(),
            management.observeAccountRoles(),
        ) { allEntries, allMetas, roleResult ->
            roleResult.mapCatching { roles ->
                val snapshots = ReconciliationCalculator.computeChronologicalSnapshots(
                    allEntries = allEntries,
                    allMetas = allMetas.associateBy { it.period },
                    roleId = roleId,
                    now = now,
                    roles = roles,
                )
                ReconciliationHistory(roles, snapshots, roleId, now)
            }
        }.flowOn(Dispatchers.Default)

    override fun observeLatestSnapshot(roleId: RoleId?): Flow<Result<PeriodReconciliationSnapshot?>> =
        observeHistory(roleId).map { result -> result.map { it.latest() } }

    override suspend fun recordAccountUpdate(
        accountId: AccountId,
        period: String,
        balance: Money,
        availableLimit: Money?,
        profitLoss: Money,
        syncToLiveAccount: Boolean,
        expectedOwner: RoleId?,
    ): Result<Unit> = databaseResult {
        database.transaction {
            val account = accountRepository.account(accountId) ?: error("账户不存在")
            val current = period == now().toLocalDateTime(AppTimeZone).date.toString().take(7)
            val basis = if (current) account else {
                reconciliationRepository.latestAccountEntry(accountId, period)?.restoreAccount(account) ?: account
            }
            require(expectedOwner == null || expectedOwner == basis.ownerRole) { "账户归属已变更，请重新核对" }
            require(!basis.hasCredit || Account.creditDebtOrNull(basis.creditLimit, availableLimit) != null) { "可用额度无效" }
            val updated = basis.copy(balance = balance, availableLimit = availableLimit.takeIf { basis.hasCredit }, profitLoss = profitLoss)
            if (current && syncToLiveAccount) {
                accountRepository.quickUpdateFinance(accountId, balance, updated.availableLimit, profitLoss)
            }
            reconciliationRepository.recordEntry(buildEntryForAccount(updated, period))
        }
    }

    override suspend fun getLedgerIncomeReference(period: String): Result<MonthlyLedgerIncomeReference> = databaseResult {
        val parts = period.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: error("无效账期: $period")
        val month = parts.getOrNull(1)?.toIntOrNull() ?: error("无效账期: $period")
        val monthRange = DateRange.ofMonth(year, month, AppTimeZone)
        val startMs = monthRange.startInclusive.toEpochMilliseconds()
        val endMs = monthRange.endExclusive.toEpochMilliseconds()

        val totals = mutableMapOf<RoleId, Long>()
        database.transactionQueries.monthlyIncomeByRole(startMs, endMs).executeAsList().forEach { row ->
            val rId = AccountRole.normalizeId(row.owner_role)
            totals[rId] = (totals[rId] ?: 0L) + row.total_minor
        }
        MonthlyLedgerIncomeReference(
            period = period,
            roleIncomes = totals.mapValues { (_, minor) -> Money(minor) },
        )
    }

    override suspend fun updateMonthlyMeta(
        period: String,
        roleIncomes: Map<RoleId, Money>,
        notes: String,
    ): Result<Unit> = runCatching {
        val meta = MonthlyReconciliationMeta(
            period = period,
            roleIncomes = roleIncomes.filterValues { it.minor != 0L },
            notes = notes,
            updatedAt = now(),
        )
        reconciliationRepository.upsertMeta(meta)
    }

    private fun buildEntryForAccount(account: Account, period: String): ReconciliationEntry {
        val debt = account.debt
        val deposit = if (account.type != AccountType.INVESTMENT && account.balance.minor > 0) {
            account.balance
        } else Money.Zero
        val investment = if (account.type == AccountType.INVESTMENT && account.balance.minor > 0) {
            account.balance
        } else Money.Zero

        val timestamp = now()
        return ReconciliationEntry(
            id = ids.next(),
            accountId = account.id,
            period = period,
            date = timestamp,
            creditLimit = account.creditLimit,
            availableLimit = account.availableLimit,
            debt = debt,
            deposit = deposit,
            investment = investment,
            profitLoss = account.profitLoss,
            ownerRole = account.ownerRole,
            createdAt = timestamp,
        )
    }
}
