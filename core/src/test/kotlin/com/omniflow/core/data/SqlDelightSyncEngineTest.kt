package com.omniflow.core.data

import com.omniflow.core.data.local.createJvmDatabase
import com.omniflow.core.data.sync.SqlDelightSyncEngine
import com.omniflow.core.data.sync.SyncAdapter
import com.omniflow.core.domain.model.BackupRecord
import com.omniflow.core.domain.model.RemoteBackupMeta
import com.omniflow.core.domain.model.SyncConfig
import com.omniflow.core.domain.model.SyncOperation
import com.omniflow.core.domain.model.SyncPhase
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield

class SqlDelightSyncEngineTest {
    private val config = SyncConfig(1)
    private val db = createJvmDatabase()
    private val remote = MemorySyncAdapter()

    private fun CoroutineScope.engine(delay: Long = 10) =
        SqlDelightSyncEngine(
            db, db.testBackupStore(), remote,
            debounceMillis = delay, scope = this,
        )

    private suspend fun CoroutineScope.drain() {
        coroutineContext[Job]!!.children.toList().joinAll()
    }

    private suspend fun original(): RemoteBackupMeta {
        val original = createJvmDatabase()
        original.ledgerQueries.insertLedger("original", "test", null, 1, 1)
        remote.uploadBackup(original.testBackupStore().create("other", "only", 1))
        return remote.files.keys.single()
    }

    @Test
    fun localEditsDoNotCreateMetadataBeforeWebDavIsConfigured() = runBlocking {
        val engine = engine()
        db.ledgerQueries.insertLedger("local", "test", null, 1, 1)
        engine.onAiSettingsChanged()
        drain()
        assertTrue(db.syncMetaQueries.allSyncMeta().executeAsList().isEmpty())
        assertEquals(0, remote.uploads)
    }

    @Test
    fun firstConnectionNeverReplacesAnExistingSnapshotWithSampleData() = runBlocking {
        val previous = original()
        val engine = engine()
        engine.configure(config).getOrThrow()
        assertEquals(listOf(previous), engine.observeSyncState().value.backups)
        db.ledgerQueries.insertLedger("sample", "sample", null, 1, 1)
        drain()
        assertTrue(engine.observeSyncState().value.awaitingChoice)
        assertTrue(engine.syncNow().isFailure)
        val restarted = engine()
        drain()
        assertTrue(restarted.observeSyncState().value.awaitingChoice)
        assertEquals(listOf(previous), remote.files.keys.toList())
        assertEquals(1, remote.uploads)
    }

    @Test
    fun restoreReplacesSampleDataWithoutUploadingAndPreservesLocalConfig() = runBlocking {
        val previous = original()
        val engine = engine()
        db.ledgerQueries.insertLedger("sample", "sample", null, 1, 1)
        engine.configure(config).getOrThrow()
        engine.restore(previous).getOrThrow()
        drain()
        assertEquals("original", db.ledgerQueries.activeLedgers().executeAsOne().id)
        val state = engine.observeSyncState().value
        assertEquals(SyncOperation.RESTORE, state.operation)
        assertEquals(SyncPhase.SUCCESS, state.phase)
        assertFalse(state.awaitingChoice)
        assertEquals(config, state.config)
        assertEquals(1, remote.uploads)
        assertEquals(null, db.syncMetaQueries.syncMeta("pending").executeAsOneOrNull())
    }

    @Test
    fun roleChangesTriggerOneAutomaticBackupAcrossSuspension() = runBlocking {
        val engine = engine()
        engine.configure(config).getOrThrow()
        db.accountRoleQueries.insertRole("test", "test", 1, 1, 1)
        db.accountRoleQueries.updateRoleName("updated", 2, "test")
        withTimeout(3000) { engine.observeSyncState().first { it.phase == SyncPhase.SUCCESS } }
        assertEquals(1, remote.uploads)
        assertTrue("updated" in remote.files.values.single().payload)
    }

