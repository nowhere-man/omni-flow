package com.omniflow.core.domain.model

import kotlinx.datetime.Instant

data class BackupRecord(
    val deviceId: String,
    val backupId: String,
    val createdAt: Instant,
    val payload: String,
) {
    val meta: RemoteBackupMeta get() = RemoteBackupMeta(deviceId, backupId, createdAt)
}

data class RemoteBackupMeta(
    val deviceId: String,
    val backupId: String,
    val createdAt: Instant,
)

const val DEFAULT_BACKUP_RETENTION = 5

data class SyncConfig(
    val backupRetention: Int = DEFAULT_BACKUP_RETENTION,
) {
    init {
        require(backupRetention > 0) { "备份保留数必须大于零" }
    }
}

enum class SyncOperation { BACKUP, RESTORE }

enum class SyncPhase { IDLE, RUNNING, SUCCESS, ERROR }

data class SyncState(
    val phase: SyncPhase = SyncPhase.IDLE,
    val progress: Float? = null,
    val lastBackupAt: Instant? = null,
    val errorMessage: String? = null,
    val operation: SyncOperation = SyncOperation.BACKUP,
    val config: SyncConfig? = null,
    val awaitingChoice: Boolean = false,
    val backups: List<RemoteBackupMeta> = emptyList(),
)
