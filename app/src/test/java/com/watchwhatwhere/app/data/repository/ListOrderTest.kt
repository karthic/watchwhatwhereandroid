package com.watchwhatwhere.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Spec F10.2: Undo of a removal puts the title back in its place, on the phone and on the site.
 * Spec F10.7: Reorder sends the new order with the hidden titles after it, and moves titles.
 */
class ListOrderTest {

    private data class Item(val id: Long)

    private fun items(vararg ids: Long) = ids.map(::Item)

    @Test
    fun undoSendsTheWholeOrderFromBeforeTheRemoval() {
        // 99 is a title the app doesn't show (adult filter): it keeps its place too.
        assertEquals(listOf(12L, 99L, 7L, 30L), ListOrder.undoOrder(listOf(12L, 99L, 7L, 30L)))
        assertEquals(listOf(12L, 7L), ListOrder.undoOrder(listOf(12L, 7L, 12L)))
    }

    @Test
    fun theOrderFieldIsAJsonArrayOfIds() {
        assertEquals("[12,7,30]", ListOrder.json(listOf(12L, 7L, 30L)))
        assertEquals("[5]", ListOrder.json(listOf(5L)))
    }

    @Test
    fun aRemovedTitleGoesBackWhereItWas() {
        val before = listOf(12L, 99L, 7L, 30L)
        assertEquals(items(12, 7, 30), ListOrder.reinsert(items(12, 30), Item(7), before) { it.id })
        assertEquals(items(12, 7, 30), ListOrder.reinsert(items(7, 30), Item(12), before) { it.id })
        assertEquals(items(12, 7, 30), ListOrder.reinsert(items(12, 7), Item(30), before) { it.id })
    }

    @Test
    fun titlesAddedMeanwhileCountAsLater() {
        // 55 arrived after the removal (another screen): the old title goes before it.
        assertEquals(items(12, 7, 55), ListOrder.reinsert(items(12, 55), Item(7), listOf(12L, 7L)) { it.id })
    }

    @Test
    fun aTitleTheOldOrderDidntHaveGoesLast() {
        assertEquals(items(12, 30, 8), ListOrder.reinsert(items(12, 30), Item(8), listOf(12L, 30L)) { it.id })
    }

    @Test
    fun itIsNeverShownTwice() {
        assertEquals(items(12, 7, 30), ListOrder.reinsert(items(12, 7, 30), Item(7), listOf(12L, 7L, 30L)) { it.id })
    }

    // ── Reorder (F10.7) ─────────────────────────────────────────────────

    @Test
    fun theReorderSentKeepsHiddenTitlesAfterTheShownOnes() {
        // 99 and 98 are titles the app doesn't show (adult filter): after the new order, in their
        // old relative order.
        val full = listOf(12L, 99L, 7L, 98L, 30L)
        assertEquals(listOf(30L, 12L, 7L, 99L, 98L), ListOrder.reorderToSend(listOf(30L, 12L, 7L), full))
        // Nothing hidden: the new order alone.
        assertEquals(listOf(7L, 12L), ListOrder.reorderToSend(listOf(7L, 12L), listOf(12L, 7L)))
        // Each id once.
        assertEquals(listOf(7L, 12L), ListOrder.reorderToSend(listOf(7L, 12L, 7L), listOf(12L, 7L, 12L)))
    }

    @Test
    fun aKeptReorderFollowsTheTitlesShownNow() {
        // Saved order 30, 12, 7; meanwhile 12 left the list and 55 joined it.
        assertEquals(listOf(30L, 7L, 55L), ListOrder.reconcile(listOf(30L, 12L, 7L), listOf(7L, 30L, 55L)))
        assertEquals(listOf(7L, 30L), ListOrder.reconcile(emptyList(), listOf(7L, 30L)))
        assertEquals(emptyList<Long>(), ListOrder.reconcile(listOf(1L, 2L), emptyList()))
    }

    @Test
    fun aDraggedTitleLandsWhereItIsDropped() {
        assertEquals(listOf(2L, 3L, 1L, 4L), ListOrder.moved(listOf(1L, 2L, 3L, 4L), 0, 2))
        assertEquals(listOf(4L, 1L, 2L, 3L), ListOrder.moved(listOf(1L, 2L, 3L, 4L), 3, 0))
        // Out of range: clamped, or nothing for an unknown start.
        assertEquals(listOf(2L, 3L, 4L, 1L), ListOrder.moved(listOf(1L, 2L, 3L, 4L), 0, 9))
        assertEquals(listOf(1L, 2L), ListOrder.moved(listOf(1L, 2L), 5, 0))
    }

    @Test
    fun movesThatDoNothingAreNotOffered() {
        val size = 4
        assertEquals(null, ListOrder.targetOf(0, size, ListOrder.Move.TOP))
        assertEquals(null, ListOrder.targetOf(0, size, ListOrder.Move.UP))
        assertEquals(1, ListOrder.targetOf(0, size, ListOrder.Move.DOWN))
        assertEquals(3, ListOrder.targetOf(0, size, ListOrder.Move.BOTTOM))
        assertEquals(0, ListOrder.targetOf(2, size, ListOrder.Move.TOP))
        assertEquals(1, ListOrder.targetOf(2, size, ListOrder.Move.UP))
        assertEquals(3, ListOrder.targetOf(2, size, ListOrder.Move.DOWN))
        assertEquals(null, ListOrder.targetOf(3, size, ListOrder.Move.DOWN))
        assertEquals(null, ListOrder.targetOf(3, size, ListOrder.Move.BOTTOM))
        assertEquals(null, ListOrder.targetOf(7, size, ListOrder.Move.TOP))
        assertEquals(
            listOf("Move to top", "Move up", "Move down", "Move to bottom"),
            ListOrder.Move.entries.map { it.label }
        )
    }
}
