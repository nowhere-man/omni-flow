package com.omniflow.android.ui.feature.batch

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BatchSelectionStateTest {
    @Test
    fun collectsIdsOnlyOnceWhenSelectionStarts() {
        var reads = 0
        val selection = BatchSelectionState {
            reads++
            setOf("one", "two")
        }
        assertFalse(selection.isActive)
        assertEquals(0, reads)
        selection.startSelection("one")
        assertFalse(selection.isAllSelected)
        selection.toggleAll()
        assertTrue(selection.isAllSelected)
        selection.toggleAll()
        assertEquals(0, selection.count)
        selection.toggle("two")
        assertEquals(listOf("two"), selection.takeSelected())
        assertFalse(selection.isActive)
        assertEquals(1, reads)
    }

    @Test
    fun switchingResultsDropsThePreviousSelection() {
        val recomposer = Recomposer(EmptyCoroutineContext)
        val composition = Composition(object : AbstractApplier<Unit>(Unit) {
            override fun insertTopDown(index: Int, instance: Unit) = Unit
            override fun insertBottomUp(index: Int, instance: Unit) = Unit
            override fun remove(index: Int, count: Int) = Unit
            override fun move(from: Int, to: Int, count: Int) = Unit
            override fun onClear() = Unit
        }, recomposer)
        lateinit var selection: BatchSelectionState
        fun show(ids: List<String>?) {
            composition.setContent { selection = rememberBatchSelectionState(ids) { it.toSet() } }
        }
        try {
            show(listOf("first"))
            selection.startSelection("first")
            selection.dialog = BatchDialog.DELETE
            show(listOf("first"))
            assertTrue(selection.isAllSelected)
            assertEquals(BatchDialog.DELETE, selection.dialog)
            show(listOf("second"))
            assertNull(selection.dialog)
            assertFalse(selection.isActive)
            assertTrue(selection.takeSelected().isEmpty())
            selection.startSelection("second")
            show(null)
            assertFalse(selection.isActive)
        } finally {
            composition.dispose()
            recomposer.cancel()
        }
    }

    @Test
    fun cannotSubmitIdsFromAnotherListOfTheSameSize() {
        val selection = BatchSelectionState { setOf("new") }
        selection.startSelection("old")
        assertFalse(selection.isActive)
        selection.startSelection("new")
        selection.toggle("old")
        assertEquals(listOf("new"), selection.takeSelected())
        assertTrue(selection.takeSelected().isEmpty())
    }
}
