package com.omniflow.core.domain.model

import com.omniflow.core.parser.ImportFormat
import com.omniflow.core.parser.RawTransaction

internal val RawTransaction.orderKey: String?
    get() = merchantOrder?.trim()?.takeIf { key ->
        key.any { it.isLetterOrDigit() && it != '0' } &&
            !key.equals("null", ignoreCase = true)
    }

/** 只使用账单原始字段，用户修改备注不改变匹配依据。 */
internal val RawTransaction.relatedSource: TransactionSource?
    get() = when (format) {
        ImportFormat.JD, ImportFormat.MEITUAN -> when {
            accountName?.contains("微信") == true -> TransactionSource.WECHAT
            accountName?.contains("支付宝") == true -> TransactionSource.ALIPAY
            else -> null
        }
        ImportFormat.WECHAT, ImportFormat.ALIPAY -> when {
            counterparty?.contains("京东") == true -> TransactionSource.JD
            counterparty?.contains("美团") == true -> TransactionSource.MEITUAN
            else -> null
        }
        else -> null
    }

internal val RawTransaction.trustedOrder: String? get() = orderKey?.takeIf { it.length >= 4 }

private val RawTransaction.isCardRepayment: Boolean
    get() {
        val fields = listOfNotNull(sourceCategory, counterparty, note)
        if (fields.any { "手续费" in it || "服务费" in it }) return false
        return fields.any { field ->
            field.split(" | ").any { it.startsWith("信用卡还款") || it.startsWith("还信用卡") }
        }
    }

internal val inactiveReasons = setOf(ImportReasonKind.FAILED, ImportReasonKind.CLOSED, ImportReasonKind.REFUNDED)
private val closedStatuses = setOf("交易关闭", "已关闭", "订单关闭", "已取消")

internal val RawTransaction.billReason: ImportReasonKind?
    get() = when {
        tradeStatus in closedStatuses -> ImportReasonKind.CLOSED
        tradeStatus == "支付失败" || tradeStatus == "交易失败" -> ImportReasonKind.FAILED
        tradeStatus == "已全额退款" || tradeStatus == "全额退款" -> ImportReasonKind.REFUNDED
        tradeStatus == "退款成功" -> ImportReasonKind.REFUND
        isCardRepayment -> ImportReasonKind.REPAYMENT
        isExcluded -> ImportReasonKind.NEUTRAL
        else -> null
    }

internal fun ImportPreviewItem.withMatch(updated: ImportMatch): ImportPreviewItem =
    if (match == updated) this else copy(match = updated).applyDecision(matchedRule)

internal fun ImportPreviewItem.applyDecision(rule: Rule?, force: Boolean = false): ImportPreviewItem {
    val bill = raw.billReason
    val fromRule = rule?.let { ImportReason(ImportReasonKind.RULE, ruleName = it.name) }
    val linked = match.status == ImportDuplicateStatus.CROSS_PLATFORM && type == raw.type
    val keepSkip = !isImportLocked && skipOverridden && !(force && rule?.actionType == RuleActionType.EXCLUDE)
    val keepExclusion = exclusionOverridden && !(force && rule?.actionType == RuleActionType.SET_EXCLUDED)
    val skip = when {
        duplicateStatus == ImportDuplicateStatus.CONFIRMED -> ImportReason(ImportReasonKind.EXISTING)
        raw.amount.minor <= 0 -> ImportReason(ImportReasonKind.ZERO_AMOUNT)
        match.fileSkip != null -> ImportReason(match.fileSkip)
        rule?.actionType == RuleActionType.EXCLUDE -> fromRule
        bill in inactiveReasons ||
            (raw.type == null && raw.isExcluded) -> bill?.let(::ImportReason)
        else -> null
    }
    val exclude = when {
        linked -> match.exclusion()
        rule?.actionType == RuleActionType.SET_EXCLUDED -> fromRule
        bill == ImportReasonKind.REPAYMENT || raw.isExcluded -> bill?.let(::ImportReason)
        else -> null
    }
    return copy(
        matchedRule = rule,
        skipReason = if (keepSkip) skipReason else skip,
        exclusionReason = when {
            !keepExclusion -> exclude
            exclusionReason == null -> null
            linked -> match.exclusion()
            exclusionReason.kind == ImportReasonKind.CROSS_PLATFORM -> ImportReason(ImportReasonKind.MANUAL)
            else -> exclusionReason
        },
        skipOverridden = keepSkip,
        exclusionOverridden = keepExclusion,
    )
}

private fun ImportMatch.exclusion() =
    ImportReason(ImportReasonKind.CROSS_PLATFORM, linkedId = transactionId, linkedSource = source)

fun ImportPreviewItem.withSelection(skip: Boolean, exclude: Boolean): ImportPreviewItem {
    val manual = ImportReason(ImportReasonKind.MANUAL)
    return copy(
        skipReason = if (skip) skipReason ?: manual else null,
        exclusionReason = when {
            !exclude -> null
            match.status == ImportDuplicateStatus.CROSS_PLATFORM -> match.exclusion()
            else -> exclusionReason ?: manual
        },
        skipOverridden = skipOverridden || skip != isSkipped,
        exclusionOverridden = exclusionOverridden || exclude != isExcluded,
    )
}

fun ImportPreviewItem.forOwnerAndType(owner: RoleId?, direction: TransactionType?): ImportPreviewItem {
    val invalid = duplicateStatus == ImportDuplicateStatus.CROSS_PLATFORM &&
        (owner != matchOwnerRole || direction != raw.type)
    return if (invalid) copy(
        match = ImportMatch(ImportDuplicateStatus.NONE),
        exclusionReason = exclusionReason?.takeUnless { it.kind == ImportReasonKind.CROSS_PLATFORM },
    ) else this
}

fun ImportPreviewItem.withSkipped(skip: Boolean): ImportPreviewItem {
    val restoringNeutral = isSkipped && !skip && raw.type == null && raw.isExcluded
    return withSelection(skip, exclude = isExcluded && !restoringNeutral)
}
