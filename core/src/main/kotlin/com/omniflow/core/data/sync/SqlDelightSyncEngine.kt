package com.omniflow.core.data.sync

import app.cash.sqldelight.Query
import com.omniflow.core.db.OmniFlowDatabase
import com.omniflow.core.domain.facade.AppPreferenceFacade
import com.omniflow.core.domain.facade.SyncFacade
import com.omniflow.core.domain.model.RemoteBackupMeta
import com.omniflow.core.domain.model.SyncConfig
import com.omniflow.core.domain.model.SyncPhase
import com.omniflow.core.domain.model.SyncResult
import com.omniflow.core.domain.model.SyncState
import com.omniflow.core.domain.model.SyncTarget
import com.omniflow.core.domain.util.UuidGenerator
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

class SqlDelightSyncEngine(
    private val database: OmniFlowDatabase,
    private val preferences: AppPreferenceFacade,
    private val backupStore: BackupStore,
    private val adapters: Map<SyncTarget, SyncAdapter>,
    private val ids: UuidGenerator = UuidGenerator(),
    private val now: () -> Instant = { Clock.System.now() },
    private val debounceMillis: Long = 60_000L,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : SyncFacade {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(SyncState())
    private var scheduledBackup: Job? = null

    @Volatile
    private var suppressAutoBackup: Boolean = false

    init {
        scope.launch(Dispatchers.IO) {
            val previous = database.syncMetaQueries.syncMeta(LAST_BACKUP_AT).executeAsOneOrNull()
                ?.toLongOrNull()?.let(Instant::fromEpochMilliseconds)
            _state.update { state -> state.copy(lastBackupAt = state.lastBackupAt ?: previous) }
        }
        val listener = Query.Listener {
            if (!suppressAutoBackup) scheduleBackup()
        }
        with(database.backupQueries) {
            allLedgersForBackup().addListener(listener)
            allAccountsForBackup().addListener(listener)
            allCategoriesForBackup().addListener(listener)
            allTagsForBackup().addListener(listener)
            allTransactionTagsForBackup().addListener(listener)
            allTransactionsForBackup().addListener(listener)
            allRulesForBackup().addListener(listener)
            allCategoryMemoriesForBackup().addListener(listener)
            allBudgetsForBackup().addListener(listener)
            allRemindersForBackup().addListener(listener)
            allAppPreferencesForBackup().addListener(listener)
            allReconciliationEntriesForBackup().addListener(listener)
            allMonthlyReconciliationMetasForBackup().addListener(listener)
            allAccountRolesForBackup().addListener(listener)
        }
    }

    override fun observeSyncState(): StateFlow<SyncState> = _state.asStateFlow()

    override suspend fun configure(config: SyncConfig): Result<Unit> = runCatchingCancellable {
        val current = preferences.observe().first().getOrThrow()
        preferences.save(
            current.copy(syncTarget = config.target, backupRetention = config.backupRetention),
        ).getOrThrow()
    }

    override suspend fun listBackups(): Result<List<RemoteBackupMeta>> = runCatchingCancellable {
        val (_, adapter) = adapterAndRetention()
        adapter.listBackups().getOrThrow().sortedByDescending(RemoteBackupMeta::createdAt)
    }

    override suspend fun syncNow(): Result<SyncResult> = mutex.withLock {
        cancelScheduledBackup()
        val (retention, adapter) = runCatchingCancellable { adapterAndRetention() }
            .getOrElse {
                _state.value = _state.value.copy(phase = SyncPhase.ERROR, progress = null, errorMessage = it.message)
                return@withLock Result.failure(it)
            }
        backup(retention, adapter)
    }

    private suspend fun backup(retention: Int, adapter: SyncAdapter): Result<SyncResult> {
        _state.value = _state.value.copy(phase = SyncPhase.RUNNING, progress = 0f, errorMessage = null)
        return runCatchingCancellable {
            val timestamp = now()
            val backup = backupStore.create(deviceId(), ids.next(), timestamp.toEpochMilliseconds())
            _state.value = _state.value.copy(progress = 0.5f)
            adapter.uploadBackup(backup).getOrThrow()
            val oldBackups = adapter.listBackups().getOrThrow()
                .sortedByDescending(RemoteBackupMeta::createdAt)
                .drop(retention)
            oldBackups.forEach { adapter.deleteBackup(it).getOrThrow() }
            database.syncMetaQueries.upsertSyncMeta(
                LAST_BACKUP_AT,
                timestamp.toEpochMilliseconds().toString(),
                timestamp.toEpochMilliseconds(),
            )
            _state.value = SyncState(SyncPhase.SUCCESS, 1f, timestamp, null)
            SyncResult(backup.backupId, oldBackups.size)
        }.onFailure { error ->
            _state.value = _state.value.copy(
                phase = SyncPhase.ERROR,
                progress = null,
                errorMessage = error.message ?: "备份失败",
            )
        }
    }

    override suspend fun restore(meta: RemoteBackupMeta): Result<Unit> = mutex.withLock {
        cancelScheduledBackup()
        _state.value = _state.value.copy(phase = SyncPhase.RUNNING, progress = 0f, errorMessage = null)
        runCatchingCancellable {
            val (_, adapter) = adapterAndRetention()
            val backup = adapter.downloadBackup(meta).getOrThrow()
            _state.value = _state.value.copy(progress = 0.5f)
            suppressAutoBackup = true
            try {
                backupStore.restore(backup)
            } finally {
                cancelScheduledBackup()
                suppressAutoBackup = false
            }
            _state.value = _state.value.copy(phase = SyncPhase.SUCCESS, progress = 1f, errorMessage = null)
        }.onFailure { error ->
            _state.value = _state.value.copy(
                phase = SyncPhase.ERROR,
                progress = null,
                errorMessage = error.message ?: "恢复失败",
            )
        }
    }

    @Synchronized
    private fun cancelScheduledBackup() {
        scheduledBackup?.cancel()
        scheduledBackup = null
    }

    @Synchronized
    private fun scheduleBackup() {
        if (adapters.isEmpty()) return
        scheduledBackup?.cancel()
        scheduledBackup = scope.launch {
            delay(debounceMillis)
            val current = preferences.observe().first().getOrNull() ?: return@launch
            val adapter = adapters[current.syncTarget] ?: return@launch
            mutex.withLock {
                synchronized(this@SqlDelightSyncEngine) {
                    if (scheduledBackup !== coroutineContext[Job]) return@launch
                    scheduledBackup = null
                }
                backup(current.backupRetention, adapter)
            }
        }
    }

    private suspend fun <T> runCatchingCancellable(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Throwable) {
        Result.failure(error)
    }

    private suspend fun adapterAndRetention(): Pair<Int, SyncAdapter> {
        val current = preferences.observe().first().getOrThrow()
        val target = current.syncTarget ?: error("尚未配置同步目标")
        return current.backupRetention to (adapters[target] ?: error("当前平台不支持该同步目标"))
    }

    private fun deviceId(): String {
        database.syncMetaQueries.syncMeta(DEVICE_ID).executeAsOneOrNull()?.let { return it }
        val id = ids.next()
        val timestamp = now().toEpochMilliseconds()
        database.syncMetaQueries.upsertSyncMeta(DEVICE_ID, id, timestamp)
        return id
    }

    private companion object {
        const val DEVICE_ID = "device_id"
        const val LAST_BACKUP_AT = "last_backup_at"
    }
}
