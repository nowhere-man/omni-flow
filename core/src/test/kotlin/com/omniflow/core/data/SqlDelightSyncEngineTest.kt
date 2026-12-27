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
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlinx.datetime.Instant

class SqlDelightSyncEngineTest {
    private val config = SyncConfig(1)
    private val db = createJvmDatabase()
    private val remote = MemorySyncAdapter()

    private fun CoroutineScope.engine(clock: () -> Instant = { Instant.fromEpochMilliseconds(1_000) }) =
        SqlDelightSyncEngine(
            db, db.testBackupStore(), remote,
            now = clock, scope = this,
        )

    private suspend fun CoroutineScope.drain() {
        coroutineContext[Job]!!.children.toList().joinAll()
    }

    private suspend fun seedRemote(deviceId: String, backupId: String, createdAtMillis: Long): RemoteBackupMeta {
        val original = createJvmDatabase()
        original.ledgerQueries.insertLedger("original-$backupId", "test", null, 1, 1)
        val record = original.testBackupStore().create(deviceId, backupId, createdAtMillis)
        remote.uploadBackup(record)
        return record.meta
    }

    @Test
    fun localEditsNeverTriggerAutomaticBackupEvenAfterConfigured() = runBlocking {
        val engine = engine()
        db.ledgerQueries.insertLedger("before", "test", null, 1, 1)
        drain()
        assertEquals(0, remote.uploads)

        engine.configure(config).getOrThrow()
        db.ledgerQueries.insertLedger("after-config", "test", null, 1, 1)
        db.accountRoleQueries.insertRole("role-1", "test", 1, 1, 1)
        drain()
        assertEquals(0, remote.uploads, "仅允许手动备份，本机数据变更不能自动触发上传")

        engine.syncNow().getOrThrow()
        assertEquals(1, remote.uploads)
        db.ledgerQueries.insertLedger("after-manual", "test", null, 1, 1)
        drain()
        assertEquals(1, remote.uploads, "手动备份后继续编辑也不应自动上传")
    }

    @Test
    fun firstConnectionNeverReplacesAnExistingSnapshotWithoutExplicitChoice() = runBlocking {
        val previous = seedRemote("other", "only", 1)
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
        val previous = seedRemote("other", "only", 1)
        val engine = engine()
        db.ledgerQueries.insertLedger("sample", "sample", null, 1, 1)
        engine.configure(config).getOrThrow()
        engine.restore(previous).getOrThrow()
        drain()
        assertEquals("original-only", db.ledgerQueries.activeLedgers().executeAsOne().id)
        val state = engine.observeSyncState().value
        assertEquals(SyncOperation.RESTORE, state.operation)
        assertEquals(SyncPhase.SUCCESS, state.phase)
        assertFalse(state.awaitingChoice)
        assertEquals(config, state.config)
        assertEquals(1, remote.uploads)
    }

    @Test
    fun retentionPrunesOldestSnapshotsGloballyAcrossDevicesAfterVerification() = runBlocking {
        val oldest = seedRemote("device-a", "b1", 100)
        val second = seedRemote("device-b", "b2", 200)
        val third = seedRemote("device-a", "b3", 300)
        var clockMillis = 400L
        val engine = engine(clock = { Instant.fromEpochMilliseconds(clockMillis) })
        engine.configure(SyncConfig(3)).getOrThrow()

        // 校验失败时不得删除任何历史快照
        remote.corrupt = true
        assertTrue(engine.syncNow(useLocalData = true).isFailure)
        assertEquals(SyncPhase.ERROR, engine.observeSyncState().value.phase)
        assertEquals(0, remote.deletes)
        assertTrue(oldest in remote.files && second in remote.files && third in remote.files)

        // 校验通过后按时间由近及远全局最多保留 3 份，跨设备删除超出的最旧快照
        remote.corrupt = false
        clockMillis = 500L
        engine.syncNow(useLocalData = true).getOrThrow()
        val remaining = remote.files.keys.sortedByDescending { it.createdAt }
        assertEquals(3, remaining.size)
        assertEquals(listOf(500L, 400L, 300L), remaining.map { it.createdAt.toEpochMilliseconds() })
        assertFalse(oldest in remote.files)
        assertFalse(second in remote.files)
        assertEquals(remaining, engine.observeSyncState().value.backups)
    }

    @Test
    fun missingUploadedFileInListingPreventsPruning() = runBlocking {
        var clockMillis = 100L
        val engine = engine(clock = { Instant.fromEpochMilliseconds(clockMillis) })
        engine.configure(config).getOrThrow()
        engine.syncNow().getOrThrow()
        clockMillis = 200L
        remote.hideLast = true
        assertTrue(engine.syncNow().isFailure)
        assertEquals(0, remote.deletes)
    }

    @Test
    fun destinationChangePausesAndFailedListingDoesNotActivate() = runBlocking {
        val engine = engine()
        engine.configure(config).getOrThrow()
        engine.syncNow().getOrThrow()
        remote.listError = IllegalStateException("offline")
        assertTrue(engine.configure(config) { remote.destinationId = "new" }.isFailure)
        assertTrue(engine.observeSyncState().value.awaitingChoice)
        assertEquals(1, remote.uploads)
        remote.listError = CancellationException("cancelled")
        assertFailsWith<CancellationException> { engine.refreshBackups() }
        Unit
    }

    private class MemorySyncAdapter : SyncAdapter {
        override var destinationId = "remote"
        val files = linkedMapOf<RemoteBackupMeta, BackupRecord>()
        var listError: Exception? = null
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
