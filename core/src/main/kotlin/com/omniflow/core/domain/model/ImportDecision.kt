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
            note?.contains("京东") == true -> TransactionSource.JD
            note?.contains("美团") == true -> TransactionSource.MEITUAN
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

private val bankFormats = setOf(ImportFormat.CCB, ImportFormat.BOC, ImportFormat.CMB)
private val investmentKeywords = listOf(
    "投资理财", "余额宝", "零钱通", "小金库", "理财产品申购", "理财产品赎回",
    "基金上账", "基金下账", "朝朝宝转入", "朝朝宝转出", "银转证", "证转银",
)
private val transferKeywords = listOf(
    "零钱提现", "零钱充值", "经营账户提现", "账户存取",
    "数字人民币自动兑换", "数字人民币兑出", "数字人民币兑回",
)
private val creditBankKeywords = setOf("收回贷款本息", "还款")
private val reversalSources = setOf("冲补账处理")

private val RawTransaction.neutralReason: ImportReasonKind?
    get() {
        val sc = sourceCategory?.trim().orEmpty()
        val status = tradeStatus?.trim().orEmpty()
        val fields = listOfNotNull(sourceCategory, counterparty, note)
        val hasFee = fields.any { "手续费" in it || "服务费" in it }
        return when {
            status == "解冻成功" -> ImportReasonKind.CREDIT
            sc in reversalSources -> ImportReasonKind.REVERSAL
            !hasFee && format in bankFormats && sc in creditBankKeywords -> ImportReasonKind.CREDIT
            sc in transferKeywords || (isExcluded && fields.any { f -> transferKeywords.any(f::contains) }) ->
                ImportReasonKind.INTERNAL_TRANSFER
            isExcluded && format == ImportFormat.JD && sc == "余额" -> ImportReasonKind.INTERNAL_TRANSFER
            investmentKeywords.any { kw -> sc.contains(kw) || (isExcluded && fields.any { kw in it }) } ->
                ImportReasonKind.INVESTMENT
            !hasFee && isExcluded && (sc == "信用借还" || fields.any { "花呗" in it || "白条" in it }) ->
                ImportReasonKind.CREDIT
            isExcluded -> ImportReasonKind.NEUTRAL
            else -> null
        }
    }

internal val inactiveReasons = setOf(ImportReasonKind.FAILED, ImportReasonKind.CLOSED)
internal val neutralExcludeReasons = setOf(
    ImportReasonKind.REPAYMENT,
    ImportReasonKind.INVESTMENT,
    ImportReasonKind.INTERNAL_TRANSFER,
    ImportReasonKind.CREDIT,
    ImportReasonKind.REVERSAL,
)
private val closedStatuses = setOf("交易关闭", "已关闭", "订单关闭", "已取消")

val RawTransaction.billReason: ImportReasonKind?
    get() = when {
        tradeStatus in closedStatuses -> ImportReasonKind.CLOSED
        tradeStatus == "支付失败" || tradeStatus == "交易失败" -> ImportReasonKind.FAILED
        tradeStatus == "已全额退款" || tradeStatus == "全额退款" -> ImportReasonKind.REFUNDED
        tradeStatus?.startsWith("已退款") == true -> ImportReasonKind.PARTIAL_REFUND
        tradeStatus == "对方已退还" -> ImportReasonKind.REVERSAL
        tradeStatus == "退款成功" || tradeStatus == "退款" -> ImportReasonKind.REFUND
        isCardRepayment -> ImportReasonKind.REPAYMENT
        else -> neutralReason
    }

internal fun ImportPreviewItem.withMatch(updated: ImportMatch): ImportPreviewItem =
    if (match == updated) this else copy(match = updated).applyDecision(matchedRule)

internal fun ImportPreviewItem.applyDecision(rule: Rule?, force: Boolean = false): ImportPreviewItem {
    val bill = raw.billReason
    val fromRule = rule?.let { ImportReason(ImportReasonKind.RULE, ruleName = it.name) }
    val linked = match.status == ImportDuplicateStatus.CROSS_PLATFORM && type == raw.type
    val keepSkip = !isImportLocked && skipOverridden && !(force && rule?.actionType == RuleActionType.EXCLUDE)
    val keepExclusion = exclusionOverridden && !(force && rule?.actionType == RuleActionType.SET_EXCLUDED)
    val fullRefundSkip = bill == ImportReasonKind.REFUNDED &&
        (raw.type == TransactionType.EXPENSE || match.fileSkip == ImportReasonKind.REFUNDED)
    val skip = when {
        duplicateStatus == ImportDuplicateStatus.CONFIRMED -> ImportReason(ImportReasonKind.EXISTING)
        raw.amount.minor <= 0 -> ImportReason(ImportReasonKind.ZERO_AMOUNT)
        match.fileSkip != null -> ImportReason(match.fileSkip)
        rule?.actionType == RuleActionType.EXCLUDE -> fromRule
        bill in inactiveReasons || fullRefundSkip ||
            (raw.type == null && raw.isExcluded) -> bill?.let(::ImportReason)
        else -> null
    }
    val exclude = when {
        linked -> match.exclusion()
        rule?.actionType == RuleActionType.SET_EXCLUDED -> fromRule
        bill in neutralExcludeReasons || raw.isExcluded -> bill?.let(::ImportReason)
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
