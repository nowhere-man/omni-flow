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
            RawTransaction(
                format = ImportFormat.ALIPAY,
                occurredAt = parseDateTime(table.value(row, "交易时间") ?: error("缺少交易时间")),
                amount = parseMoney(table.value(row, "金额") ?: error("缺少金额")),
                type = transactionType(direction),
                isExcluded = isNeutralDirection(direction),
                accountName = table.value(row, "收/付款方式"),
                note = joinNote(
                    table.value(row, "交易对方"),
                    table.value(row, "商品说明"),
                    table.value(row, "备注"),
                ),
                externalId = table.value(row, "交易订单号")?.takeUnless { it == "/" },
                merchantOrder = table.value(row, "商家订单号") ?: table.value(row, "商户订单号"),
                sourceCategory = table.value(row, "交易分类"),
                counterparty = table.value(row, "交易对方"),
                tradeStatus = table.value(row, "交易状态")?.takeUnless { it == "/" },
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
    }
}
