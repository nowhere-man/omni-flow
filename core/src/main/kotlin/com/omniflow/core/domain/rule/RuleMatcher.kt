package com.omniflow.core.domain.rule

import com.omniflow.core.domain.model.Rule
import com.omniflow.core.domain.model.RuleConditionType
import com.omniflow.core.parser.RawTransaction

/**
 * 规则条件解析与匹配引擎（纯领域逻辑）。
 *
 * 多关键词约定：
 * - 支持中英文逗号、顿号、分号、换行作为分隔符；
 * - 刻意不按空格分隔，避免误拆「Apple Store」「Costco Wholesale」等含空格商户名；
 * - 匹配时忽略大小写，命中任意一个关键词（OR）即生效。
 */
object RuleMatcher {
    private val KEYWORD_SEPARATORS = charArrayOf(',', '，', '、', ';', '；', '\n', '\r')
    const val CANONICAL_SEPARATOR = "、"

    fun parseKeywords(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val seen = linkedSetOf<String>()
        val result = mutableListOf<String>()
        for (part in raw.split(*KEYWORD_SEPARATORS)) {
            val trimmed = part.trim()
            if (trimmed.isNotEmpty() && seen.add(trimmed.lowercase())) {
                result += trimmed
            }
        }
        return result
    }

    fun formatKeywords(keywords: Iterable<String>): String =
        parseKeywords(keywords.joinToString(CANONICAL_SEPARATOR)).joinToString(CANONICAL_SEPARATOR)

    fun normalizeConditionValue(type: RuleConditionType, raw: String): String = when (type) {
        RuleConditionType.COUNTERPARTY_CONTAINS,
        RuleConditionType.NOTE_CONTAINS,
        -> parseKeywords(raw).joinToString(CANONICAL_SEPARATOR)

        RuleConditionType.TRANSACTION_TYPE,
        RuleConditionType.TRANSACTION_SOURCE,
        -> raw.trim()
    }

    fun matches(rule: Rule, raw: RawTransaction): Boolean = when (rule.conditionType) {
        RuleConditionType.COUNTERPARTY_CONTAINS -> matchesAnyKeyword(raw.counterparty, rule.conditionValue)
        RuleConditionType.NOTE_CONTAINS -> matchesAnyKeyword(raw.note, rule.conditionValue)
        RuleConditionType.TRANSACTION_TYPE -> raw.type?.name == rule.conditionValue.trim()
        RuleConditionType.TRANSACTION_SOURCE -> raw.format.transactionSource?.name == rule.conditionValue.trim()
    }

    private fun matchesAnyKeyword(target: String?, rawKeywords: String): Boolean {
        if (target.isNullOrBlank()) return false
        val keywords = parseKeywords(rawKeywords)
        if (keywords.isEmpty()) return false
        return keywords.any { keyword -> target.contains(keyword, ignoreCase = true) }
    }
}
