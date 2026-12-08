package com.watchwhatwhere.app.data.model

import java.util.Locale

/**
 * How a watch link's cost (viewcost) is shown, as the website shows it (render/components.php
 * ssrcViewcostBadgeText; spec F6.4): the badge text, and the words TalkBack reads and sheets show.
 */
object ViewCosts {

    /** “FREE”, “SUB”, “PLUS”, “RENT”, “BUY”, else “WATCH” (free with ads is “FREE” too). */
    fun badgeText(viewcost: String?): String = when (key(viewcost)) {
        "free", "ads" -> "FREE"
        "sub", "subscription" -> "SUB"
        "plus" -> "PLUS"
        "rent" -> "RENT"
        "buy" -> "BUY"
        else -> "WATCH"
    }

    /** “free”, “free with ads”, “subscription”, “add-on”, “rent”, “buy”, else “watch”. */
    fun words(viewcost: String?): String = when (key(viewcost)) {
        "free" -> "free"
        "ads" -> "free with ads"
        "sub", "subscription" -> "subscription"
        "plus" -> "add-on"
        "rent" -> "rent"
        "buy" -> "buy"
        else -> "watch"
    }

    /** [words] with a capital first letter (“Free with ads”), for a sheet's subtitle. */
    fun capitalisedWords(viewcost: String?): String = words(viewcost).replaceFirstChar { it.titlecase(Locale.ROOT) }

    private fun key(viewcost: String?): String = viewcost?.lowercase(Locale.ROOT).orEmpty()
}
