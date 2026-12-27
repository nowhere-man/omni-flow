package com.omniflow.core.data.repository

import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.model.AppPreferenceKey
import com.omniflow.core.domain.model.Ledger
import com.omniflow.core.domain.model.LedgerId
import com.omniflow.core.domain.model.SystemDefaults
import com.omniflow.core.domain.repository.LedgerRepository
import com.omniflow.core.domain.util.UuidGenerator
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

class SqlDelightLedgerRepository(
    private val database: OmniFlowDatabase,
    private val ids: UuidGenerator = UuidGenerator(),
    private val now: () -> Instant = { Clock.System.now() },
) : LedgerRepository {
    override suspend fun create(ledger: Ledger) {
        require(ledger.name.isNotBlank()) { "账本名称不能为空" }
        val timestamp = now().toEpochMilliseconds()
        database.transaction {
            database.ledgerQueries.insertLedger(
                id = ledger.id,
                name = ledger.name.trim(),
                cover_key = ledger.coverKey,
                created_at = timestamp,
                updated_at = timestamp,
            )
            SystemDefaults.categoryTemplates.forEach { category ->
                database.categoryQueries.insertCategory(
                    id = ids.next(),
                    ledger_id = ledger.id,
                    parent_id = null,
                    name = category.name,
                    icon_key = category.iconKey,
                    type = category.type.name,
                    created_at = timestamp,
                    updated_at = timestamp,
                )
            }
        }
    }

    override suspend fun update(ledger: Ledger) {
        require(ledger.name.isNotBlank()) { "账本名称不能为空" }
        val changed = database.ledgerQueries.updateLedger(
            name = ledger.name.trim(),
            cover_key = ledger.coverKey,
            updated_at = now().toEpochMilliseconds(),
            id = ledger.id,
        ).value
        require(changed == 1L) { "账本不存在或已删除" }
    }

    override suspend fun delete(ledgerId: LedgerId) {
        val timestamp = now().toEpochMilliseconds()
        database.transaction {
            database.transactionQueries.accountBalanceDeltasForLedger(ledgerId).executeAsList().forEach { row ->
                val delta = -row.balance_delta
                if (delta != 0L) {
                    database.accountQueries.updateBalance(delta, timestamp, row.account_id)
                }
            }
            with(database.ledgerQueries) {
                deleteLinksForLedger(ledgerId)
                deleteTransactionsForLedger(ledgerId)
                deleteMemoriesForLedger(ledgerId)
                deleteRulesForLedger(ledgerId)
                deleteTagsForLedger(ledgerId)
                database.budgetQueries.deleteBudgetsForLedger(ledgerId)
                deleteCategoriesForLedger(ledgerId)
                deleteLedger(ledgerId)
            }
            with(database.appPreferenceQueries) {
                deleteMatchingPreference(AppPreferenceKey.DefaultLedgerId, ledgerId)
                deleteMatchingPreference(AppPreferenceKey.HomeLedgerScope, "ledger:$ledgerId")
                deleteMatchingPreference(AppPreferenceKey.AnalyticsLedgerScope, "ledger:$ledgerId")
            }
        }
    }

    override suspend fun setDefaultLedgerId(ledgerId: LedgerId?) {
        if (ledgerId == null) {
            database.appPreferenceQueries.deletePreference(AppPreferenceKey.DefaultLedgerId)
            return
        }

        require(database.ledgerQueries.activeLedgerId(ledgerId).executeAsOneOrNull() != null) {
            "默认账本不存在或已删除"
        }
        database.appPreferenceQueries.upsertPreference(
            key = AppPreferenceKey.DefaultLedgerId,
            value = ledgerId,
            updated_at = now().toEpochMilliseconds(),
        )
    }
}
