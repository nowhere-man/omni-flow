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
import com.omniflow.core.domain.model.ImportPreviewEdit
import com.omniflow.core.domain.model.ImportPreviewItem
import com.omniflow.core.domain.model.ImportSessionId
import com.omniflow.core.domain.model.ImportCategoryOrigin
import com.omniflow.core.parser.ImportFormat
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
    suspend fun activeLedgers(): List<Ledger>
    suspend fun create(ledger: Ledger)
    suspend fun update(ledger: Ledger)
    suspend fun archive(ledgerId: LedgerId)
    suspend fun defaultLedgerId(): LedgerId?
    suspend fun setDefaultLedgerId(ledgerId: LedgerId?)
}

interface AccountRepository {
    suspend fun activeAccounts(): List<Account>
    suspend fun create(account: Account)
    suspend fun update(account: Account)
    suspend fun calibrate(accountId: AccountId, balance: Money)
    suspend fun quickUpdateFinance(
        accountId: AccountId,
        balance: Money,
        availableLimit: Money?,
        profitLoss: Money,
    )
    suspend fun summary(roleId: RoleId? = null): AccountSummary
    suspend fun totalCreditLimit(roleId: RoleId? = null): Money
    suspend fun archive(accountId: AccountId)
}

interface AccountRoleRepository {
    suspend fun activeRoles(): List<AccountRole>
    fun observeActiveRoles(): kotlinx.coroutines.flow.Flow<List<AccountRole>>
    suspend fun create(name: String): AccountRole
    suspend fun rename(roleId: RoleId, newName: String)
    suspend fun delete(roleId: RoleId, fallbackRoleId: RoleId)
}

interface ReconciliationRepository {
    suspend fun recordEntry(entry: ReconciliationEntry)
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
    suspend fun createAll(transactions: List<Transaction>) {
        for (transaction in transactions) {
            create(transaction)
        }
    }
    suspend fun update(transaction: Transaction)
    suspend fun archive(transactionId: TransactionId)
}

interface CategoryRepository {
    suspend fun activeCategories(ledgerId: LedgerId): List<Category>
    suspend fun create(category: Category)
    suspend fun update(category: Category)
    suspend fun reorderPrimary(ledgerId: LedgerId, type: TransactionType, categoryIds: List<CategoryId>)
    suspend fun archive(categoryId: CategoryId)
}

interface TagRepository {
    suspend fun activeTags(ledgerId: LedgerId): List<Tag>
    suspend fun create(tag: Tag)
    suspend fun update(tag: Tag)
    suspend fun archive(tagId: TagId)
}

interface RuleRepository {
    suspend fun activeRules(ledgerId: LedgerId): List<Rule>
    suspend fun create(rule: Rule)
    suspend fun update(rule: Rule)
    suspend fun reorder(ledgerId: LedgerId, orderedIds: List<RuleId>) {
        val active = activeRules(ledgerId).associateBy(Rule::id)
        require(orderedIds.distinct().size == orderedIds.size && orderedIds.toSet() == active.keys) { "规则排序列表不完整" }
        orderedIds.forEachIndexed { priority, id -> update(active.getValue(id).copy(priority = priority)) }
    }
    suspend fun archive(ruleId: RuleId)
}

interface ReminderRepository {
    suspend fun activeReminders(): List<Reminder>
    suspend fun create(reminder: Reminder)
    suspend fun update(reminder: Reminder)
    suspend fun archive(reminderId: ReminderId)
}

interface CategoryMemoryRepository {
    suspend fun categoryId(ledgerId: LedgerId, memoryKey: String): CategoryId?
    suspend fun remember(ledgerId: LedgerId, memoryKey: String, categoryId: CategoryId)
}

interface ImportSessionRepository {
    suspend fun create(
        sessionId: ImportSessionId,
        ledgerId: LedgerId,
        format: ImportFormat,
        items: List<ImportPreviewItem>,
    )
    suspend fun state(sessionId: ImportSessionId): ImportPreviewSession?
    suspend fun updateItem(sessionId: ImportSessionId, edit: ImportPreviewEdit)
    /** [origin] 区分用户手改还是 AI 建议，决定预览页徽章和提交时是否写入分类记忆。 */
    suspend fun updateCategories(
        sessionId: ImportSessionId,
        itemIds: Set<String>,
        categoryId: CategoryId?,
        type: TransactionType? = null,
        origin: ImportCategoryOrigin = ImportCategoryOrigin.USER,
    )
    suspend fun updateSkipped(sessionId: ImportSessionId, itemIds: Set<String>, isSkipped: Boolean)
    suspend fun delete(sessionId: ImportSessionId)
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
        sessionId: ImportSessionId,
        transactions: List<ImportCommitTransaction>,
        categoryMemories: List<CategoryMemoryEntry>,
    )
}

data class ImportPreviewSession(
    val id: ImportSessionId,
    val ledgerId: LedgerId,
    val format: ImportFormat,
    val items: List<ImportPreviewItem>,
)

interface TransactionDedupeRepository {
    suspend fun hasExternalId(source: String, externalId: String): Boolean
    suspend fun likelyDuplicate(
        ledgerId: LedgerId,
        amount: Money,
        occurredAtStart: Long,
        occurredAtEnd: Long,
        note: String?,
    ): Boolean
}
