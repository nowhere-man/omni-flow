package com.omniflow.core.domain.repository

import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountId
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.RoleId
import com.omniflow.core.domain.model.AccountSummary
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.CategoryId
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerId
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.MonthlyReconciliationMeta
import com.omniflow.core.domain.model.ReconciliationEntry
import com.omniflow.core.parser.RawTransaction
import com.omniflow.core.domain.model.ImportMatch
import com.omniflow.core.domain.model.Rule
import com.omniflow.core.domain.model.RuleId
import com.omniflow.core.domain.model.Reminder
import com.omniflow.core.domain.model.ReminderId
import com.omniflow.core.domain.model.Tag
import com.omniflow.core.domain.model.TagId
import com.omniflow.core.domain.model.Transaction
import com.omniflow.core.domain.model.TransactionId
import com.omniflow.core.domain.model.TransactionType

interface LedgerRepository {
    suspend fun create(ledger: Ledger)
    suspend fun update(ledger: Ledger)
    suspend fun delete(ledgerId: LedgerId)
    suspend fun setDefaultLedgerId(ledgerId: LedgerId?)
}

interface AccountRepository {
    fun account(id: AccountId): Account?
    suspend fun activeAccounts(): List<Account>
    suspend fun create(account: Account)
    suspend fun update(account: Account)
    suspend fun calibrate(accountId: AccountId, balance: Money)
    fun quickUpdateFinance(
        accountId: AccountId,
        balance: Money,
        availableLimit: Money?,
        profitLoss: Money,
    )
    suspend fun summary(roleId: RoleId? = null): AccountSummary
    suspend fun totalCreditLimit(roleId: RoleId? = null): Money
    suspend fun reorder(orderedIds: List<AccountId>)
    suspend fun delete(accountId: AccountId)
}

interface AccountRoleRepository {
    suspend fun activeRoles(): List<AccountRole>
    suspend fun create(name: String): AccountRole
    suspend fun rename(roleId: RoleId, newName: String)
    suspend fun delete(roleId: RoleId, fallbackRoleId: RoleId)
}

interface ReconciliationRepository {
    fun accountEntry(accountId: AccountId, period: String): ReconciliationEntry?
    fun recordEntry(entry: ReconciliationEntry)
    suspend fun entriesForPeriod(period: String): List<ReconciliationEntry>
    suspend fun allDistinctPeriods(): List<String>
    suspend fun allEntries(): List<ReconciliationEntry>
    fun observeAllEntries(): kotlinx.coroutines.flow.Flow<List<ReconciliationEntry>>
    suspend fun upsertMeta(meta: MonthlyReconciliationMeta)
    suspend fun metaForPeriod(period: String): MonthlyReconciliationMeta?
    suspend fun allMetas(): List<MonthlyReconciliationMeta>
    fun observeAllMetas(): kotlinx.coroutines.flow.Flow<List<MonthlyReconciliationMeta>>
}

interface TransactionRepository {
    suspend fun activeTransaction(transactionId: TransactionId): Transaction?
    suspend fun create(transaction: Transaction)
    suspend fun update(transaction: Transaction)
    suspend fun delete(transactionId: TransactionId)
}

interface CategoryRepository {
    suspend fun activeCategories(ledgerId: LedgerId): List<Category>
    suspend fun create(category: Category)
    suspend fun update(category: Category)
    suspend fun reorderPrimary(ledgerId: LedgerId, type: TransactionType, categoryIds: List<CategoryId>)
    suspend fun delete(categoryId: CategoryId)
}

interface TagRepository {
    suspend fun create(tag: Tag)
    suspend fun update(tag: Tag)
    suspend fun delete(tagId: TagId)
}

interface RuleRepository {
    suspend fun activeRules(ledgerId: LedgerId): List<Rule>
    suspend fun create(rule: Rule)
    suspend fun update(rule: Rule)
    suspend fun reorder(ledgerId: LedgerId, orderedIds: List<RuleId>)
    suspend fun delete(ruleId: RuleId)
}

interface ReminderRepository {
    suspend fun create(reminder: Reminder)
    suspend fun update(reminder: Reminder)
    suspend fun delete(reminderId: ReminderId)
}

interface CategoryMemoryRepository {
    suspend fun lookup(ledgerId: LedgerId, keys: Set<String>): Map<String, CategoryId>
    suspend fun remember(ledgerId: LedgerId, memoryKey: String, categoryId: CategoryId)
}

data class CategoryMemoryEntry(
    val ledgerId: LedgerId,
    val memoryKey: String,
    val categoryId: CategoryId,
)

data class ImportCommitTransaction(
    val transaction: Transaction,
    val tagNames: List<String>,
)

interface ImportCommitRepository {
    suspend fun commit(
        transactions: List<ImportCommitTransaction>,
        categoryMemories: List<CategoryMemoryEntry>,
        updateAccountBalances: Boolean = true,
    )
}

interface TransactionDedupeRepository {
    suspend fun check(
        ledgerId: LedgerId,
        items: List<RawTransaction>,
        ownerRoles: List<RoleId?>,
    ): List<ImportMatch>
}
