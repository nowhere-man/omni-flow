package com.omniflow.core.data.repository

import com.omniflow.core.domain.model.ImportMatch
import com.omniflow.core.domain.model.ImportPreviewItem
import com.omniflow.core.domain.model.ImportReasonKind
import com.omniflow.core.domain.model.trustedOrder
import com.omniflow.core.domain.model.inactiveReasons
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
    override fun check(
        ledgerId: LedgerId,
        items: List<ImportPreviewItem>,
    ): List<ImportMatch> {
        if (items.isEmpty()) return emptyList()
        val queries = database.transactionQueries
        val records = items.map { it.raw }
        val existing = records.groupBy { it.format.transactionSource?.name }.mapValues { (source, rows) ->
            rows.mapNotNull { it.externalId }.distinct().chunked(SQL_BATCH_SIZE)
                .flatMap { queries.existingExternalIds(source, it).executeAsList() }
                .groupBy({ it.external_id }, { it.merchant_order })
        }
        val alreadySaved = records.indices.filterTo(mutableSetOf()) { index ->
            val raw = records[index]
            val id = raw.externalId ?: return@filterTo false
            val existingOrders = existing[raw.format.transactionSource?.name]?.get(id) ?: return@filterTo false
            val order = raw.orderKey
            existingOrders.any { sameOrUnknownOrder(it, order) }
        }
        val skips = fileSkips(records, alreadySaved)
        val windows = records.map(::window)
        val candidates = queries.duplicateCandidates(ledgerId, windows.minOf { it.first }, windows.maxOf { it.last } + 1)
            .executeAsList().groupBy { it.amount_minor }
        val matches = items.mapIndexed { index, item ->
            val raw = item.raw
            if (index in alreadySaved) return@mapIndexed ImportMatch(ImportDuplicateStatus.CONFIRMED)
            val skip = skips[index]
            if (skip != null && !item.skipOverridden) return@mapIndexed none.copy(fileSkip = skip)
            if (raw.type == null || raw.type != item.type || raw.billReason != null || raw.amount.minor <= 0 ||
                item.isSkipped || (item.exclusionOverridden && !item.isExcluded)) return@mapIndexed none
            val rows = candidates[raw.amount.minor] ?: return@mapIndexed none
            findMatch(raw, item.matchOwnerRole, rows, windows[index])
        }
        // 同一原单仅接受唯一最强证据，避免由文件顺序决定排除哪笔。
        val winners = matches.indices.filter { matches[it].status == ImportDuplicateStatus.CROSS_PLATFORM }
            .groupBy { matches[it].transactionId }.values.mapNotNullTo(mutableSetOf()) { claims ->
                claims.filter { matches[it].exactOrder }.ifEmpty { claims }.singleOrNull()
            }
        return matches.mapIndexed { index, match ->
            if (match.status == ImportDuplicateStatus.CROSS_PLATFORM && index !in winners) suspected else match
        }
    }

    private fun sameOrUnknownOrder(first: String?, second: String?): Boolean =
        first == null || second == null || first == second

    private fun fileSkips(records: List<RawTransaction>, existing: Set<Int>): Map<Int, ImportReasonKind> {
        val skips = mutableMapOf<Int, ImportReasonKind>()
        val fresh = records.indices.filterNot { it in existing }
        val active = fresh.filter { index ->
            val row = records[index]
            row.externalId != null && row.type != null && row.amount.minor > 0 &&
                row.billReason !in inactiveReasons && row.billReason != ImportReasonKind.REFUNDED
        }
        active.groupBy { records[it].format to records[it].externalId }.values.forEach { group ->
            if (group.size < 2) return@forEach
            val conflicts = group.filter { index ->
                val order = records[index].orderKey
                group.any { other -> other != index && sameOrUnknownOrder(order, records[other].orderKey) }
            }
            if (conflicts.size < 2) return@forEach
            val identical = conflicts.all { records[it] == records[conflicts.first()] }
            val marked = if (identical) conflicts.drop(1) else conflicts
            marked.forEach { skips[it] = ImportReasonKind.FILE_DUPLICATE }
        }
        // 只抵消本文件中一一对应的全额退款，原单已入账时仍需记入退款。
        fresh.filter { it !in skips && records[it].trustedOrder != null }
            .groupBy { Triple(records[it].format, records[it].trustedOrder, records[it].amount) }
            .values.forEach { group ->
                if (group.size != 2) return@forEach
                val purchase = group.singleOrNull {
                    records[it].type == TransactionType.EXPENSE && records[it].billReason == ImportReasonKind.REFUNDED
                } ?: return@forEach
                val refund = group.singleOrNull {
                    records[it].type == TransactionType.INCOME && records[it].billReason == ImportReasonKind.REFUND
                } ?: return@forEach
                if (records[purchase].externalId != records[refund].externalId) skips[refund] = ImportReasonKind.REFUND
            }
        // 微信全额退款的收入单会生成新商户单号：仅在同文件内按金额配对到全额退款支出时抵消，避免误吞跨期退款。
        val fullRefundExpenses = fresh.filter {
            records[it].type == TransactionType.EXPENSE && records[it].billReason == ImportReasonKind.REFUNDED
        }.groupBy { records[it].format to records[it].amount }.mapValues { it.value.toMutableList() }
        fresh.filter {
            it !in skips && records[it].type == TransactionType.INCOME && records[it].billReason == ImportReasonKind.REFUNDED
        }.forEach { index ->
            val pool = fullRefundExpenses[records[index].format to records[index].amount]
            if (!pool.isNullOrEmpty()) {
                pool.removeAt(0)
                skips[index] = ImportReasonKind.REFUNDED
            }
        }
        // 支付宝异额「退款成功」对应同订单号的「交易成功」支出，细分标记为部分退款。
        val activeExpenseByOrder = fresh.filter {
            records[it].type == TransactionType.EXPENSE && records[it].billReason == null && records[it].trustedOrder != null
        }.groupBy { records[it].format to records[it].trustedOrder }
        fresh.filter {
            it !in skips && records[it].type == null && records[it].isExcluded &&
                records[it].billReason == ImportReasonKind.REFUND && records[it].trustedOrder != null &&
                records[it].amount.minor > 0
        }.forEach { index ->
            val refund = records[index]
            val originals = activeExpenseByOrder[refund.format to refund.trustedOrder].orEmpty()
            if (originals.any { records[it].amount != refund.amount }) {
                skips[index] = ImportReasonKind.PARTIAL_REFUND
            }
        }
        return skips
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
        val trustedOrder = raw.trustedOrder
        val related = raw.relatedSource
        var maybe = none
        val strong = mutableListOf<ImportMatch>()
        val sameOrder = mutableListOf<ImportMatch>()
        for (i in start until rows.size) {
            val row = rows[i]
            if (row.occurred_at > range.last) break
            if (row.type != raw.type?.name) continue
            if (owner != null && row.owner_role != owner) continue
            val other = row.external_source?.let(TransactionSource::valueOf)
            val platformPair = (source in shops && other in wallets) || (other in shops && source in wallets)
            val near = abs(row.occurred_at - raw.occurredAt.toEpochMilliseconds()) <= PAYMENT_WINDOW_MS
            val orderMatches = trustedOrder != null && trustedOrder == row.merchant_order
            val channelsMatch = related == other && row.related_source == source?.name
            val channelConflict = (related != null && related != other) ||
                (row.related_source != null && row.related_source != source?.name)
            if (platformPair && near && raw.type == TransactionType.EXPENSE) {
                val conflict = order != null && row.merchant_order != null && order != row.merchant_order
                if (row.linked_id == null && owner != null && !channelConflict && !conflict && (orderMatches || channelsMatch)) {
                    val match = ImportMatch(
                        ImportDuplicateStatus.CROSS_PLATFORM, row.id, other, row.category_id, exactOrder = orderMatches,
                    )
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
