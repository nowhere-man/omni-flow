package com.omniflow.core.data.sync

import com.omniflow.core.data.local.LedgerCovers
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.model.BackupRecord
import com.omniflow.core.domain.model.LedgerCoverSpec
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private const val BACKUP_VERSION = 5
private const val EMBEDDED_COVER = "data:image/jpeg;base64,"

class SqlDelightBackupStore(
    private val database: OmniFlowDatabase,
    private val covers: LedgerCovers,
    private val aiSettings: AiSettingsBackup,
) : BackupStore {
    override suspend fun create(deviceId: String, backupId: String, createdAtMillis: Long): BackupRecord = withContext(Dispatchers.IO) {
        val queries = database.backupQueries
        val payload = database.transactionWithResult {
            buildString {
                append("{\"version\":$BACKUP_VERSION,\"aiSettings\":")
                append(aiSettings.exportSettings())
                section("ledgers", queries.allLedgersForBackup()) {
                    val custom = LedgerCoverSpec.parse(it.cover_key) as? LedgerCoverSpec.Custom
                    val cover = custom?.let { spec ->
                        EMBEDDED_COVER + Base64.getEncoder().encodeToString(covers.read(spec))
                    } ?: it.cover_key
                    row(it.id, it.name, cover, it.created_at, it.updated_at)
                }
                section("accounts", queries.allAccountsForBackup()) {
                    row(
                        it.id, it.name, it.type, it.icon_key, it.note, it.balance_minor,
                        it.include_in_total_assets, it.created_at, it.updated_at,
                        it.credit_limit_minor, it.available_limit_minor, it.profit_loss_minor, it.owner_role,
                        it.sort_order,
                    )
                }
                section("categories", queries.allCategoriesForBackup()) {
                    row(
                        it.id, it.ledger_id, it.parent_id, it.name, it.icon_key, it.type,
                        it.created_at, it.updated_at, it.sort_order,
                    )
                }
                section("tags", queries.allTagsForBackup()) {
                    row(
                        it.id, it.ledger_id, it.name, it.created_at, it.updated_at,
                    )
                }
                section("transactionTags", queries.allTransactionTagsForBackup()) {
                    row(
                        it.transaction_id, it.tag_id,
                    )
                }
                section("transactions", queries.allTransactionsForBackup()) {
                    row(
                        it.id, it.ledger_id, it.account_id, it.category_id, it.amount_minor, it.type,
                        it.occurred_at, it.note, it.is_excluded, it.external_source, it.external_id,
                        it.created_at, it.updated_at,
                    )
                }
                section("imports", queries.allImportsForBackup()) {
                    row(it.transaction_id, it.merchant_order, it.related_source, it.exclusion_reason,
                        it.rule_name, it.duplicate_of, it.sync_balance)
                }
                section("rules", queries.allRulesForBackup()) {
                    row(
                        it.id, it.ledger_id, it.name, it.condition_type, it.condition_value, it.action_type,
                        it.action_value, it.priority, it.created_at, it.updated_at,
                    )
                }
                section("categoryMemories", queries.allCategoryMemoriesForBackup()) {
                    row(
                        it.ledger_id, it.memory_key, it.category_id, it.updated_at,
                    )
                }
                section("budgets", queries.allBudgetsForBackup()) {
                    row(
                        it.id, it.ledger_id, it.category_id, it.amount_minor,
                        it.created_at, it.updated_at,
                    )
                }
                section("reminders", queries.allRemindersForBackup()) {
                    row(
                        it.id, it.type, it.name, it.amount_minor, it.schedule_kind, it.schedule_value,
                        it.paused, it.created_at, it.updated_at,
                    )
                }
                section("appPreferences", queries.allAppPreferencesForBackup()) {
                    row(
                        it.key, it.value_, it.updated_at,
                    )
                }
                section("reconciliationEntries", queries.allReconciliationEntriesForBackup()) {
                    row(
                        it.id, it.account_id, it.period, it.date, it.credit_limit_minor, it.available_limit_minor,
                        it.debt_minor, it.deposit_minor, it.investment_minor, it.profit_loss_minor,
                        it.owner_role, it.created_at,
                    )
                }
                section("monthlyReconciliationMetas", queries.allMonthlyReconciliationMetasForBackup()) {
                    row(
                        it.period, it.role_incomes_json, it.notes,
                        it.created_at, it.updated_at,
                    )
                }
                section("accountRoles", queries.allAccountRolesForBackup()) {
                    row(
                        it.id, it.name, it.sort_order, it.created_at, it.updated_at,
                    )
                }
                append('}')
            }
        }
        BackupRecord(deviceId, backupId, Instant.fromEpochMilliseconds(createdAtMillis), payload)
    }

    override suspend fun restore(backup: BackupRecord) = withContext(Dispatchers.IO) {
        val root = try {
            Json.parseToJsonElement(backup.payload).jsonObject
        } catch (_: IllegalArgumentException) {
            error("备份格式损坏")
        }
        require(root["version"] == JsonPrimitive(BACKUP_VERSION)) { "不支持的备份版本" }
        val settings = requireNotNull(root["aiSettings"] as? JsonObject) { "备份缺少 AI 配置" }
        REQUIRED_SECTIONS.forEach { name ->
            require(root[name] is JsonArray) { "备份缺少数据段：$name" }
        }
        val queries = database.backupQueries
        database.transaction {
            queries.clearReconciliationEntries()
            queries.clearMonthlyReconciliationMetas()
            queries.clearBudgets()
            queries.clearTransactionTags()
            queries.clearTransactions()
            queries.clearCategoryMemories()
            queries.clearRules()
            queries.clearTags()
            queries.clearCategories()
            queries.clearAccounts()
            queries.clearLedgers()
            queries.clearReminders()
            queries.clearAppPreferences()
            queries.clearAccountRoles()

            root.rows("ledgers").forEach { values ->
                val key = values.nullableText(2)
                val cover = if (key?.startsWith(EMBEDDED_COVER) == true) {
                    val bytes = Base64.getDecoder().decode(key.removePrefix(EMBEDDED_COVER))
                    require(bytes.isNotEmpty()) { "备份缺少账本封面" }
                    // 写入新文件，事务回滚时只删除本次创建的文件。
                    covers.write { it.write(bytes) }.also { newKey ->
                        afterRollback { covers.delete(newKey) }
                    }
                } else key
                database.ledgerQueries.insertLedger(values.text(0), values.text(1), cover, values.long(3), values.long(4))
            }
            root.rows("accounts").forEach { values ->
                database.accountQueries.insertAccount(
                    id = values.text(0),
                    name = values.text(1),
                    type = values.text(2),
                    icon_key = values.text(3),
                    note = values.nullableText(4),
                    balance_minor = values.long(5),
                    credit_limit_minor = values.long(9),
                    available_limit_minor = values.nullableLong(10),
                    profit_loss_minor = values.long(11),
                    owner_role = values.text(12),
                    include_in_total_assets = values.long(6),
                    sort_order = values.long(13),
                    created_at = values.long(7),
                    updated_at = values.long(8),
                )
            }
            root.rows("categories").forEach { values ->
                queries.restoreCategory(
                    values.text(0), values.text(1), values.nullableText(2), values.text(3), values.nullableText(4),
                    values.text(5), values.long(8),
                    values.long(6), values.long(7),
                )
            }
            root.rows("tags").forEach { values ->
                database.tagQueries.insertTag(
                    values.text(0), values.text(1), values.text(2), values.long(3), values.long(4),
                )
            }
            root.rows("rules").forEach { values ->
                database.ruleQueries.insertRule(
                    values.text(0), values.text(1), values.text(2), values.text(3), values.text(4), values.text(5),
                    values.text(6), values.long(7), values.long(8), values.long(9),
                )
            }
            root.rows("transactions").forEach { values ->
                database.transactionQueries.insertTransaction(
                    values.text(0), values.text(1), values.text(2), values.text(3), values.long(4), values.text(5),
                    values.long(6), values.nullableText(7), values.long(8), values.nullableText(9), values.nullableText(10),
                    values.long(11), values.long(12),
                )
            }
            root.rows("imports").forEach { values ->
                database.transactionQueries.saveImport(
                    values.text(0), values.nullableText(1), values.nullableText(2), values.nullableText(3),
                    values.nullableText(4), values.nullableText(5), values.long(6),
                )
            }
            root.rows("transactionTags").forEach { values ->
                database.tagQueries.insertTransactionTag(values.text(0), values.text(1))
            }
            root.rows("categoryMemories").forEach { values ->
                queries.restoreCategoryMemory(values.text(0), values.text(1), values.text(2), values.long(3))
            }
            root.rows("budgets").forEach { values ->
                database.budgetQueries.insertBudget(
                    values.text(0), values.text(1), values.nullableText(2), values.long(3),
                    values.long(4), values.long(5),
                )
            }
            root.rows("reminders").forEach { values ->
                database.reminderQueries.insertReminder(
                    values.text(0), values.text(1), values.text(2), values.nullableLong(3), values.text(4), values.text(5),
                    values.long(6), values.long(7), values.long(8),
                )
            }
            root.rows("appPreferences").forEach { values ->
                queries.restoreAppPreference(values.text(0), values.text(1), values.long(2))
            }
            root.rows("reconciliationEntries").forEach { values ->
                queries.restoreReconciliationEntry(
                    id = values.text(0),
                    account_id = values.text(1),
                    period = values.text(2),
                    date = values.long(3),
                    credit_limit_minor = values.long(4),
                    available_limit_minor = values.nullableLong(5),
                    debt_minor = values.long(6),
                    deposit_minor = values.long(7),
                    investment_minor = values.long(8),
                    profit_loss_minor = values.long(9),
                    owner_role = values.text(10),
                    created_at = values.long(11),
                )
            }
            root.rows("monthlyReconciliationMetas").forEach { values ->
                queries.restoreMonthlyReconciliationMeta(
                    period = values.text(0),
                    role_incomes_json = values.text(1),
                    notes = values.text(2),
                    created_at = values.long(3),
                    updated_at = values.long(4),
                )
            }
            root.rows("accountRoles").forEach { values ->
                database.accountRoleQueries.insertRole(
                    id = values.text(0),
                    name = values.text(1),
                    sort_order = values.long(2),
                    created_at = values.long(3),
                    updated_at = values.long(4),
                )
            }
            val previous = aiSettings.exportSettings()
            afterRollback { aiSettings.restoreSettings(previous) }
            aiSettings.restoreSettings(settings.toString())
        }
    }
}

