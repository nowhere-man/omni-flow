package com.omniflow.core.domain.facade

import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.DayTransactionGroup
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerId
import com.omniflow.core.domain.model.Rule
import com.omniflow.core.domain.model.Tag
import com.omniflow.core.domain.model.TransactionActivity
import kotlinx.coroutines.flow.Flow

interface ManagementFacade {
    fun observeAccountActivity(id: String, limit: Int): Flow<Result<TransactionActivity>>
    suspend fun categoryActivity(id: String, limit: Int): Result<TransactionActivity>
    suspend fun ledgerGroups(id: LedgerId): Result<List<DayTransactionGroup>>

    fun observeLedgers(): Flow<Result<List<Ledger>>>
    fun observeDefaultLedgerId(): Flow<Result<LedgerId?>>
    fun observeAccounts(): Flow<Result<List<Account>>>
    fun observeAccountRoles(): Flow<Result<List<AccountRole>>>
    fun observeCategories(ledgerId: LedgerId?): Flow<Result<List<Category>>>
    fun observeTags(ledgerId: LedgerId?): Flow<Result<List<Tag>>>
    fun observeRules(ledgerId: LedgerId): Flow<Result<List<Rule>>>
    fun observeEarliestTransactionOccurredAt(): Flow<kotlinx.datetime.Instant?>
}
