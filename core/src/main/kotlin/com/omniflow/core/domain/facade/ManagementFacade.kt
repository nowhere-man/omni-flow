package com.omniflow.core.domain.facade

import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.AccountSummary
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerId
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.Rule
import com.omniflow.core.domain.model.Tag
import kotlinx.coroutines.flow.Flow

data class LedgerSummaryStat(
    val count: Int,
    val expense: Money,
    val income: Money,
)

interface ManagementFacade {
    fun observeLedgers(): Flow<Result<List<Ledger>>>
    fun observeDefaultLedgerId(): Flow<Result<LedgerId?>>
    fun observeAccounts(): Flow<Result<List<Account>>>
    fun observeAccountRoles(): Flow<Result<List<AccountRole>>>
    fun observeAccountSummary(): Flow<Result<AccountSummary>>
    fun observeCategories(ledgerId: LedgerId): Flow<Result<List<Category>>>
    fun observeTags(ledgerId: LedgerId): Flow<Result<List<Tag>>>
    fun observeRules(ledgerId: LedgerId): Flow<Result<List<Rule>>>
    fun observeEarliestTransactionOccurredAt(): Flow<kotlinx.datetime.Instant?>
    suspend fun ledgerStats(): Result<Map<LedgerId, LedgerSummaryStat>>
}
