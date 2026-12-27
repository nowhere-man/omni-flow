package com.omniflow.core.data.repository

import com.omniflow.core.data.local.SQL_BATCH_SIZE
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.model.AppTimeZone
import com.omniflow.core.domain.model.ImportDuplicateStatus
import com.omniflow.core.domain.model.LedgerId
import com.omniflow.core.domain.repository.TransactionDedupeRepository
import com.omniflow.core.parser.ImportFormat
import com.omniflow.core.parser.RawTransaction
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

class SqlDelightTransactionDedupeRepository(
    private val database: OmniFlowDatabase,
) : TransactionDedupeRepository {
    override suspend fun check(ledgerId: LedgerId, items: List<RawTransaction>): List<ImportDuplicateStatus> {
        if (items.isEmpty()) return emptyList()
        val queries = database.transactionQueries
        val existing = items.groupBy { it.format.transactionSource?.name }.mapValues { (source, rows) ->
            rows.mapNotNull { it.externalId }.distinct().chunked(SQL_BATCH_SIZE)
                .flatMap { queries.existingExternalIds(source, it).executeAsList() }.mapNotNullTo(mutableSetOf()) { it.external_id }
        }
        val windows = items.map { window(it) }
        val candidates = queries.duplicateCandidates(ledgerId, windows.minOf { it.first }, windows.maxOf { it.last } + 1)
            .executeAsList().groupBy { it.amount_minor }
        return items.mapIndexed { index, raw ->
            val source = raw.format.transactionSource?.name
            if (source != null && raw.externalId != null && raw.externalId in existing.getValue(source)) {
                return@mapIndexed ImportDuplicateStatus.CONFIRMED
            }
            val matches = candidates[raw.amount.minor] ?: return@mapIndexed ImportDuplicateStatus.NONE
            val range = windows[index]
            val note = normalize(raw.note)
            val start = matches.binarySearch { if (it.occurred_at < range.first) -1 else 1 }.inv()
            for (i in start until matches.size) {
                if (matches[i].occurred_at > range.last) break
                if (notesMatch(note, normalize(matches[i].note))) return@mapIndexed ImportDuplicateStatus.SUSPECTED
            }
            ImportDuplicateStatus.NONE
        }
    }

    private fun window(raw: RawTransaction): LongRange {
        if (raw.format == ImportFormat.CCB || raw.format == ImportFormat.CMB) {
            val start = raw.occurredAt.toLocalDateTime(AppTimeZone).date.atStartOfDayIn(AppTimeZone).toEpochMilliseconds()
            return start until start + 86_400_000L
        }
        val instant = raw.occurredAt.toEpochMilliseconds()
        return (instant - 7_200_000L).coerceAtLeast(0)..(instant + 7_200_000L)
    }

    private fun normalize(value: String?): String = value.orEmpty()
        .lowercase()
        .filterNot(Char::isWhitespace)

    private fun notesMatch(first: String, second: String): Boolean = when {
        first == second -> true
        minOf(first.length, second.length) < 4 -> false
        else -> first.contains(second) || second.contains(first)
    }
}
