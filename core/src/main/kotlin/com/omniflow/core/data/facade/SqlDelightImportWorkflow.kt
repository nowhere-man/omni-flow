package com.omniflow.core.data.facade

import com.omniflow.core.data.repository.ImportSession
import com.omniflow.core.domain.ai.CategoryOption
import com.omniflow.core.domain.ai.CategorySuggester
import com.omniflow.core.domain.ai.CategorySuggestionEntry
import com.omniflow.core.domain.ai.CategorySuggestionRequest
import com.omniflow.core.domain.facade.ImportWorkflow
import com.omniflow.core.domain.model.Account
import com.omniflow.core.domain.model.AccountType
import com.omniflow.core.domain.model.Category
import com.omniflow.core.domain.model.DateRange
import com.omniflow.core.domain.model.ImportAccountBatchEdit
import com.omniflow.core.domain.model.ImportCategoryBatchEdit
import com.omniflow.core.domain.model.ImportCategoryDefaults
import com.omniflow.core.domain.model.ImportCategoryOrigin
import com.omniflow.core.domain.model.ImportCommitResult
import com.omniflow.core.domain.model.ImportDuplicateStatus
import com.omniflow.core.domain.model.ImportExcludeBatchEdit
import com.omniflow.core.domain.model.ImportPreviewEdit
import com.omniflow.core.domain.model.ImportPreviewItem
import com.omniflow.core.domain.model.ImportPreviewPhase
import com.omniflow.core.domain.model.ImportPreviewState
import com.omniflow.core.domain.model.ImportRequest
import com.omniflow.core.domain.model.ImportSessionId
import com.omniflow.core.domain.model.Rule
import com.omniflow.core.domain.model.RuleActionType
import com.omniflow.core.domain.model.RuleId
import com.omniflow.core.domain.model.Transaction
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.itemsIn
import com.omniflow.core.domain.rule.RuleMatcher
import com.omniflow.core.domain.repository.AccountRepository
import com.omniflow.core.domain.repository.CategoryMemoryEntry
import com.omniflow.core.domain.repository.CategoryMemoryRepository
import com.omniflow.core.domain.repository.CategoryRepository
import com.omniflow.core.domain.repository.ImportCommitRepository
import com.omniflow.core.domain.repository.ImportCommitTransaction
import com.omniflow.core.domain.repository.RuleRepository
import com.omniflow.core.domain.repository.TransactionDedupeRepository
import com.omniflow.core.domain.usecase.CreateImportPreviewUseCase
import com.omniflow.core.domain.util.UuidGenerator
import com.omniflow.core.parser.BillFormatDetector
import com.omniflow.core.parser.ImportFormat
import com.omniflow.core.parser.RawTransaction
import com.omniflow.core.parser.csv.CsvBillParser
import com.omniflow.core.parser.csv.CsvCharset
import com.omniflow.core.parser.csv.CsvDecoder
import com.omniflow.core.parser.pdf.BocPdfBillParser
import com.omniflow.core.parser.pdf.CmbPdfBillParser
import com.omniflow.core.parser.pdf.PdfTextExtractor
import com.omniflow.core.parser.pdf.PdfTextRun
import com.omniflow.core.parser.pdf.detectPdfFormat
import com.omniflow.core.parser.spreadsheet.SpreadsheetBillParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class SqlDelightImportWorkflow(
    private val sessions: ImportSession,
    private val commits: ImportCommitRepository,
    private val accounts: AccountRepository,
    private val categories: CategoryRepository,
    private val rules: RuleRepository,
    private val categoryMemory: CategoryMemoryRepository,
    private val dedupe: TransactionDedupeRepository,
    private val suggester: CategorySuggester? = null,
    private val previewFactory: CreateImportPreviewUseCase = CreateImportPreviewUseCase(),
    private val formatDetector: BillFormatDetector = BillFormatDetector(),
    private val csvParser: CsvBillParser = CsvBillParser(),
    private val ids: UuidGenerator = UuidGenerator(),
    private val extractPdf: (ByteArray) -> List<List<PdfTextRun>> = PdfTextExtractor::extract,
) : ImportWorkflow {
    private val commitMutex = Mutex()

    override fun preview(request: ImportRequest): Flow<Result<ImportPreviewState>> = flow {
        emit(Result.success(progressState(request, ImportPreviewPhase.DETECTING, 0.1f)))
        emit(runCatching {
            val pages by lazy(LazyThreadSafetyMode.NONE) { extractPdf(request.bytes) }
            val format = request.selectedFormat ?: if (request.fileName.endsWith(".pdf", ignoreCase = true)) {
                detectPdfFormat(pages)
            } else {
                detectTableFormat(request)
            }
            emit(Result.success(progressState(request, ImportPreviewPhase.PARSING, 0.3f, format)))
            val rawItems = when (format) {
                ImportFormat.ALIPAY -> csvParser.parse(format, CsvDecoder.decode(request.bytes, CsvCharset.GB18030)).getOrThrow()
                ImportFormat.JD, ImportFormat.MEITUAN -> csvParser.parse(format, CsvDecoder.decode(request.bytes, CsvCharset.UTF8)).getOrThrow()
                ImportFormat.WECHAT, ImportFormat.CCB -> SpreadsheetBillParser.parse(format, request.bytes).getOrThrow()
                ImportFormat.BOC -> BocPdfBillParser.parse(pages)
                ImportFormat.CMB -> CmbPdfBillParser.parse(pages)
            }
            val sessionId = ids.next()
            emit(Result.success(progressState(request, ImportPreviewPhase.ENRICHING, 0.7f, format)))
            val activeCategories = categories.activeCategories(request.ledgerId)
            val enriched = enrichPreview(
                previewFactory.fromRaw(
                    sessionId = sessionId,
                    ledgerId = request.ledgerId,
                    format = format,
                    transactions = rawItems,
                    ownerRoleId = request.ownerRoleId,
                ),
                activeCategories,
            )
            // 只有真的有空缺、且用户配了 AI 时才多走一相；否则整段跳过，不产生网络请求
            val state = if (suggester?.isConfigured() == true && enriched.gaps().isNotEmpty()) {
                emit(Result.success(progressState(request, ImportPreviewPhase.SUGGESTING, 0.85f, format)))
                suggestCategories(enriched, activeCategories)
            } else {
                enriched
            }
            currentCoroutineContext().ensureActive()
            sessions.create(sessionId, request.ledgerId, format, state.items, ownerRoleId = request.ownerRoleId)
            state
        })
    }.flowOn(Dispatchers.Default)

    override suspend fun editItem(edit: ImportPreviewEdit): Result<ImportPreviewState> = withContext(Dispatchers.Default) {
        runCatching {
            sessions.updateItem(edit)
        }
    }

    override suspend fun editCategories(
        sessionId: ImportSessionId,
        edit: ImportCategoryBatchEdit,
    ): Result<ImportPreviewState> = withContext(Dispatchers.Default) {
        runCatching {
            sessions.updateCategories(sessionId, edit.itemIds, edit.categoryId, edit.type)
        }
    }

    override suspend fun editAccounts(
        sessionId: ImportSessionId,
        edit: ImportAccountBatchEdit,
    ): Result<ImportPreviewState> = withContext(Dispatchers.Default) {
        runCatching {
            sessions.updateAccounts(sessionId, edit.itemIds, edit.accountId)
        }
    }

    override suspend fun editSkipped(
        sessionId: ImportSessionId,
        edit: ImportExcludeBatchEdit,
    ): Result<ImportPreviewState> = withContext(Dispatchers.Default) {
        runCatching {
            sessions.updateSkipped(sessionId, edit.itemIds, edit.isSkipped)
        }
    }

    override suspend fun reapplyRules(
        sessionId: ImportSessionId,
        forceRuleId: RuleId?,
    ): Result<ImportPreviewState> = withContext(Dispatchers.Default) {
        runCatching {
            val current = sessions.state(sessionId) ?: error("导入会话不存在或已结束")
            val activeRules = rules.activeRules(current.ledgerId)
            val categoriesById = categories.activeCategories(current.ledgerId).associateBy(Category::id)
            sessions.transformItems(sessionId) { item ->
                if (item.isImportLocked) return@transformItems item
                val matched = forceRuleId?.let { id ->
                    activeRules.firstOrNull { it.id == id && RuleMatcher.matches(it, item.raw) }
                } ?: activeRules.firstOrNull { rule -> RuleMatcher.matches(rule, item.raw) }
                    ?: return@transformItems item
                when (matched.actionType) {
                    RuleActionType.EXCLUDE -> item.copy(isSkipped = true)
                    RuleActionType.SET_EXCLUDED -> item.copy(isExcluded = true)
                    RuleActionType.SET_CATEGORY -> {
                        val targetCategory = categoriesById[matched.actionValue] ?: return@transformItems item
                        val canOverwrite = item.categoryOrigin != ImportCategoryOrigin.USER ||
                            matched.id == forceRuleId
                        val matchesType = item.type == null || item.type == targetCategory.type || matched.id == forceRuleId
                        if (canOverwrite && matchesType) {
                            item.copy(
                                type = targetCategory.type,
                                categoryId = targetCategory.id,
                                categoryOrigin = ImportCategoryOrigin.RULE,
                            )
                        } else {
                            item
                        }
                    }
                }
            }
        }
    }

    /** AI 建议失败后重试；没配置 AI 时原样返回当前会话。 */
    override suspend fun resuggest(sessionId: ImportSessionId): Result<ImportPreviewState> =
        withContext(Dispatchers.Default) {
            runCatching {
                val current = sessions.state(sessionId) ?: error("导入会话不存在或已结束")
                if (suggester?.isConfigured() != true || current.gaps().isEmpty()) return@runCatching current
                val suggested = suggestCategories(current, categories.activeCategories(current.ledgerId))
                currentCoroutineContext().ensureActive()
                sessions.applySuggestions(suggested).copy(suggestionError = suggested.suggestionError)
            }
        }

    override suspend fun cancel(sessionId: ImportSessionId): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching { sessions.delete(sessionId) }
    }

    override suspend fun commit(
        sessionId: ImportSessionId,
        dateRange: DateRange?,
        updateAccountBalances: Boolean,
    ): Result<ImportCommitResult> =
        withContext(Dispatchers.IO) {
            commitMutex.withLock { runCatching { commitPreview(sessionId, dateRange, updateAccountBalances) } }
        }

    private suspend fun commitPreview(
        sessionId: ImportSessionId,
        dateRange: DateRange?,
        updateAccountBalances: Boolean,
    ): ImportCommitResult {
        val session = sessions.state(sessionId) ?: error("导入会话不存在或已结束")
        val items = session.itemsIn(dateRange).filterNot(ImportPreviewItem::isSkipped)
        require(
            items.none {
                it.requiresTypeSelection ||
                    it.requiresCategorySelection ||
                    it.accountId == null ||
                    it.raw.amount.minor <= 0L
            },
        ) {
            "仍有未完成的导入明细"
        }
        val transactions = items.map { item ->
            ImportCommitTransaction(
                transaction = Transaction(
                    id = ids.next(),
                    ledgerId = session.ledgerId,
                    accountId = item.accountId ?: error("导入明细缺少账户"),
                    categoryId = item.categoryId ?: error("导入明细缺少分类"),
                    amount = item.raw.amount,
                    type = item.type ?: error("导入明细缺少收支类型"),
                    occurredAt = item.raw.occurredAt,
                    note = item.note,
                    isExcluded = item.isExcluded,
                    source = requireNotNull(session.format).transactionSource,
                    externalId = item.raw.externalId,
                ),
                tagNames = item.tags,
            )
        }
        val memories = items.filter { it.categoryOrigin in REMEMBERED_ORIGINS }.map { item ->
            CategoryMemoryEntry(session.ledgerId, memoryKey(item.raw), requireNotNull(item.categoryId))
        }
        commits.commit(transactions, memories, updateAccountBalances = updateAccountBalances)
        sessions.delete(sessionId)
        return ImportCommitResult(importedCount = items.size, excludedCount = session.items.size - items.size)
    }

    private fun progressState(
        request: ImportRequest,
        phase: ImportPreviewPhase,
        progress: Float,
        format: ImportFormat? = request.selectedFormat,
    ) = ImportPreviewState(
        sessionId = "",
        ledgerId = request.ledgerId,
        format = format,
        items = emptyList(),
        phase = phase,
        progress = progress,
        ownerRoleId = request.ownerRoleId,
    )

    private suspend fun enrichPreview(initial: ImportPreviewState, activeCategories: List<Category>): ImportPreviewState {
        val allAccounts = accounts.activeAccounts()
        val activeAccounts = initial.ownerRoleId?.let { roleId ->
            allAccounts.filter { it.ownerRole == roleId }
        } ?: allAccounts
        val categoryTypes = activeCategories.associate { it.id to it.type }
        val activeRules = rules.activeRules(initial.ledgerId)
        val keys = initial.items.map { memoryKey(it.raw) }
        val memories = categoryMemory.lookup(initial.ledgerId, keys.toSet())
        val duplicates = dedupe.check(initial.ledgerId, initial.items.map { it.raw })
        val enrichedItems = mutableListOf<ImportPreviewItem>()
        for ((index, item) in initial.items.withIndex()) {
            val duplicateStatus = duplicates[index]
            val matchedRule = activeRules.firstOrNull { rule -> RuleMatcher.matches(rule, item.raw) }
            val ruleCategory = matchedRule?.takeIf { it.actionType == RuleActionType.SET_CATEGORY }?.actionValue
            val memoryCategory = if (matchedRule == null) {
                memories[keys[index]]
            } else {
                null
            }
            // 「不计收支 / 中性交易」与零金额交易默认不导入，并保留 type = null：
            // 这样展示时不会把退款或中性流水误标成「-金额」支出；从「不计收支」恢复时
            // 由 requiresTypeSelection 引导用户明确选择支出或收入方向。
            val isNeutral = item.raw.type == null && item.raw.isExcluded
            val isZeroAmount = item.raw.amount.minor <= 0L
            val resolvedType = item.type
            val selectedCategory = (ruleCategory ?: memoryCategory)
                ?.takeIf { candidate -> categoryTypes[candidate] == resolvedType && resolvedType != null }
                ?: ImportCategoryDefaults.defaultCategoryId(item.raw, resolvedType, activeCategories)
            enrichedItems += item.copy(
                type = resolvedType,
                accountId = resolveAccount(item.raw, activeAccounts),
                categoryId = selectedCategory,
                categoryOrigin = when {
                    selectedCategory == null -> ImportCategoryOrigin.NONE
                    ruleCategory != null -> ImportCategoryOrigin.RULE
                    memoryCategory != null -> ImportCategoryOrigin.MEMORY
                    else -> ImportCategoryOrigin.NONE
                },
                isExcluded = item.isExcluded || matchedRule?.actionType == RuleActionType.SET_EXCLUDED,
                isSkipped = matchedRule?.actionType == RuleActionType.EXCLUDE ||
                    duplicateStatus != ImportDuplicateStatus.NONE ||
                    isNeutral ||
                    isZeroAmount,
                duplicateStatus = duplicateStatus,
            )
        }
        return initial.copy(items = enrichedItems)
    }

    /** 规则、记忆、内置映射都没填上分类的条目——只有这些才需要问 AI。 */
    private fun ImportPreviewState.gaps(): List<ImportPreviewItem> = items.filter {
        !it.isSkipped && it.categoryId == null && it.type != null
    }

    /**
     * 按「来源键 + 收支方向」去重后问 AI：同一商户多笔同方向消费只问一次；
     * 若同一商户同时有支出和收入（如消费与退款），分别提问互不覆盖。
     * 同时把一级分类下的二级分类名附给模型，提高语义判别准确率。
     */
    private suspend fun suggestCategories(state: ImportPreviewState, activeCategories: List<Category>): ImportPreviewState {
        val suggester = this.suggester ?: return state
        val gaps = state.gaps()
        val directionsByMemoryKey = gaps.groupBy { memoryKey(it.raw) }
            .mapValues { (_, items) -> items.mapNotNullTo(mutableSetOf()) { it.type } }
        fun keyFor(item: ImportPreviewItem): String {
            val base = memoryKey(item.raw)
            val dirs = directionsByMemoryKey[base]
            return if (dirs != null && dirs.size > 1 && item.type != null) "$base#${item.type.name}" else base
        }
        val byKey = gaps.groupBy(::keyFor)
        val truncated = (byKey.size - MAX_SUGGESTION_KEYS).coerceAtLeast(0)
        val keys = byKey.keys.take(MAX_SUGGESTION_KEYS)
        val categoryTypes = activeCategories.associate { it.id to it.type }
        val childrenByParent = activeCategories.filter { it.parentId != null }.groupBy { it.parentId }
        val optionsOf = { type: TransactionType ->
            activeCategories.filter { it.parentId == null && it.type == type }
                .map { primary ->
                    CategoryOption(
                        id = primary.id,
                        name = primary.name,
                        subcategories = childrenByParent[primary.id].orEmpty().map(Category::name),
                    )
                }
        }
        val expenseOptions = optionsOf(TransactionType.EXPENSE)
        val incomeOptions = optionsOf(TransactionType.INCOME)
        if (expenseOptions.isEmpty() && incomeOptions.isEmpty()) return state

        val entries = keys.mapNotNull { key ->
            val sample = byKey.getValue(key).first()
            val type = sample.type ?: return@mapNotNull null
            CategorySuggestionEntry(
                key = key,
                type = type,
                counterparty = sample.raw.counterparty,
                description = sample.note ?: sample.raw.note,
                sourceCategory = sample.raw.sourceCategory,
                amount = sample.raw.amount,
            )
        }
        val result = suggester.suggest(
            CategorySuggestionRequest(entries, expenseOptions, incomeOptions),
        )
        val suggestions = result.getOrElse { error ->
            return state.copy(suggestionError = "AI 建议失败：${error.message ?: "未知错误"}")
        }
        if (suggestions.isEmpty() && truncated == 0) return state

        val updated = state.items.map { item ->
            if (item.isSkipped || item.categoryId != null || item.type == null) return@map item
            val categoryId = suggestions[keyFor(item)] ?: return@map item
            // 分类必须属于本账本且收支方向对得上，模型给的名字已经过白名单，这里再挡一次 id
            val valid = categoryTypes[categoryId] == item.type
            if (valid) item.copy(categoryId = categoryId, categoryOrigin = ImportCategoryOrigin.AI) else item
        }
        return state.copy(
            items = updated,
            suggestionError = if (truncated > 0) "条目过多，有 $truncated 类未请求 AI，请手动归类" else null,
        )
    }

    private fun resolveAccount(raw: RawTransaction, activeAccounts: List<Account>): String? {
        val rawName = raw.accountName?.trim()?.takeIf(String::isNotEmpty)
        if (rawName != null) {
            // 1. 名称精确匹配
            activeAccounts.firstOrNull { it.name.equals(rawName, ignoreCase = true) }?.let { return it.id }
            // 2. 名称包含匹配（如「零钱」匹配「微信零钱」，或「招商银行储蓄卡(1234)」匹配「招商银行」）
            activeAccounts.firstOrNull { account ->
                rawName.contains(account.name, ignoreCase = true) || account.name.contains(rawName, ignoreCase = true)
            }?.let { return it.id }
        }
        return activeAccounts.firstOrNull { it.type == AccountType.CASH }?.id
            ?: activeAccounts.firstOrNull()?.id
    }

    private fun detectTableFormat(request: ImportRequest): ImportFormat {
        val fileName = request.fileName.lowercase()
        if (fileName.endsWith(".xlsx")) return ImportFormat.WECHAT
        if (fileName.endsWith(".xls")) return ImportFormat.CCB

        val candidates = listOf(CsvCharset.UTF8, CsvCharset.GB18030)
            .flatMap { charset -> formatDetector.detect(request.fileName, CsvDecoder.decode(request.bytes, charset)) }
            .distinct()
        return candidates.singleOrNull()
            ?: error("无法唯一识别账单来源，请选择导入来源")
    }

    /**
     * 分类记忆与 AI 去重键：优先按「交易对方/商户」建键。
     * 微信的「交易类型」（80% 以上都是「商户消费」）、银行的「快捷支付/网上支付」、支付宝的「其他」
     * 都不代表真实消费分类；若优先按 sourceCategory 建键会把整份账单几十个不同商户折叠成同一个键，
     * 导致 AI 只看第一笔就把全账单都错标成同一个分类。
     */
    private fun memoryKey(raw: RawTransaction): String {
        val source = raw.format.transactionSource?.name.orEmpty()
        raw.counterparty?.trim()?.takeIf(String::isNotEmpty)?.let { return "$source:party:${normalize(it)}" }
        if (raw.format !in NON_CATEGORY_SOURCE_FORMATS) {
            raw.sourceCategory?.trim()
                ?.takeIf { it.isNotEmpty() && it !in GENERIC_SOURCE_CATEGORIES }
                ?.let { return "$source:cat:${normalize(it)}" }
        }
        return "$source:note:${normalize(raw.note)}"
    }

    private fun normalize(value: String?): String = value.orEmpty().lowercase().filterNot(Char::isWhitespace)

    private companion object {
        /** 一次导入最多问这么多个来源键，挡住超大账单把请求量和费用打上去。 */
        const val MAX_SUGGESTION_KEYS = 200
        val REMEMBERED_ORIGINS = setOf(ImportCategoryOrigin.USER, ImportCategoryOrigin.AI)
        val NON_CATEGORY_SOURCE_FORMATS = setOf(ImportFormat.WECHAT, ImportFormat.MEITUAN, ImportFormat.CCB)
        val GENERIC_SOURCE_CATEGORIES = setOf(
            "商户消费", "扫二维码付款", "二维码收款", "转账", "微信转账",
            "其他", "其它", "其他消费", "日常消费", "消费",
            "快捷支付", "网上支付", "银联消费", "财付通",
        )
    }
}
