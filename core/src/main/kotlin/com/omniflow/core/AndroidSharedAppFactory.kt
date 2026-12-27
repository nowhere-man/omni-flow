package com.omniflow.core

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.omniflow.core.data.local.LedgerCovers
import com.omniflow.core.data.sync.AiSettingsBackup
import com.omniflow.core.data.sync.SyncAdapter
import com.omniflow.core.domain.ai.CategorySuggester
import com.omniflow.core.db.OmniFlowDatabase

fun createAndroidSharedApp(
    context: Context,
    syncAdapter: SyncAdapter,
    categorySuggester: CategorySuggester,
    aiSettings: AiSettingsBackup,
): SharedApp = SharedApp(
    AndroidSqliteDriver(
        OmniFlowDatabase.Schema, context, "omniflow.db",
        callback = object : AndroidSqliteDriver.Callback(OmniFlowDatabase.Schema) {
            override fun onConfigure(db: SupportSQLiteDatabase) {
                db.setForeignKeyConstraintsEnabled(true)
            }
        },
    ),
    syncAdapter,
    categorySuggester,
    aiSettings,
    LedgerCovers(context.filesDir.resolve("ledger_covers")),
)
