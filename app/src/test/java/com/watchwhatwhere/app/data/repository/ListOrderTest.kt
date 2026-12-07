package com.watchwhatwhere.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

/** Spec F10.2: Undo of a removal puts the title back in its place, on the phone and on the site. */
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
}
