package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.model.UserListItem

/**
 * A custom list's titles as the site sent them: [items] to show (adult titles left out) and
 * [order], every title id in the list's stored order (the ones not shown included, so an order
 * sent back keeps their place).
 */
data class ListItems(val items: List<UserListItem>, val order: List<Long>)

/** Orders of custom lists (getdata.php userlist getitems / reorderlist). */
object ListOrder {

    /**
     * The order to send after Undo put a removed title back (additem gives it no place): the full
     * order from before the removal, the titles the app doesn't show included.
     */
    fun undoOrder(orderBefore: List<Long>): List<Long> = orderBefore.distinct()

    /**
     * The order to send after Reorder (spec F10.7): [shown], the titles the app shows in their
     * new order, followed by the ids in [fullOrder] (every id the site sent) the app doesn't show
     * (adult titles), in their original relative order, so their stored place isn't lost.
     */
    fun reorderToSend(shown: List<Long>, fullOrder: List<Long>): List<Long> {
        val shownIds = shown.toHashSet()
        return (shown + fullOrder.filter { it !in shownIds }).distinct()
    }

    /**
     * A reorder kept from earlier ([saved], e.g. restored after the system closed the app) for
     * the titles shown now ([current]): the saved order of the ones still there, then the new
     * ones in their current order.
     */
    fun reconcile(saved: List<Long>, current: List<Long>): List<Long> {
        val currentIds = current.toHashSet()
        val kept = saved.filter { it in currentIds }.distinct()
        val keptIds = kept.toHashSet()
        return kept + current.filter { it !in keptIds }
    }

    /** [list] with the entry at [from] moved to [to] (both clamped to the list). */
    fun <T> moved(list: List<T>, from: Int, to: Int): List<T> {
        if (from !in list.indices) return list
        val target = to.coerceIn(0, list.lastIndex)
        if (from == target) return list
        return list.toMutableList().apply { add(target, removeAt(from)) }
    }

    /** The four moves of a title in Reorder (its menu and TalkBack's actions). */
    enum class Move(val label: String) {
        TOP("Move to top"),
        UP("Move up"),
        DOWN("Move down"),
        BOTTOM("Move to bottom")
    }

    /** Where [move] takes the title at [index] of [size], or null when it does nothing. */
    fun targetOf(index: Int, size: Int, move: Move): Int? {
        if (index !in 0 until size) return null
        val target = when (move) {
            Move.TOP -> 0
            Move.UP -> index - 1
            Move.DOWN -> index + 1
            Move.BOTTOM -> size - 1
        }
        return target.takeIf { it in 0 until size && it != index }
    }

    /** reorderlist's order field: a JSON array of title ids ("[12,7,30]"). */
    fun json(order: List<Long>): String = order.joinToString(separator = ",", prefix = "[", postfix = "]")

    /**
     * [items] with [item] back where it was in [orderBefore]: before the first title that came
     * after it then (titles not in [orderBefore] count as later), or at the end.
     */
    fun <T> reinsert(items: List<T>, item: T, orderBefore: List<Long>, idOf: (T) -> Long): List<T> {
        val id = idOf(item)
        val without = items.filterNot { idOf(it) == id }
        val rank = HashMap<Long, Int>()
        orderBefore.forEachIndexed { index, each -> rank.putIfAbsent(each, index) }
        val place = rank[id] ?: return without + item
        val index = without.indexOfFirst { (rank[idOf(it)] ?: Int.MAX_VALUE) > place }
        return if (index < 0) without + item else without.toMutableList().apply { add(index, item) }
    }
}
