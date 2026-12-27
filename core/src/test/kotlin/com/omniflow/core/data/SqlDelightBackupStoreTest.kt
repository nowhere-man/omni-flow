package com.omniflow.core.data

import com.omniflow.core.data.local.LedgerCovers
import com.omniflow.core.data.local.createJvmDatabase
import com.omniflow.core.data.sync.AiSettingsBackup
import com.omniflow.core.data.sync.SqlDelightBackupStore
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.model.LedgerCoverSpec
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class SqlDelightBackupStoreTest {
    @Test
    fun restoresCompleteBusinessDataAndPreferences() = runBlocking {
        val database = createJvmDatabase()
        database.ledgerQueries.insertLedger("ledger", "日常", null, 1, 1)
        database.accountQueries.insertAccount("account", "现金", "CASH", "banknote", null, null, 500, 0, null, 0, "HUSBAND", 1, 7, 1, 1)
        database.categoryQueries.insertCategory("category", "ledger", null, "餐饮", "utensils", "EXPENSE", 1, 1)
        database.categoryQueries.updatePrimaryCategorySortOrder(3, 2, "category", "ledger", "EXPENSE")
        database.tagQueries.insertTag("tag", "ledger", "工作", 1, 1)
        database.transactionQueries.insertTransaction(
            "transaction", "ledger", "account", "category", 100, "EXPENSE", 1_000,
            "午餐", 0, null, null, 1, 1,
        )
        database.tagQueries.insertTransactionTag("transaction", "tag")
        database.reminderQueries.insertReminder(
            "reminder", "SUBSCRIPTION", "会员", null, "MONTHLY", "10,,,", 0, 1, 1,
        )
        database.appPreferenceQueries.upsertPreference("appearance_mode", "DARK", 1)
        database.budgetQueries.insertBudget("budget", "ledger", "category", 100, 1, 1)
        database.ruleQueries.insertRule("rule", "ledger", "test", "NOTE_CONTAINS", "abc", "SET_CATEGORY", "category", 0, 1, 1)
        database.categoryMemoryQueries.upsertCategoryMemory("ledger", "abc", "category", 1)
        database.accountRoleQueries.insertRole("HUSBAND", "test", 0, 1, 1)
        database.reconciliationQueries.insertEntry("e", "account", "2026-01", 1, 0, null, 0, 500, 0, 0, "HUSBAND", 1)
        database.reconciliationQueries.upsertMeta("2026-01", """{"HUSBAND":1}""", "test-note", 1, 1)
        val store = database.testBackupStore()
        val backup = store.create("device", "backup", 2)

        database.backupQueries.clearReconciliationEntries()
        database.backupQueries.clearMonthlyReconciliationMetas()
        database.backupQueries.clearAccountRoles()
        database.backupQueries.clearRules()
        database.backupQueries.clearBudgets()
        database.backupQueries.clearCategoryMemories()
        database.backupQueries.clearTransactionTags()
        database.backupQueries.clearTransactions()
        database.backupQueries.clearTags()
        database.backupQueries.clearCategories()
        database.backupQueries.clearAccounts()
        database.backupQueries.clearLedgers()
        database.backupQueries.clearReminders()
        database.backupQueries.clearAppPreferences()

        store.restore(backup)
        assertEquals(backup.payload, store.create("device", "roundtrip", 3).payload)

        assertEquals("日常", database.ledgerQueries.activeLedgers().executeAsOne().name)
        assertEquals(500L, database.accountQueries.activeAccounts().executeAsOne().balance_minor)
        assertEquals(7L, database.accountQueries.activeAccounts().executeAsOne().sort_order)
        assertEquals("tag", database.tagQueries.tagsForTransaction("transaction").executeAsOne())
        assertEquals("会员", database.reminderQueries.activeReminders().executeAsOne().name)
        assertEquals("DARK", database.appPreferenceQueries.preference("appearance_mode").executeAsOne())
        assertEquals(3L, database.categoryQueries.activeCategory("category").executeAsOne().sort_order)
    }

    @Test
    fun failedRestoreRollsBackAllTables() = runBlocking {
        val database = createJvmDatabase()
        database.ledgerQueries.insertLedger("ledger", "test", null, 1, 1)
        database.tagQueries.insertTag("tag", "ledger", "tag", 1, 1)
        val store = database.testBackupStore()
        val backup = store.create("device", "backup", 2)
        val broken = backup.copy(payload = backup.payload.replace("\"tag\",\"ledger\"", "\"tag\",\"missing\""))
        assertFailsWith<java.sql.SQLException> { store.restore(broken) }
        assertEquals(backup.payload, store.create("device", "after", 3).payload)
    }

    @Test
    fun rejectsIncompleteBackupWithoutClearingLocalData() = runBlocking {
        val database = createJvmDatabase()
        database.ledgerQueries.insertLedger("ledger", "日常", null, 1, 1)
        val store = database.testBackupStore()

        assertFailsWith<IllegalArgumentException> {
            store.restore(
                com.omniflow.core.domain.model.BackupRecord(
                    deviceId = "device",
                    backupId = "broken",
                    createdAt = kotlinx.datetime.Instant.fromEpochMilliseconds(1),
                    payload = JsonObject(mapOf("version" to JsonPrimitive(3))).toString(),
                ),
            )
        }

        assertEquals("日常", database.ledgerQueries.activeLedgers().executeAsOne().name)
    }

    @Test
    fun freshInstallRestoresOnlyReferencedCoversAndPortableSettings() = runBlocking {
        val dir = Files.createTempDirectory("backup-covers").toFile()
        try {
            val source = createJvmDatabase()
            val covers = LedgerCovers(dir.resolve("source"))
            val image = byteArrayOf(1, 42, -1, 0, 10)
            val key = covers.write { it.write(image) }
            covers.write { it.write("unused-cover".encodeToByteArray()) }
            source.ledgerQueries.insertLedger("custom", "custom", key, 1, 2)
            source.ledgerQueries.insertLedger("default", "default", "preset:daily:dots:books", 3, 4)
            source.syncMetaQueries.upsertSyncMeta("active_destination", "test-destination", 1)
            source.syncMetaQueries.upsertSyncMeta("retention", "10", 1)
            source.appPreferenceQueries.upsertPreference("user_name", "test-profile", 1)
            val settings = TestAiSettings("""{"enabled":true,"providers":[{"apiKey":"synthetic-key"}]}""")
            val snapshot = SqlDelightBackupStore(source, covers, settings).create("old", "id", 1)
            assertFalse("test-destination" in snapshot.payload)
            assertFalse("retention" in snapshot.payload)
            assertFalse(key in snapshot.payload)
            assertFalse("unused-cover" in snapshot.payload)
            assertTrue("synthetic-key" in snapshot.payload)

            val fresh = createJvmDatabase()
            fresh.syncMetaQueries.upsertSyncMeta("retention", "3", 2)
            val restored = LedgerCovers(dir.resolve("new"))
            val local = TestAiSettings()
            val target = SqlDelightBackupStore(fresh, restored, local)
            target.restore(snapshot)
            assertEquals(snapshot.payload, target.create("new", "id", 2).payload)
            val ledgers = fresh.ledgerQueries.activeLedgers().executeAsList().associateBy { it.id }
            val newKey = LedgerCoverSpec.parse(ledgers.getValue("custom").cover_key) as LedgerCoverSpec.Custom
            assertContentEquals(image, restored.read(newKey))
            assertEquals(1, dir.resolve("new").list()!!.size)
            assertEquals("preset:daily:dots:books", ledgers.getValue("default").cover_key)
            assertEquals("test-profile", fresh.appPreferenceQueries.preference("user_name").executeAsOne())
            assertEquals(settings.json, local.json)
            assertEquals("3", fresh.syncMetaQueries.syncMeta("retention").executeAsOne())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun failedSettingsRestoreRollsBackDatabaseAndNewCoverFiles() = runBlocking {
        val dir = Files.createTempDirectory("failed-restore").toFile()
        try {
            val db = createJvmDatabase()
            val covers = LedgerCovers(dir)
            val original = covers.write { it.write(42) }
            db.ledgerQueries.insertLedger("original", "test", original, 1, 1)
            val settings = TestAiSettings("""{"enabled":true}""")
            val store = SqlDelightBackupStore(db, covers, settings)
            val backup = store.create("test", "id", 1)
            db.ledgerQueries.insertLedger("after", "test", null, 2, 2)
            settings.json = "{}"
            settings.failNext = true
            assertFailsWith<IllegalStateException> { store.restore(backup) }
            assertEquals("{}", settings.json)
            assertEquals(2, db.ledgerQueries.activeLedgers().executeAsList().size)
            assertEquals(listOf(original.removePrefix("custom:")), dir.list()!!.toList())
        } finally {
            dir.deleteRecursively()
        }
    }
}

internal fun OmniFlowDatabase.testBackupStore() = SqlDelightBackupStore(
    this,
    LedgerCovers(Files.createTempDirectory("backup-covers").toFile().apply { deleteOnExit() }),
    TestAiSettings(),
)

private class TestAiSettings(var json: String = "{}") : AiSettingsBackup {
    var failNext = false
    override fun exportSettings() = json
    override fun restoreSettings(json: String) {
        this.json = json
        if (failNext) {
            failNext = false
            error("save failed")
        }
    }
}
