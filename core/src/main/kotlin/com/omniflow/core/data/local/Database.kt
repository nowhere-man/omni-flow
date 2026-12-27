package com.omniflow.core.data.local

import app.cash.sqldelight.db.SqlDriver
import com.omniflow.core.db.OmniFlowDatabase
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun createDatabase(driver: SqlDriver): OmniFlowDatabase = OmniFlowDatabase(driver)

// 兼容 SQLite 默认 999 个绑定参数，为同一语句的其他参数留出空间。
internal const val SQL_BATCH_SIZE = 900

internal suspend fun <T> databaseResult(block: () -> T): Result<T> = withContext(Dispatchers.IO) {
    try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }
}
