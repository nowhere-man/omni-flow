package com.omniflow.android.ui

import com.omniflow.core.domain.model.ImportDuplicateStatus
import com.omniflow.core.domain.model.ImportPreviewItem
import com.omniflow.core.domain.model.ImportReason
import com.omniflow.core.domain.model.ImportReasonKind

internal fun ImportReason.label(): String = when (kind) {
    ImportReasonKind.EXISTING -> "已存在"
    ImportReasonKind.FILE_DUPLICATE -> "文件内交易号重复"
    ImportReasonKind.LINK_CHANGED -> "关联已变更，待核对"
    ImportReasonKind.ZERO_AMOUNT -> "零金额"
    ImportReasonKind.NEUTRAL -> "中性交易"
    ImportReasonKind.REFUNDED -> "已全额退款"
    ImportReasonKind.REFUND -> "退款成功"
    ImportReasonKind.CLOSED -> "交易关闭"
    ImportReasonKind.FAILED -> "交易失败"
    ImportReasonKind.REPAYMENT -> "信用卡还款"
    ImportReasonKind.RULE -> "规则"
    ImportReasonKind.MANUAL -> "手动"
    ImportReasonKind.CROSS_PLATFORM -> linkedSource?.let { "${it.displayName()}已记" } ?: "原交易已删除"
}

internal fun ImportPreviewItem.statusLabel(): String? {
    skipReason?.let { return if (it.kind == ImportReasonKind.EXISTING) it.label() else "已跳过 · ${it.label()}" }
    exclusionReason?.let { return "不计收支 · ${it.label()}" }
    return if (duplicateStatus == ImportDuplicateStatus.SUSPECTED) "疑似重复" else null
}
