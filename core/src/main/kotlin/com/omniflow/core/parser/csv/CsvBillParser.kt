package com.omniflow.core.parser.csv

import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.parser.ImportFormat
import com.omniflow.core.parser.RawTransaction
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant

class CsvBillParser {
    fun parse(format: ImportFormat, text: String): Result<List<RawTransaction>> = runCatching {
        when (format) {
            ImportFormat.ALIPAY -> parseAlipay(text)
            ImportFormat.JD -> parseJd(text)
            ImportFormat.MEITUAN -> parseMeituan(text)
            else -> error("该文件格式不是 CSV 账单")
        }
    }

    private fun parseAlipay(text: String): List<RawTransaction> {
        val table = CsvTableParser.tableAfterHeader(text, "交易时间")
        return table.rows.map { row ->
            val direction = table.value(row, "收/支")
            val accountName = table.value(row, "收/付款方式")
            val sourceCategory = table.value(row, "交易分类")
            val tradeStatus = table.value(row, "交易状态")?.takeUnless { it == "/" }
            val familyCardExpense = isAlipayFamilyCardExpense(
                direction = direction,
                accountName = accountName,
                sourceCategory = sourceCategory,
                tradeStatus = tradeStatus,
            )
            RawTransaction(
                format = ImportFormat.ALIPAY,
                occurredAt = parseDateTime(table.value(row, "交易时间") ?: error("缺少交易时间")),
                amount = parseMoney(table.value(row, "金额") ?: error("缺少金额")),
                type = if (familyCardExpense) TransactionType.EXPENSE else transactionType(direction),
                isExcluded = if (familyCardExpense) false else isNeutralDirection(direction),
                accountName = accountName,
                note = joinNote(
                    table.value(row, "交易对方"),
                    table.value(row, "商品说明"),
                    table.value(row, "备注"),
                ),
                externalId = table.value(row, "交易订单号")?.takeUnless { it == "/" },
                merchantOrder = table.value(row, "商家订单号") ?: table.value(row, "商户订单号"),
                sourceCategory = sourceCategory,
                counterparty = table.value(row, "交易对方"),
                tradeStatus = tradeStatus,
            )
        }
    }

    private fun parseJd(text: String): List<RawTransaction> {
        val table = CsvTableParser.tableAfterHeader(text, "交易时间")
        return table.rows.map { row ->
            val direction = table.value(row, "收/支")
            val amountRaw = table.value(row, "金额") ?: error("缺少金额")
            RawTransaction(
                format = ImportFormat.JD,
                occurredAt = parseDateTime(table.value(row, "交易时间") ?: error("缺少交易时间")),
                amount = parseMoney(amountRaw),
                type = transactionType(direction),
                isExcluded = isNeutralDirection(direction),
                accountName = table.value(row, "收/付款方式"),
                note = joinNote(
                    table.value(row, "商户名称"),
                    table.value(row, "交易说明"),
                    table.value(row, "备注"),
                ),
                externalId = table.value(row, "交易订单号")?.takeUnless { it == "/" },
                merchantOrder = table.value(row, "商家订单号") ?: table.value(row, "商户订单号"),
                sourceCategory = table.value(row, "交易分类"),
                counterparty = table.value(row, "商户名称"),
                tradeStatus = table.value(row, "交易状态")?.takeUnless { it == "/" },
                refundedAmount = parsePartialRefundAmount(amountRaw),
            )
        }
    }