private fun <T : Any> StringBuilder.section(
    name: String,
    query: app.cash.sqldelight.Query<T>,
    encode: (T) -> JsonArray,
) {
    append(",\"").append(name).append("\":[")
    var first = true
    query.execute { cursor ->
        while (cursor.next().value) {
            if (!first) append(',')
            append(encode(query.mapper(cursor)))
            first = false
        }
        app.cash.sqldelight.db.QueryResult.Unit
    }
    append(']')
}

private fun row(vararg values: Any?): JsonArray = JsonArray(values.map { value -> when (value) {
    null -> JsonNull
    is String -> JsonPrimitive(value)
    is Long -> JsonPrimitive(value)
    is Int -> JsonPrimitive(value)
    is Boolean -> JsonPrimitive(value)
    else -> error("不支持的备份字段类型")
} })

private fun JsonObject.rows(name: String) = getValue(name).jsonArray.asSequence().map { it.jsonArray }
private fun JsonArray.text(index: Int): String = get(index).jsonPrimitive.content
private fun JsonArray.long(index: Int): Long = text(index).toLong()
private fun JsonArray.nullableText(index: Int): String? = get(index).takeUnless { it is JsonNull }?.jsonPrimitive?.content
private fun JsonArray.nullableLong(index: Int): Long? = nullableText(index)?.toLong()

private val REQUIRED_SECTIONS = listOf(
    "ledgers",
    "accounts",
    "categories",
    "tags",
    "transactionTags",
    "transactions",
    "imports",
    "rules",
    "categoryMemories",
    "budgets",
    "reminders",
    "appPreferences",
    "reconciliationEntries",
    "monthlyReconciliationMetas",
    "accountRoles",
)
