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
    val csvContent: String,
    val exportedCount: Int,
    val totalExpenseMinor: Long,
    val totalIncomeMinor: Long,
    val previewRows: List<CsvExportPreviewRow>,
)
