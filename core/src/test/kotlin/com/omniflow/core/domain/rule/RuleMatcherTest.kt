package com.omniflow.core.domain.rule

import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.Rule
import com.omniflow.core.domain.model.RuleActionType
import com.omniflow.core.domain.model.RuleConditionType
import com.omniflow.core.domain.model.TransactionSource
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.parser.ImportFormat
import com.omniflow.core.parser.RawTransaction
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RuleMatcherTest {
    @Test
    fun parseKeywordsSplitsCommonSeparatorsButKeepsSpacesInsideKeywords() {
        val parsed = RuleMatcher.parseKeywords("Apple Store, 星巴克、瑞幸；Manner;\n星巴克，  ")
        assertEquals(listOf("Apple Store", "星巴克", "瑞幸", "Manner"), parsed)
        assertEquals(
            "Apple Store、星巴克、瑞幸、Manner",
            RuleMatcher.normalizeConditionValue(
                RuleConditionType.COUNTERPARTY_CONTAINS,
                "Apple Store, 星巴克、瑞幸；Manner;\n星巴克",
            ),
        )
    }

    @Test
    fun counterpartyContainsMatchesOnlyCounterpartyWithOrSemanticsAndIgnoreCase() {
        val rule = rule(RuleConditionType.COUNTERPARTY_CONTAINS, "Apple Store、瑞幸咖啡")

        assertTrue(RuleMatcher.matches(rule, raw(counterparty = "apple store 三里屯", note = "电子产品")))
        assertTrue(RuleMatcher.matches(rule, raw(counterparty = "瑞幸咖啡（朝阳店）", note = "拿铁")))
        // 仅出现在备注里、商户名不匹配时不命中
        assertFalse(RuleMatcher.matches(rule, raw(counterparty = "个人转账", note = "帮买瑞幸咖啡")))
        assertFalse(RuleMatcher.matches(rule, raw(counterparty = null, note = "瑞幸咖啡")))
    }

    @Test
    fun noteContainsSplitsMultipleKeywordsAndMatchesAny() {
        val rule = rule(RuleConditionType.NOTE_CONTAINS, "星巴克、滴滴, 报销")

        assertTrue(RuleMatcher.matches(rule, raw(note = "滴滴出行 | 快车")))
        assertTrue(RuleMatcher.matches(rule, raw(note = "星巴克 | 美式")))
        assertTrue(RuleMatcher.matches(rule, raw(note = "差旅报销")))
        assertFalse(RuleMatcher.matches(rule, raw(note = "超市购物")))
        assertFalse(RuleMatcher.matches(rule(RuleConditionType.NOTE_CONTAINS, "、、、 , "), raw(note = "星巴克")))
    }

    @Test
    fun typeAndSourceConditionsMatchExactValues() {
        assertTrue(
            RuleMatcher.matches(
                rule(RuleConditionType.TRANSACTION_TYPE, TransactionType.INCOME.name),
                raw(type = TransactionType.INCOME),
            ),
        )
        assertFalse(
            RuleMatcher.matches(
                rule(RuleConditionType.TRANSACTION_TYPE, TransactionType.INCOME.name),
                raw(type = TransactionType.EXPENSE),
            ),
        )
        assertTrue(
            RuleMatcher.matches(
                rule(RuleConditionType.TRANSACTION_SOURCE, TransactionSource.WECHAT.name),
                raw(format = ImportFormat.WECHAT),
            ),
        )
        assertFalse(
            RuleMatcher.matches(
                rule(RuleConditionType.TRANSACTION_SOURCE, TransactionSource.WECHAT.name),
                raw(format = ImportFormat.ALIPAY),
            ),
        )
    }

    private fun rule(type: RuleConditionType, value: String) = Rule(
        id = "rule-1",
        ledgerId = "ledger-1",
        name = "测试规则",
        conditionType = type,
        conditionValue = value,
        actionType = RuleActionType.EXCLUDE,
        actionValue = "",
        priority = 0,
    )

    private fun raw(
        format: ImportFormat = ImportFormat.ALIPAY,
        type: TransactionType? = TransactionType.EXPENSE,
        counterparty: String? = "默认商户",
        note: String? = "默认备注",
    ) = RawTransaction(
        format = format,
        occurredAt = Instant.parse("2026-06-01T00:00:00Z"),
        amount = Money(1000),
        type = type,
        isExcluded = false,
        accountName = null,
        note = note,
        externalId = null,
        sourceCategory = null,
        counterparty = counterparty,
    )
}
