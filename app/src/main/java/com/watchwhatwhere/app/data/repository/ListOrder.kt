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
