package com.omniflow.core.domain.facade

import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.MonthlyLedgerIncomeReference
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot
import com.omniflow.core.domain.model.ReconciliationAnnualReport
import com.omniflow.core.domain.model.RoleId
import kotlinx.coroutines.flow.Flow

interface ReconciliationFacade {
    fun observeAnnualReport(year: Int, roleId: RoleId?): Flow<Result<ReconciliationAnnualReport>>
    fun observePeriodSnapshot(period: String, roleId: RoleId?): Flow<Result<PeriodReconciliationSnapshot?>>
    fun observeLatestSnapshot(roleId: RoleId?): Flow<Result<PeriodReconciliationSnapshot?>>
    fun observeAllPeriods(): Flow<List<String>>

    suspend fun recordAccountUpdate(
        accountId: AccountId,
        period: String,
        balance: Money,
        availableLimit: Money?,
        profitLoss: Money,
        syncToLiveAccount: Boolean = true,
    ): Result<Unit>

    suspend fun snapshotAllAccounts(period: String): Result<Int>

    suspend fun getLedgerIncomeReference(period: String): Result<MonthlyLedgerIncomeReference>

    suspend fun updateMonthlyMeta(
        period: String,
        roleIncomes: Map<RoleId, Money>,
        notes: String,
    ): Result<Unit>

    suspend fun updateMonthlyNotes(
        period: String,
        notes: String,
    ): Result<Unit>
}
