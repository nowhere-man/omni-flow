package com.omniflow.core.data.repository

import com.omniflow.core.domain.model.ImportMatch
import com.omniflow.core.domain.model.TransactionType
import com.omniflow.core.domain.model.TransactionSource
import com.omniflow.core.domain.model.RoleId
import com.omniflow.core.domain.model.relatedSource
import com.omniflow.core.domain.model.orderKey
import com.omniflow.core.domain.model.billReason
import com.omniflow.core.db.DuplicateCandidates
import kotlin.math.abs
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

internal const val PAYMENT_WINDOW_MS = 3 * 60 * 1000L

class SqlDelightTransactionDedupeRepository(
    private val database: OmniFlowDatabase,
) : TransactionDedupeRepository {
    override suspend fun check(
        ledgerId: LedgerId,
        items: List<RawTransaction>,
        ownerRoles: List<RoleId?>,
    ): List<ImportMatch> {
        if (items.isEmpty()) return emptyList()
        val queries = database.transactionQueries
        require(ownerRoles.size == items.size)
        val existing = items.groupBy { it.format.transactionSource?.name }.mapValues { (source, rows) ->
            rows.mapNotNull { it.externalId }.distinct().chunked(SQL_BATCH_SIZE)
                .flatMap { queries.existingExternalIds(source, it).executeAsList() }
                .mapNotNullTo(mutableSetOf()) { it.external_id }
        }
        val windows = items.map(::window)
        val candidates = queries.duplicateCandidates(ledgerId, windows.minOf { it.first }, windows.maxOf { it.last } + 1)
            .executeAsList().groupBy { it.amount_minor }
        val matches = items.mapIndexed { index, raw ->
            val source = raw.format.transactionSource?.name
            if (source != null && raw.externalId != null && !existing.getValue(source).add(raw.externalId)) {
                return@mapIndexed ImportMatch(ImportDuplicateStatus.CONFIRMED)
            }
            if (raw.type == null || raw.billReason != null || raw.amount.minor <= 0) return@mapIndexed none
            val rows = candidates[raw.amount.minor] ?: return@mapIndexed none
            findMatch(raw, ownerRoles[index], rows, windows[index])
        }
        // 多条新流水指向同一笔旧流水时，不能让文件排序决定哪条被排除。
        val claims = matches.filter { it.status == ImportDuplicateStatus.CROSS_PLATFORM }
            .groupingBy { it.transactionId }.eachCount()
        return matches.map {
            if (it.status == ImportDuplicateStatus.CROSS_PLATFORM && claims[it.transactionId] != 1) suspected else it
        }
    }

    private fun findMatch(
        raw: RawTransaction,
        owner: RoleId?,
        rows: List<DuplicateCandidates>,
        range: LongRange,
    ): ImportMatch {
        val start = rows.binarySearch { if (it.occurred_at < range.first) -1 else 1 }.inv()
        val source = raw.format.transactionSource
        val note = normalize(raw.note)
        val order = raw.orderKey
        val related = raw.relatedSource
        var maybe = none
        val strong = mutableListOf<ImportMatch>()
        val sameOrder = mutableListOf<ImportMatch>()
        for (i in start until rows.size) {
            val row = rows[i]
            if (row.occurred_at > range.last) break
            if (row.type != raw.type?.name || row.is_excluded != 0L) continue
            if (owner != null && row.owner_role != owner) continue
            val other = row.external_source?.let(TransactionSource::valueOf)
            val platformPair = (source in shops && other in wallets) || (other in shops && source in wallets)
            val near = abs(row.occurred_at - raw.occurredAt.toEpochMilliseconds()) <= PAYMENT_WINDOW_MS
            val orderMatches = order != null && order == row.merchant_order
            val channelsMatch = related == other && row.related_source == source?.name
            val channelConflict = (related != null && related != other) ||
                (row.related_source != null && row.related_source != source?.name)
            if (platformPair && near && raw.type == TransactionType.EXPENSE) {
                val conflict = order != null && row.merchant_order != null && !orderMatches
                if (row.linked_id == null && owner != null && !channelConflict && !conflict && (orderMatches || channelsMatch)) {
                    val match = ImportMatch(ImportDuplicateStatus.CROSS_PLATFORM, row.id, other, row.category_id, owner)
                    if (orderMatches) sameOrder.add(match) else strong.add(match)
                } else {
                    maybe = suspected
                }
            } else if (notesMatch(note, normalize(row.note))) {
                maybe = suspected
            }
        }
        val best = sameOrder.ifEmpty { strong }
        return when (best.size) {
            0 -> maybe
            1 -> best.single()
            else -> suspected
        }
    }

    private companion object {
        val shops = setOf(TransactionSource.JD, TransactionSource.MEITUAN)
        val wallets = setOf(TransactionSource.WECHAT, TransactionSource.ALIPAY)
        val none = ImportMatch(ImportDuplicateStatus.NONE)
        val suspected = ImportMatch(ImportDuplicateStatus.SUSPECTED)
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
        first.isEmpty() || second.isEmpty() -> false
        first == second -> true
        minOf(first.length, second.length) < 4 -> false
        else -> first.contains(second) || second.contains(first)
    }
}