    @Test
    fun explicitLocalChoiceKeepsOtherDevicesAndVerifiesBeforePruning() = runBlocking {
        val previous = original()
        val engine = engine()
        engine.configure(config).getOrThrow()
        engine.syncNow(useLocalData = true).getOrThrow()
        val verified = remote.files.keys.single { it != previous }
        remote.corrupt = true
        assertTrue(engine.syncNow().isFailure)
        assertEquals(SyncPhase.ERROR, engine.observeSyncState().value.phase)
        assertTrue(verified in remote.files && previous in remote.files)
        assertEquals(0, remote.deletes)
        remote.corrupt = false
        engine.syncNow().getOrThrow()
        assertTrue(previous in remote.files)
        assertFalse(verified in remote.files)
        assertEquals(2, remote.files.size)
    }

    @Test
    fun missingUploadedFileInListingPreventsPruning() = runBlocking {
        val engine = engine()
        engine.configure(config).getOrThrow()
        engine.syncNow().getOrThrow()
        remote.hideLast = true
        assertTrue(engine.syncNow().isFailure)
        assertEquals(0, remote.deletes)
    }

    @Test
    fun interruptedDebounceIsRetriedOnceOnRestart() = runBlocking {
        val process = CoroutineScope(Job())
        val engine = process.engine(delay = 60_000)
        engine.configure(config).getOrThrow()
        engine.syncNow().getOrThrow()
        db.ledgerQueries.insertLedger("pending-ledger", "test", null, 1, 1)
        process.cancel()
        assertEquals("1", db.syncMetaQueries.syncMeta("pending").executeAsOne())
        val restarted = engine()
        withTimeout(3000) { restarted.observeSyncState().first { it.phase == SyncPhase.SUCCESS } }
        assertTrue("pending-ledger" in remote.files.values.single().payload)
        engine()
        drain()
        assertEquals(2, remote.uploads)
    }

    @Test
    fun changesDuringUploadAreIncludedInTheNextBackup() = runBlocking {
        val engine = engine()
        engine.configure(config).getOrThrow()
        remote.afterUpload = { db.ledgerQueries.insertLedger("later", "test", null, 1, 1) }
        engine.syncNow().getOrThrow()
        drain()
        assertEquals(2, remote.uploads)
        assertTrue("later" in remote.files.values.single().payload)
    }

    @Test
    fun destinationChangePausesAndFailedListingDoesNotEnableUploads() = runBlocking {
        val engine = engine()
        engine.configure(config).getOrThrow()
        engine.syncNow().getOrThrow()
        remote.listError = IllegalStateException("offline")
        assertTrue(engine.configure(config) { remote.destinationId = "new" }.isFailure)
        assertTrue(engine.observeSyncState().value.awaitingChoice)
        engine.onAiSettingsChanged()
        drain()
        assertEquals(1, remote.uploads)
        remote.listError = CancellationException("cancelled")
        assertFailsWith<CancellationException> { engine.refreshBackups() }
        Unit
    }

    private class MemorySyncAdapter : SyncAdapter {
        override var destinationId = "remote"
        val files = mutableMapOf<RemoteBackupMeta, BackupRecord>()
        var listError: Exception? = null
        var afterUpload: (() -> Unit)? = null
        var uploads = 0
        var deletes = 0
        var corrupt = false
        var hideLast = false

        override suspend fun listBackups(): Result<List<RemoteBackupMeta>> {
            listError?.let { throw it }
            return Result.success(files.keys.toList().dropLast(if (hideLast) 1 else 0))
        }

        override suspend fun uploadBackup(backup: BackupRecord): Result<Unit> {
            yield()
            uploads++
            files[backup.meta] = backup
            afterUpload?.invoke()
            afterUpload = null
            return Result.success(Unit)
        }

        override suspend fun downloadBackup(meta: RemoteBackupMeta) = runCatching {
            val record = files.getValue(meta)
            if (corrupt) record.copy(payload = "{}") else record
        }

        override suspend fun deleteBackup(meta: RemoteBackupMeta): Result<Unit> {
            deletes++
            files.remove(meta)
            return Result.success(Unit)
        }
    }
}
