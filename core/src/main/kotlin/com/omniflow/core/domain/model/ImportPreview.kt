package com.omniflow.core.domain.model

import com.omniflow.core.parser.ImportFormat
import com.omniflow.core.parser.RawTransaction

typealias ImportSessionId = String
typealias ImportPreviewItemId = String

enum class ImportDuplicateStatus { NONE, CONFIRMED, SUSPECTED, CROSS_PLATFORM }

data class ImportMatch(
    val status: ImportDuplicateStatus,
    val transactionId: TransactionId? = null,
    val source: TransactionSource? = null,
    val categoryId: CategoryId? = null,
    val exactOrder: Boolean = false,
    val fileSkip: ImportReasonKind? = null,
)

enum class ImportReasonKind {
    EXISTING, FILE_DUPLICATE, ZERO_AMOUNT, NEUTRAL, INVESTMENT, INTERNAL_TRANSFER, CREDIT,
    REFUNDED, PARTIAL_REFUND, REFUND, REVERSAL, CLOSED, FAILED,
    REPAYMENT, RULE, MANUAL, CROSS_PLATFORM, LINK_CHANGED,
}

data class ImportReason(
    val kind: ImportReasonKind,
    val ruleName: String? = null,
    val linkedId: TransactionId? = null,
    val linkedSource: TransactionSource? = null,
)

data class TransactionImport(
    val merchantOrder: String?,
    val relatedSource: TransactionSource?,
    val exclusion: ImportReason?,
    val syncBalance: Boolean,
) {
    val affectsBalance: Boolean get() = syncBalance &&
        exclusion?.kind != ImportReasonKind.CROSS_PLATFORM && exclusion?.kind != ImportReasonKind.LINK_CHANGED
}

enum class ImportCategoryOrigin { NONE, RULE, MEMORY, AI, USER }

enum class ImportPreviewPhase { DETECTING, PARSING, ENRICHING, SUGGESTING, READY }

data class ImportRequest(
    val ledgerId: LedgerId,
    val fileName: String,
    val bytes: ByteArray,
    val selectedFormat: ImportFormat? = null,
    val ownerRoleId: RoleId? = null,
)

data class ImportPreviewItem(
    val id: ImportPreviewItemId,
    val raw: RawTransaction,
    val type: TransactionType?,
    val categoryId: CategoryId?,
    val categoryOrigin: ImportCategoryOrigin,
    val accountId: AccountId?,
    val note: String?,
    val tags: List<String>,
    val skipReason: ImportReason? = null,
    val exclusionReason: ImportReason? = null,
    val match: ImportMatch = ImportMatch(ImportDuplicateStatus.NONE),
    // 多成员账本的兜底账户不能作为识别支付人的依据。
    val matchOwnerRole: RoleId? = null,
    val matchedRule: Rule? = null,
    val skipOverridden: Boolean = false,
    val exclusionOverridden: Boolean = false,
) {
    val isExcluded: Boolean get() = exclusionReason != null
    val isSkipped: Boolean get() = skipReason != null
    val duplicateStatus: ImportDuplicateStatus get() = match.status
    val isImportLocked: Boolean get() = duplicateStatus == ImportDuplicateStatus.CONFIRMED || raw.amount.minor <= 0L
    val requiresTypeSelection: Boolean get() = !isSkipped && type == null
    val requiresCategorySelection: Boolean get() = !isSkipped && categoryId == null
    val requiresAccountSelection: Boolean get() = !isSkipped && accountId == null
    val isReadyForCommit: Boolean get() = !isSkipped && type != null && categoryId != null && accountId != null
}

data class ImportPreviewState(
    val sessionId: ImportSessionId,
    val ledgerId: LedgerId,
    val format: ImportFormat?,
    val items: List<ImportPreviewItem>,
    val phase: ImportPreviewPhase = ImportPreviewPhase.READY,
    val progress: Float = 1f,
    /**
     * AI 建议失败或被截断时的提示。只活在本次预览的内存态里、不落库：
     * 编辑预览后清除这条一次性通知。
     */
    val suggestionError: String? = null,
    val ownerRoleId: RoleId? = null,
) {
    val aiSuggestedCount: Int get() = items.count {
        !it.isSkipped && it.categoryOrigin == ImportCategoryOrigin.AI
    }
    val importableCount: Int get() = items.size - skippedCount
    // 不计收支的条目不进收支汇总，和首页统计口径保持一致。
    val expenseTotal: Money get() = items.countableTotal(TransactionType.EXPENSE)
    val incomeTotal: Money get() = items.countableTotal(TransactionType.INCOME)
    val pendingCount: Int get() = items.count {
        it.requiresTypeSelection || it.requiresCategorySelection
    }
    val missingAccountCount: Int get() = items.count(ImportPreviewItem::requiresAccountSelection)
    val readyCount: Int get() = items.count(ImportPreviewItem::isReadyForCommit)
    val skippedCount: Int get() = items.count(ImportPreviewItem::isSkipped)
    val isReadyToCommit: Boolean get() = phase == ImportPreviewPhase.READY && items.none {
        !it.isSkipped && !it.isReadyForCommit
    }
}

data class ImportPreviewEdit(
    val sessionId: ImportSessionId,
    val itemId: ImportPreviewItemId,
    val type: TransactionType?,
    val categoryId: CategoryId?,
    val accountId: AccountId?,
    val note: String?,
    val tags: List<String>,
    val isExcluded: Boolean,
    val isSkipped: Boolean,
)

data class ImportCategoryBatchEdit(
    val itemIds: Set<ImportPreviewItemId>,
    val categoryId: CategoryId?,
    val type: TransactionType? = null,
)

data class ImportExcludeBatchEdit(
    val itemIds: Set<ImportPreviewItemId>,
    val isSkipped: Boolean,
)

data class ImportAccountBatchEdit(
    val itemIds: Set<ImportPreviewItemId>,
    val accountId: AccountId,
)

data class ImportCommitResult(
    val importedCount: Int,
    val skippedCount: Int,
    val outsideRangeCount: Int,
)
