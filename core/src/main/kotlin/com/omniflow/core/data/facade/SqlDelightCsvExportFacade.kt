package com.omniflow.core.data.facade

import com.omniflow.core.data.local.databaseResult
import com.omniflow.core.data.local.forEachTaggedRow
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
    override suspend fun export(request: CsvExportRequest): Result<CsvExportResult> = databaseResult {
        val singleLedgerFilter = request.ledgerIds.singleOrNull()
        val transactions = database.transactionQueries.csvExportTransactions(
            start_inclusive = request.dateRange?.startInclusive?.toEpochMilliseconds() ?: Long.MIN_VALUE,
            end_exclusive = request.dateRange?.endExclusive?.toEpochMilliseconds() ?: Long.MAX_VALUE,
            type_filter = request.type?.name,
            ledger_filter = singleLedgerFilter,
        )
        var totalExpenseMinor = 0L
        var totalIncomeMinor = 0L
        val previewRows = mutableListOf<CsvExportPreviewRow>()
        database.forEachTaggedRow(transactions, { it.id }) { row, tags ->
            if (request.ledgerIds.size > 1 && row.ledger_id !in request.ledgerIds) return@forEachTaggedRow
            val type = TransactionType.valueOf(row.type)
            if (type == TransactionType.INCOME) {
                totalIncomeMinor += row.amount_minor
            } else {
                totalExpenseMinor += row.amount_minor
            }

            previewRows.add(
                CsvExportPreviewRow(
                    id = row.id,
                    occurredAtText = formatEpochMillis(row.occurred_at, timeZone),
                    ledgerName = row.ledger_name,
                    type = type,
                    categoryName = row.category_name,
                    accountName = row.account_name,
                    amountMinor = row.amount_minor,
                    tags = tags.joinToString(";") { it.name },
                    note = row.note.orEmpty(),
                ),
            )
        }

        CsvExportResult(
            totalExpenseMinor = totalExpenseMinor,
            totalIncomeMinor = totalIncomeMinor,
            previewRows = previewRows,
        )
    }

    private companion object {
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
