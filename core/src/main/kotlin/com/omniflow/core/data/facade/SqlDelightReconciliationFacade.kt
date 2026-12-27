package com.omniflow.core.data.facade

import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.facade.ReconciliationFacade
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.MonthlyLedgerIncomeReference
import com.omniflow.core.domain.model.MonthlyReconciliationMeta
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot
import com.omniflow.core.domain.model.ReconciliationAnnualReport
import com.omniflow.core.domain.model.ReconciliationEntry
import com.omniflow.core.domain.model.RoleId
import com.omniflow.core.domain.repository.AccountRepository
import com.omniflow.core.domain.repository.AccountRoleRepository
import com.omniflow.core.domain.repository.ReconciliationRepository
import com.omniflow.core.domain.util.UuidGenerator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn

class SqlDelightReconciliationFacade(
    private val reconciliationRepository: ReconciliationRepository,
    private val accountRepository: AccountRepository,
    private val database: OmniFlowDatabase? = null,
    private val accountRoleRepository: AccountRoleRepository? = null,
    private val ids: UuidGenerator = UuidGenerator(),
    private val now: () -> Instant = { Clock.System.now() },
) : ReconciliationFacade {

    private fun observeRoles(): Flow<List<AccountRole>> =
        accountRoleRepository?.observeActiveRoles() ?: flowOf(AccountRole.DefaultRoles)

    private fun observeChronologicalSnapshots(roleId: RoleId?): Flow<Result<Pair<List<AccountRole>, Map<String, PeriodReconciliationSnapshot>>>> =
        combine(
            reconciliationRepository.observeAllEntries(),
            reconciliationRepository.observeAllMetas(),
            observeRoles(),
        ) { allEntries, allMetas, roles ->
            runCatching {
                val activeIds = accountRepository.activeAccounts()
                    .asSequence()
                    .filter { it.deletedAt == null }
                    .map { it.id }
                    .toSet()
                val snapshots = ReconciliationCalculator.computeChronologicalSnapshots(
                    allEntries = allEntries,
                    allMetas = allMetas.associateBy { it.period },
                    roleId = roleId,
                    now = now,
                    activeAccountIds = activeIds,
                    roles = roles,
                )
                roles to snapshots
            }
        }

    override fun observeAnnualReport(year: Int, roleId: RoleId?): Flow<Result<ReconciliationAnnualReport>> =
        observeChronologicalSnapshots(roleId).map { result ->
            result.map { (roles, snapshots) ->
                ReconciliationCalculator.buildAnnualReport(
                    year = year,
                    roleId = roleId,
                    periodSnapshots = snapshots,
                    now = now,
                    roles = roles,
                )
            }
        }

    override fun observePeriodSnapshot(period: String, roleId: RoleId?): Flow<Result<PeriodReconciliationSnapshot?>> =
        observeChronologicalSnapshots(roleId).map { result ->
            result.map { (roles, snapshots) ->
                snapshots[period] ?: ReconciliationCalculator.emptySnapshot(period, now, roles)
            }
        }

    override fun observeLatestSnapshot(roleId: RoleId?): Flow<Result<PeriodReconciliationSnapshot?>> =
        observeChronologicalSnapshots(roleId).map { result ->
            result.map { (_, snapshots) ->
                snapshots.values
                    .filter(ReconciliationCalculator::isRecordedSnapshot)
                    .maxByOrNull { it.period }
            }
        }

    override fun observeAllPeriods(): Flow<List<String>> =
        combine(
            reconciliationRepository.observeAllEntries(),
            reconciliationRepository.observeAllMetas(),
        ) { entries, metas ->
            (entries.map { it.period } + metas.filter { it.totalIncome.minor > 0L }.map { it.period })
                .distinct()
                .sortedDescending()
        }

    override suspend fun recordAccountUpdate(
        accountId: AccountId,
        period: String,
        balance: Money,
        availableLimit: Money?,
        profitLoss: Money,
        syncToLiveAccount: Boolean,
    ): Result<Unit> = runCatching {
        val account = accountRepository.activeAccounts().find { it.id == accountId }
            ?: error("账户不存在")

        val updatedAccount = account.copy(
            balance = balance,
            availableLimit = availableLimit,
            profitLoss = profitLoss,
        )
        val entry = buildEntryForAccount(updatedAccount, period)
        val db = database
        if (db != null) {
            db.transaction {
                if (syncToLiveAccount) {
                    db.accountQueries.quickUpdateAccountFinance(
                        balance_minor = balance.minor,
                        available_limit_minor = availableLimit?.minor,
                        profit_loss_minor = profitLoss.minor,
                        updated_at = entry.createdAt.toEpochMilliseconds(),
                        id = accountId,
                    )
                }
                db.reconciliationQueries.insertEntry(
                    id = entry.id,
                    account_id = entry.accountId,
                    period = entry.period,
                    date = entry.date.toEpochMilliseconds(),
                    credit_limit_minor = entry.creditLimit.minor,
                    available_limit_minor = entry.availableLimit?.minor,
                    debt_minor = entry.debt.minor,
                    deposit_minor = entry.deposit.minor,
                    investment_minor = entry.investment.minor,
                    profit_loss_minor = entry.profitLoss.minor,
                    owner_role = entry.ownerRole,
                    created_at = entry.createdAt.toEpochMilliseconds(),
                )
            }
        } else {
            if (syncToLiveAccount) {
                accountRepository.quickUpdateFinance(
                    accountId = accountId,
                    balance = balance,
                    availableLimit = availableLimit,
                    profitLoss = profitLoss,
                )
            }
            reconciliationRepository.recordEntry(entry)
        }
    }

    override suspend fun snapshotAllAccounts(period: String): Result<Int> = runCatching {
        val accounts = accountRepository.activeAccounts()
            .filter { it.deletedAt == null && it.includeInTotalAssets }
        val entries = accounts.map { buildEntryForAccount(it, period) }
        val db = database
        if (db != null) {
            db.transaction {
                entries.forEach { entry ->
                    db.reconciliationQueries.insertEntry(
                        id = entry.id,
                        account_id = entry.accountId,
                        period = entry.period,
                        date = entry.date.toEpochMilliseconds(),
                        credit_limit_minor = entry.creditLimit.minor,
                        available_limit_minor = entry.availableLimit?.minor,
                        debt_minor = entry.debt.minor,
                        deposit_minor = entry.deposit.minor,
                        investment_minor = entry.investment.minor,
                        profit_loss_minor = entry.profitLoss.minor,
                        owner_role = entry.ownerRole,
                        created_at = entry.createdAt.toEpochMilliseconds(),
                    )
                }
            }
        } else {
            entries.forEach { reconciliationRepository.recordEntry(it) }
        }
        accounts.size
    }

    override suspend fun getLedgerIncomeReference(period: String): Result<MonthlyLedgerIncomeReference> = runCatching {
        val db = database ?: return@runCatching MonthlyLedgerIncomeReference(
            period = period,
            roleIncomes = emptyMap(),
        )
        val parts = period.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: error("无效账期: $period")
        val month = parts.getOrNull(1)?.toIntOrNull() ?: error("无效账期: $period")
        val startDate = LocalDate(year, month, 1)
        val nextMonthDate = if (month == 12) LocalDate(year + 1, 1, 1) else LocalDate(year, month + 1, 1)
        val startMs = startDate.atStartOfDayIn(AppTimeZone).toEpochMilliseconds()
        val endMs = nextMonthDate.atStartOfDayIn(AppTimeZone).toEpochMilliseconds()

        val totals = mutableMapOf<RoleId, Long>()
        db.transactionQueries.monthlyIncomeByRole(startMs, endMs).executeAsList().forEach { row ->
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

    override suspend fun updateMonthlyNotes(
        period: String,
        notes: String,
    ): Result<Unit> = runCatching {
        val existing = reconciliationRepository.metaForPeriod(period)
        val meta = if (existing != null) {
            existing.copy(notes = notes, updatedAt = now())
        } else {
            MonthlyReconciliationMeta(
                period = period,
                roleIncomes = emptyMap(),
                notes = notes,
                updatedAt = now(),
            )
        }
        reconciliationRepository.upsertMeta(meta)
    }

    private fun buildEntryForAccount(account: Account, period: String): ReconciliationEntry {
        val debt = account.debt
        val deposit = if (account.type != AccountType.CREDIT_CARD && account.type != AccountType.INVESTMENT && account.balance.minor > 0) {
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
