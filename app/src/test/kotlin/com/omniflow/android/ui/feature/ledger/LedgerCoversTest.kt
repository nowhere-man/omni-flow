package com.omniflow.android.ui.feature.ledger

import com.omniflow.core.data.local.LedgerCovers
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerCoversTest {
    @Test
    fun cleansOrphansAndReplacedCoversOnlyAfterCommit() {
        val dir = Files.createTempDirectory("ledger-covers").toFile()
        try {
            val store = LedgerCovers(dir)
            val old = dir.resolve("cover_1.jpg").apply { createNewFile() }
            val orphan = dir.resolve("cover_2.jpg").apply { createNewFile() }
            val unrelated = dir.resolve("other.jpg").apply { createNewFile() }
            store.reconcile(setOf("custom:cover_1.jpg"))
            assertTrue(old.exists())
            assertFalse(orphan.exists())

            val draft = dir.resolve("cover_3.jpg").apply { createNewFile() }
            store.reconcile(setOf("custom:cover_1.jpg"))
            assertTrue(draft.exists())
            store.reconcile(setOf("custom:cover_3.jpg"))
            assertFalse(old.exists())
            store.reconcile(emptySet())
            assertFalse(draft.exists())
            assertTrue(unrelated.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
