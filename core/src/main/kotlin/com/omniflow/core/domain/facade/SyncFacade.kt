package com.omniflow.core.domain.facade

import com.omniflow.core.domain.model.RemoteBackupMeta
import com.omniflow.core.domain.model.SyncConfig
import com.omniflow.core.domain.model.SyncState
import kotlinx.coroutines.flow.StateFlow

interface SyncFacade {
    fun observeSyncState(): StateFlow<SyncState>
    suspend fun configure(config: SyncConfig, saveConnection: () -> Unit = {}): Result<Unit>
    fun onAiSettingsChanged()
    suspend fun refreshBackups(): Result<Unit>
    suspend fun syncNow(useLocalData: Boolean = false): Result<Unit>
    suspend fun restore(meta: RemoteBackupMeta): Result<Unit>
}
