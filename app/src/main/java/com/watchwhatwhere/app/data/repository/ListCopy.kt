package com.watchwhatwhere.app.data.repository

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.util.Locale

/**
 * Copying titles into a custom list (getdata.php userlist copyitems, spec F10.6): where they
 * come from, the hash taken from a pasted list link, and how the result reads.
 */
object ListCopy {

    /** copyitems source: the user's own watchlist. */
    const val WATCHLIST = "watchlist"

    /** copyitems source: the user's own seen list. */
    const val SEEN = "seen"

    /** The link field is empty. */
    const val MISSING_LINK = "Paste a list link."

    /** The link field holds something that isn't a list link. */
    const val INVALID_LINK = "That isn't a list link."

    /** What a pasted list link gives. */
    sealed interface Link {
        /** The list's hash: the copyitems source to send. */
        data class Hash(val hash: String) : Link

        /** Nothing was pasted ([MISSING_LINK]). */
        data object Missing : Link

        /** Not a list link ([INVALID_LINK]), e.g. someone's watchlist or seen list. */
        data object Invalid : Link
    }

    private val HEX = Regex("^[a-f0-9]+$")

    /**
     * The list hash in [input], a full list link (watchwhatwhere.com/list/<hash>, with or
     * without https:// and www.) or a bare hash. The site keeps only the lower-case hex of the
     * last path segment, so it would turn a query string into junk, drop upper-case letters and
     * read the bare words "watchlist" and "seen" as the user's own lists: the app sends only the
     * hash. Trimmed, cut at the first ? or #, trailing / removed, the text after the last /,
     * lower-cased; anything but hex then is [Link.Invalid] (so a /user/<hash>/watchlist or
     * /seenlist link is refused: copyitems only reads /list/<hash> lists).
     */
    fun parseLink(input: String): Link {
        val text = input.trim()
        if (text.isEmpty()) return Link.Missing
        val segment = text
            .substringBefore('?')
            .substringBefore('#')
            .trimEnd('/')
            .substringAfterLast('/')
            .lowercase(Locale.ROOT)
        return if (HEX.matches(segment)) Link.Hash(segment) else Link.Invalid
    }

    /** How many titles copyitems added ({"success":true,"count":n}; a number or a numeric string). */
    fun countOf(reply: JsonElement): Int {
        val count = (reply as? JsonObject)?.get("count") as? JsonPrimitive ?: return 0
        return (count.intOrNull ?: count.contentOrNull?.trim()?.toIntOrNull() ?: 0).coerceAtLeast(0)
    }

    /** The Snackbar after a copy of [count] titles into the list [listName]. */
    fun resultText(count: Int, listName: String): String = when {
        count <= 0 -> "No new titles to copy."
        count == 1 -> "Copied 1 title into “$listName”."
        else -> "Copied $count titles into “$listName”."
    }
}
