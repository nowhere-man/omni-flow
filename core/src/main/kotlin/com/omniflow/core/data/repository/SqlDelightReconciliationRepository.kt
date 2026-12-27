package com.omniflow.core.data.repository

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.omniflow.core.db.Monthly_reconciliation_meta
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.db.Reconciliation_entry
import com.omniflow.core.domain.model.AccountRole
import com.omniflow.core.domain.model.Money
import com.omniflow.core.domain.model.MonthlyReconciliationMeta
import com.omniflow.core.domain.model.ReconciliationEntry
import com.omniflow.core.domain.model.RoleId
import com.omniflow.core.domain.repository.ReconciliationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

class SqlDelightReconciliationRepository(
    private val database: OmniFlowDatabase,
    private val now: () -> Instant = { Clock.System.now() },
) : ReconciliationRepository {
    private val json: Json = Json
    override suspend fun recordEntry(entry: ReconciliationEntry) {
        database.transaction {
            database.reconciliationQueries.deleteEntriesForPeriodAccount(
                period = entry.period,
                account_id = entry.accountId,
            )
            database.reconciliationQueries.insertEntry(
                id = entry.id,
                account_id = entry.accountId,
                period = entry.period,
                date = entry.date.toEpochMilliseconds(),
                credit_limit_minor = entry.creditLimit.minor,
                available_limit_minor = entry.availableLimit?.minor,
                debt_minor = entry.debt.minor,
                deposit_minor = entry.deposit.minor,
                investment_minor = entry.investment.minor,
                profit_loss_minor = entry.profitLoss.minor,
                owner_role = AccountRole.normalizeId(entry.ownerRole),
                created_at = entry.createdAt.toEpochMilliseconds(),
            )
        }
    }

    override suspend fun entriesForPeriod(period: String): List<ReconciliationEntry> =
        database.reconciliationQueries.entriesForPeriod(period).executeAsList().map(::toDomainEntry)

    override suspend fun allDistinctPeriods(): List<String> =
        database.reconciliationQueries.allDistinctPeriods().executeAsList()

    override suspend fun allEntries(): List<ReconciliationEntry> =
        database.reconciliationQueries.allEntries().executeAsList().map(::toDomainEntry)

    override fun observeAllEntries(): Flow<List<ReconciliationEntry>> =
        database.reconciliationQueries.allEntries()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.map(::toDomainEntry) }

    override suspend fun upsertMeta(meta: MonthlyReconciliationMeta) {
        val timestamp = now().toEpochMilliseconds()
        val nonZero = meta.roleIncomes.filterValues { it.minor != 0L }
        val encodedJson = JsonObject(
            nonZero.mapValues { (_, amount) -> JsonPrimitive(amount.minor) },
        ).toString()
        database.reconciliationQueries.upsertMeta(
            period = meta.period,
            role_incomes_json = encodedJson,
            notes = meta.notes,
            created_at = timestamp,
            updated_at = timestamp,
        )
    }

    override suspend fun metaForPeriod(period: String): MonthlyReconciliationMeta? =
        database.reconciliationQueries.metaForPeriod(period).executeAsOneOrNull()?.let(::toDomainMeta)

    override suspend fun allMetas(): List<MonthlyReconciliationMeta> =
        database.reconciliationQueries.allMetas().executeAsList().map(::toDomainMeta)

    override fun observeAllMetas(): Flow<List<MonthlyReconciliationMeta>> =
        database.reconciliationQueries.allMetas()
            .asFlow()
            .mapToList(Dispatchers.Default)
            .map { rows -> rows.map(::toDomainMeta) }

    private fun toDomainEntry(row: Reconciliation_entry): ReconciliationEntry = ReconciliationEntry(
        id = row.id,
        accountId = row.account_id,
        period = row.period,
        date = Instant.fromEpochMilliseconds(row.date),
        creditLimit = Money(row.credit_limit_minor),
        availableLimit = row.available_limit_minor?.let(::Money),
        debt = Money(row.debt_minor),
        deposit = Money(row.deposit_minor),
        investment = Money(row.investment_minor),
        profitLoss = Money(row.profit_loss_minor),
        ownerRole = AccountRole.normalizeId(row.owner_role),
        createdAt = Instant.fromEpochMilliseconds(row.created_at),
    )

    private fun toDomainMeta(row: Monthly_reconciliation_meta): MonthlyReconciliationMeta = MonthlyReconciliationMeta(
        period = row.period,
        roleIncomes = decodeRoleIncomes(row.role_incomes_json),
        notes = row.notes,
        updatedAt = Instant.fromEpochMilliseconds(row.updated_at),
    )

    private fun decodeRoleIncomes(rawJson: String): Map<RoleId, Money> {
        if (rawJson.isBlank()) return emptyMap()
        val obj = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyMap()
        return buildMap {
            obj.forEach { (key, value) ->
                val minor = value.jsonPrimitive.longOrNull ?: return@forEach
                if (minor != 0L) {
                    put(AccountRole.normalizeId(key), Money(minor))
                }
            }
        }
    }
}
