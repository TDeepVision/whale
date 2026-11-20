package com.whale.app.ui.feature.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionStateTest {
    @Test
    fun `selection mode follows whether anything is selected`() {
        val empty = SelectionState()
        assertFalse(empty.isActive)

        val one = empty.toggle(1)
        assertTrue(one.isActive)

        assertFalse(one.toggle(1).isActive)
    }

    @Test
    fun `toggle adds and removes one id`() {
        val s = SelectionState().toggle(1).toggle(2).toggle(1)

        assertEquals(setOf(2L), s.ids)
    }

    @Test
    fun `select all selects everything visible, then clears`() {
        val visible = listOf(1L, 2L, 3L)

        val all = SelectionState().toggle(2).toggleAll(visible)
        assertEquals(setOf(1L, 2L, 3L), all.ids)

        assertEquals(emptySet<Long>(), all.toggleAll(visible).ids)
    }

    @Test
    fun `level is none, some or all of the visible items`() {
        val visible = listOf(1L, 2L, 3L)

        assertEquals(SelectionLevel.None, SelectionState().levelFor(visible))
        assertEquals(SelectionLevel.Some, SelectionState(setOf(1)).levelFor(visible))
        assertEquals(SelectionLevel.All, SelectionState(setOf(1, 2, 3)).levelFor(visible))
        assertEquals(SelectionLevel.None, SelectionState(setOf(1)).levelFor(emptyList()))
    }

    @Test
    fun `ids that were deleted are dropped`() {
        val s = SelectionState(setOf(1, 2, 3)).retainOnly(listOf(2L, 3L, 4L))

        assertEquals(setOf(2L, 3L), s.ids)
        assertTrue(SelectionState(setOf(1)).retainOnly(listOf(1L)).ids == setOf(1L))
    }

    @Test
    fun `countsSplitByType`() {
        val files = mapOf(
            1L to StoredFile(true, 1, "audio/ogg"),
            2L to StoredFile(true, 1, "video/mp4"),
            3L to StoredFile(true, 1, "video/webm"),
        )

        assertEquals(
            SelectionCounts(video = 2, audio = 1),
            selectionCounts(setOf(1L, 2L, 3L), files),
        )
    }

    @Test
    fun `unknownFileCountsAsVideo`() {
        assertEquals(SelectionCounts(video = 1, audio = 0), selectionCounts(setOf(9L), emptyMap()))
    }

    @Test
    fun `emptySelectionIsZero`() {
        assertEquals(SelectionCounts(0, 0), selectionCounts(emptySet(), emptyMap()))
    }
}
