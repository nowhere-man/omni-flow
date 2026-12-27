package com.omniflow.core.domain.model

data class CsvExportRequest(
    val ledgerIds: Set<String> = emptySet(),
    val dateRange: DateRange? = null,
    val type: TransactionType? = null,
)

data class CsvExportPreviewRow(
    val id: String,
    val occurredAtText: String,
    val ledgerName: String,
    val type: TransactionType,
    val categoryName: String,
    val accountName: String,
    val amountMinor: Long,
    val tags: String,
    val note: String,
)

data class CsvExportResult(
    val totalExpenseMinor: Long,
    val totalIncomeMinor: Long,
    val previewRows: List<CsvExportPreviewRow>,
) {
    val exportedCount: Int get() = previewRows.size

    fun writeTo(out: Appendable) {
        out.append("\uFEFF时间,账本,收支类型,分类,账户,金额,标签,备注\n")
        for (row in previewRows) {
            out.append(escapeCsv(row.occurredAtText)).append(',')
            out.append(escapeCsv(row.ledgerName)).append(',')
            out.append(if (row.type == TransactionType.INCOME) "收入" else "支出").append(',')
            out.append(escapeCsv(row.categoryName)).append(',')
            out.append(escapeCsv(row.accountName)).append(',')
            out.append(formatAmount(row.amountMinor)).append(',')
            out.append(escapeCsv(row.tags)).append(',')
            out.append(escapeCsv(row.note)).append('\n')
        }
    }
}

internal fun escapeCsv(value: String): String {
    return if (value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')) {
        "\"" + value.replace("\"", "\"\"") + "\""
    } else {
        value
    }
}

private fun formatAmount(minor: Long): String {
    val absolute = kotlin.math.abs(minor)
    val sign = if (minor < 0) "-" else ""
    return "$sign${absolute / 100}.${(absolute % 100).toString().padStart(2, '0')}"
}
