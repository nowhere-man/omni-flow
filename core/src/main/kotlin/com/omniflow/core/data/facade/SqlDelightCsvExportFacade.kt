package com.omniflow.core.data.facade

import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.facade.CsvExportFacade
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.CsvExportPreviewRow
import com.omniflow.core.domain.model.CsvExportRequest
import com.omniflow.core.domain.model.CsvExportResult
import com.omniflow.core.domain.model.TransactionType
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class SqlDelightCsvExportFacade(
    private val database: OmniFlowDatabase,
    private val timeZone: TimeZone = AppTimeZone,
) : CsvExportFacade {
    override suspend fun export(request: CsvExportRequest): Result<CsvExportResult> = runCatching {
        val queries = database.backupQueries
        val transactions = queries.allTransactionsForBackup().executeAsList()
            .filter { it.deleted_at == null }
            .filter { request.ledgerIds.isEmpty() || it.ledger_id in request.ledgerIds }
            .filter { request.type == null || it.type == request.type.name }
            .filter { row ->
                request.dateRange?.let { range ->
                    row.occurred_at >= range.startInclusive.toEpochMilliseconds() &&
                        row.occurred_at < range.endExclusive.toEpochMilliseconds()
                } ?: true
            }
            .sortedByDescending { it.occurred_at }

        val transactionIds = transactions.mapTo(mutableSetOf()) { it.id }
        val ledgersById = queries.allLedgersForBackup().executeAsList().associate { it.id to it.name }
        val accountsById = queries.allAccountsForBackup().executeAsList().associate { it.id to it.name }
        val categoriesById = queries.allCategoriesForBackup().executeAsList().associate { it.id to it.name }
        val tagsById = queries.allTagsForBackup().executeAsList().associate { it.id to it.name }
        val tagsByTransaction = queries.allTransactionTagsForBackup().executeAsList()
            .filter { it.transaction_id in transactionIds }
            .groupBy { it.transaction_id }

        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append("时间,账本,收支类型,分类,账户,金额,标签,备注\n")

        var totalExpenseMinor = 0L
        var totalIncomeMinor = 0L
        val previewRows = ArrayList<CsvExportPreviewRow>(transactions.size)

        for (row in transactions) {
            val type = when (row.type) {
                TransactionType.INCOME.name -> TransactionType.INCOME
                else -> TransactionType.EXPENSE
            }
            if (type == TransactionType.INCOME) {
                totalIncomeMinor += row.amount_minor
            } else {
                totalExpenseMinor += row.amount_minor
            }

            val timeText = formatEpochMillis(row.occurred_at, timeZone)
            val ledgerName = ledgersById[row.ledger_id].orEmpty()
            val typeLabel = if (type == TransactionType.INCOME) "收入" else "支出"
            val categoryName = categoriesById[row.category_id].orEmpty()
            val accountName = accountsById[row.account_id].orEmpty()
            val amountText = formatAmount(row.amount_minor)
            val tagsText = tagsByTransaction[row.id].orEmpty()
                .mapNotNull { tagsById[it.tag_id] }
                .joinToString(";")
            val note = row.note.orEmpty()

            sb.append(escapeCsv(timeText)).append(',')
            sb.append(escapeCsv(ledgerName)).append(',')
            sb.append(escapeCsv(typeLabel)).append(',')
            sb.append(escapeCsv(categoryName)).append(',')
            sb.append(escapeCsv(accountName)).append(',')
            sb.append(escapeCsv(amountText)).append(',')
            sb.append(escapeCsv(tagsText)).append(',')
            sb.append(escapeCsv(note)).append('\n')

            previewRows.add(
                CsvExportPreviewRow(
                    id = row.id,
                    occurredAtText = timeText,
                    ledgerName = ledgerName,
                    type = type,
                    categoryName = categoryName,
                    accountName = accountName,
                    amountMinor = row.amount_minor,
                    tags = tagsText,
                    note = note,
                ),
            )
        }

        CsvExportResult(
            csvContent = sb.toString(),
            exportedCount = transactions.size,
            totalExpenseMinor = totalExpenseMinor,
            totalIncomeMinor = totalIncomeMinor,
            previewRows = previewRows,
        )
    }

    internal companion object {
        fun escapeCsv(value: String): String {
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

        private fun formatEpochMillis(epochMillis: Long, timeZone: TimeZone): String {
            val local = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(timeZone)
            val month = local.monthNumber.toString().padStart(2, '0')
            val day = local.dayOfMonth.toString().padStart(2, '0')
            val hour = local.hour.toString().padStart(2, '0')
            val min = local.minute.toString().padStart(2, '0')
            val sec = local.second.toString().padStart(2, '0')
            return "${local.year}-$month-$day $hour:$min:$sec"
        }
    }
}
