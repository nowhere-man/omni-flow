package com.omniflow.core.domain.facade

import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.MonthlyLedgerIncomeReference
import com.omniflow.core.domain.model.PeriodReconciliationSnapshot
import com.omniflow.core.domain.model.ReconciliationHistory
import com.omniflow.core.domain.model.RoleId
import kotlinx.coroutines.flow.Flow

interface ReconciliationFacade {
    fun observeHistory(roleId: RoleId?): Flow<Result<ReconciliationHistory>>
    fun observeLatestSnapshot(roleId: RoleId?): Flow<Result<PeriodReconciliationSnapshot?>>

    suspend fun recordAccountUpdate(
        accountId: AccountId,
        period: String,
        balance: Money,
        availableLimit: Money?,
        profitLoss: Money,
        syncToLiveAccount: Boolean = true,
        snapshotPeriod: String = period,
    ): Result<Unit>

    suspend fun getLedgerIncomeReference(period: String): Result<MonthlyLedgerIncomeReference>

    suspend fun updateMonthlyMeta(
        period: String,
        roleIncomes: Map<RoleId, Money>,
        notes: String = "",
    ): Result<Unit>
}
