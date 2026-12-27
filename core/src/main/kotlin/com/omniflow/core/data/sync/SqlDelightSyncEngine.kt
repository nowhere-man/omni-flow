package com.omniflow.core.data.sync

import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.facade.SyncFacade
import com.omniflow.core.domain.model.RemoteBackupMeta
import com.omniflow.core.domain.model.SyncConfig
import com.omniflow.core.domain.model.SyncOperation
import com.omniflow.core.domain.model.SyncPhase
import com.omniflow.core.domain.model.SyncState
import com.omniflow.core.domain.util.UuidGenerator
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

/**
 * WebDAV 手动备份与恢复引擎。
 *
 * 仅在用户显式触发时执行上传或恢复，不监听数据库变化自动备份；
 * 备份上传校验通过后，按时间由近及远全局保留最多 [SyncConfig.backupRetention] 份快照，删除超出的最旧备份。
 */
class SqlDelightSyncEngine(
    private val database: OmniFlowDatabase,
    private val backupStore: BackupStore,
    private val adapter: SyncAdapter,
    private val ids: UuidGenerator = UuidGenerator(),
    private val now: () -> Instant = { Clock.System.now() },
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : SyncFacade {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(SyncState())

    private val meta = database.syncMetaQueries
    private var deviceId: String? = null

    private val startup = scope.launch(Dispatchers.IO) {
        val saved = meta.allSyncMeta().executeAsList().associate { it.key to it.value_ }
        deviceId = saved[DEVICE_ID]
        val config = saved[RETENTION]?.let { SyncConfig(it.toInt()) } ?: return@launch
        val active = saved[ACTIVE_DESTINATION] == adapter.destinationId
        _state.value = SyncState(
            config = config,
            awaitingChoice = !active,
            lastBackupAt = saved[LAST_BACKUP_AT]?.toLong()?.let(Instant::fromEpochMilliseconds),
        )
    }

    override fun observeSyncState(): StateFlow<SyncState> = _state.asStateFlow()

    override suspend fun configure(
        config: SyncConfig,
        saveConnection: () -> Unit,
    ): Result<Unit> = serialized {
        saveConnection()
        val destinationChanged = read(ACTIVE_DESTINATION) != adapter.destinationId
        database.transaction {
            write(RETENTION, config.backupRetention.toString())
            if (destinationChanged) {
                meta.deleteSyncMeta(ACTIVE_DESTINATION)
                meta.deleteSyncMeta(LAST_BACKUP_AT)
            }
        }
        if (destinationChanged) {
            _state.value = SyncState(config = config, awaitingChoice = true)
        } else {
            _state.value = _state.value.copy(config = config)
        }
        history()
    }

    override suspend fun refreshBackups(): Result<Unit> = serialized { history() }

    private suspend fun snapshots() = adapter.listBackups().getOrThrow().sortedByDescending { it.createdAt }

    private suspend fun history() {
        checkNotNull(_state.value.config) { "请先保存 WebDAV 配置" }
        val snapshots = snapshots()
        if (snapshots.isEmpty() && _state.value.awaitingChoice) {
            activate()
        }
        _state.value = _state.value.copy(backups = snapshots)
    }

    override suspend fun syncNow(useLocalData: Boolean): Result<Unit> = serialized {
        check(!_state.value.awaitingChoice || useLocalData) { "请先选择恢复云端备份或使用本机数据" }
        backup()
    }

    private suspend fun backup() = runOperation(SyncOperation.BACKUP) {
        val retention = checkNotNull(_state.value.config) { "请先保存 WebDAV 配置" }.backupRetention
        val timestamp = now()
        val device = deviceId ?: ids.next().also {
            write(DEVICE_ID, it)
            deviceId = it
        }
        val record = backupStore.create(device, ids.next(), timestamp.toEpochMilliseconds())
        val uploaded = record.meta
        _state.value = _state.value.copy(progress = 0.4f)
        adapter.uploadBackup(record).getOrThrow()
        _state.value = _state.value.copy(progress = 0.7f)
        val copy = adapter.downloadBackup(uploaded).getOrThrow()
        check(copy.payload == record.payload) { "云端备份校验失败，已保留历史备份" }
        val snapshots = snapshots()
        check(uploaded in snapshots) { "云端未找到本次备份，已保留历史备份" }
        // 按时间由近及远全局保留最多 retention 份快照，始终保留刚上传校验通过的这一份。
        val old = snapshots.filter { it != uploaded }.drop(retention - 1)
        old.forEach { adapter.deleteBackup(it).getOrThrow() }
        activate()
        write(LAST_BACKUP_AT, timestamp.toEpochMilliseconds().toString())
        _state.value = _state.value.copy(
            lastBackupAt = timestamp,
            backups = snapshots - old.toSet(),
        )
    }

    override suspend fun restore(meta: RemoteBackupMeta): Result<Unit> = serialized {
        runOperation(SyncOperation.RESTORE) {
            val backup = adapter.downloadBackup(meta).getOrThrow()
            _state.value = _state.value.copy(progress = 0.5f)
            backupStore.restore(backup)
            activate()
        }
    }

    private fun activate() {
        if (!_state.value.awaitingChoice) return
        write(ACTIVE_DESTINATION, adapter.destinationId)
        _state.value = _state.value.copy(awaitingChoice = false)
    }

    private suspend fun runOperation(operation: SyncOperation, block: suspend () -> Unit) {
        _state.value = _state.value.copy(
            operation = operation, phase = SyncPhase.RUNNING, progress = 0f, errorMessage = null,
        )
        try {
            block()
            _state.value = _state.value.copy(phase = SyncPhase.SUCCESS, progress = 1f)
        } catch (e: CancellationException) {
            _state.value = _state.value.copy(phase = SyncPhase.IDLE, progress = null)
            throw e
        } catch (e: Exception) {
            _state.value = _state.value.copy(phase = SyncPhase.ERROR, progress = null, errorMessage = e.message)
            throw e
        }
    }

    private suspend fun serialized(block: suspend () -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        startup.join()
        mutex.withLock {
            try {
                Result.success(block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    private fun read(key: String) = meta.syncMeta(key).executeAsOneOrNull()
    private fun write(key: String, value: String) = meta.upsertSyncMeta(key, value, now().toEpochMilliseconds())

    private companion object {
        const val DEVICE_ID = "device_id"
        const val LAST_BACKUP_AT = "last_backup_at"
        const val RETENTION = "retention"
        const val ACTIVE_DESTINATION = "active_destination"
    }
}
