package com.omniflow.core.domain.facade

import com.omniflow.core.domain.model.ImportAccountBatchEdit
import com.omniflow.core.domain.model.ImportCategoryBatchEdit
import com.omniflow.core.domain.model.ImportCommitResult
import com.omniflow.core.domain.model.ImportExcludeBatchEdit
import com.omniflow.core.domain.model.ImportPreviewEdit
import com.omniflow.core.domain.model.ImportPreviewState
import com.omniflow.core.domain.model.ImportRequest
import com.omniflow.core.domain.model.ImportSessionId
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.RuleId
import kotlinx.coroutines.flow.Flow

interface ImportWorkflow {
    fun preview(request: ImportRequest): Flow<Result<ImportPreviewState>>
    suspend fun editItem(edit: ImportPreviewEdit): Result<ImportPreviewState>
    suspend fun editCategories(
        sessionId: ImportSessionId,
        edit: ImportCategoryBatchEdit,
    ): Result<ImportPreviewState>
    suspend fun editAccounts(
        sessionId: ImportSessionId,
        edit: ImportAccountBatchEdit,
    ): Result<ImportPreviewState>
    suspend fun editSkipped(
        sessionId: ImportSessionId,
        edit: ImportExcludeBatchEdit,
    ): Result<ImportPreviewState>
    /** 新建或更新规则后，重新套用规则到当前预览会话。 */
    suspend fun reapplyRules(
        sessionId: ImportSessionId,
        forceRuleId: RuleId? = null,
    ): Result<ImportPreviewState>
    /** AI 建议失败后重试；没配置 AI 时原样返回当前会话。 */
    suspend fun resuggest(sessionId: ImportSessionId): Result<ImportPreviewState>
    suspend fun cancel(sessionId: ImportSessionId): Result<Unit>
    /** [dateRange] 非 null 时只入账区间内明细，区间外按跳过计；[updateAccountBalances] 为 false 时仅写流水不改动账户实时余额。 */
    suspend fun commit(
        sessionId: ImportSessionId,
        dateRange: DateRange? = null,
        updateAccountBalances: Boolean = true,
    ): Result<ImportCommitResult>
}