    private fun parseMeituan(text: String): List<RawTransaction> {
        val table = CsvTableParser.tableAfterHeader(text, "交易创建时间")
        return table.rows.map { row ->
            val direction = table.value(row, "收/支")
            val tradeType = table.value(row, "交易类型")?.takeUnless { it == "/" }
            RawTransaction(
                format = ImportFormat.MEITUAN,
                occurredAt = parseDateTime(
                    table.value(row, "交易成功时间") ?: table.value(row, "交易创建时间") ?: error("缺少交易时间"),
                ),
                amount = parseMoney(table.value(row, "实付金额") ?: error("缺少实付金额")),
                type = transactionType(direction),
                isExcluded = isNeutralDirection(direction),
                accountName = table.value(row, "支付方式"),
                note = joinNote(table.value(row, "订单标题"), table.value(row, "备注")),
                externalId = table.value(row, "交易单号")?.takeUnless { it == "/" },
                merchantOrder = table.value(row, "商家单号")
                    ?: table.value(row, "商家订单号")
                    ?: table.value(row, "商户单号"),
                sourceCategory = tradeType,
                counterparty = table.value(row, "订单标题"),
                tradeStatus = (
                    table.value(row, "交易状态")
                        ?: table.value(row, "订单状态")
                        ?: tradeType?.takeIf { it == "退款" }
                    )?.takeUnless { it == "/" },
            )
        }
    }

    private fun isNeutralDirection(direction: String?): Boolean =
        direction == "不计收支" || direction == "中性交易"

    /**
     * 支付宝持卡人账单中的亲情卡消费会标为「不计收支」，但属于真实消费明细；
     * 排除退款、关闭/失败、信用借还等非普通消费行后，默认按普通支出导入。
     */
    private fun isAlipayFamilyCardExpense(
        direction: String?,
        accountName: String?,
        sourceCategory: String?,
        tradeStatus: String?,
    ): Boolean {
        if (!isNeutralDirection(direction)) return false
        if (accountName?.contains("亲情卡") != true) return false
        val category = sourceCategory?.trim().orEmpty()
        if (category == "退款" || category == "信用借还") return false
        val status = tradeStatus?.trim().orEmpty()
        if (status in ALIPAY_NON_EXPENSE_STATUSES || status.startsWith("已退款")) return false
        return true
    }

    private fun transactionType(direction: String?): TransactionType? = when (direction) {
        "收入" -> TransactionType.INCOME
        "支出" -> TransactionType.EXPENSE
        "不计收支", "中性交易" -> null
        else -> error("无法识别收支类型：${direction.orEmpty()}")
    }

    private fun parseDateTime(value: String): Instant {
        val parts = value.trim().split(' ')
        val date = parts.first().split('-').map(String::toInt)
        val time = parts.getOrElse(1) { "00:00:00" }.split(':').map(String::toInt)
        return LocalDateTime(
            year = date[0],
            monthNumber = date[1],
            dayOfMonth = date[2],
            hour = time[0],
            minute = time[1],
            second = time.getOrElse(2) { 0 },
        ).toInstant(AppTimeZone)
    }

    private fun parseMoney(value: String): Money {
        val cleaned = value.trim().replace(TRAILING_AMOUNT_NOTE, "")
        return Money.parseOrNull(cleaned) ?: error("金额格式有误：$value")
    }

    private fun parsePartialRefundAmount(value: String): Money? {
        val match = PARTIAL_REFUND_NOTE.find(value.trim()) ?: return null
        return Money.parseOrNull(match.groupValues[1])?.takeIf { it.minor > 0L }
    }

    private fun joinNote(vararg values: String?): String? = values
        .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty)?.takeUnless { value -> value == "/" } }
        .distinct()
        .joinToString(" | ")
        .takeIf(String::isNotEmpty)

    private companion object {
        val TRAILING_AMOUNT_NOTE = Regex("\\s*[\\(（][^\\)）]*[\\)）]\\s*$")
        val PARTIAL_REFUND_NOTE = Regex("[\\(（]已退款\\s*¥?\\s*([\\d,]+(?:\\.\\d{1,2})?)\\s*[\\)）]")
        val ALIPAY_NON_EXPENSE_STATUSES = setOf(
            "退款成功", "退款", "已全额退款", "全额退款", "对方已退还",
            "交易关闭", "已关闭", "订单关闭", "已取消",
            "支付失败", "交易失败", "解冻成功",
        )
    }
}
