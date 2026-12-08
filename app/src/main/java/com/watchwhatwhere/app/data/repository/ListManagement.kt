package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.model.PublicListItem
import com.watchwhatwhere.app.data.model.PublicUserListType
import com.watchwhatwhere.app.di.SITE_BASE_URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Who can see a custom list (getdata.php userlist updateprivacy, spec F10.4) and how it reads. */
object ListPrivacy {
    const val PRIVATE = "private"
    const val LINK = "link"
    const val PUBLIC = "public"

    /** The three values the site keeps (anything else would be stored as public: never sent). */
    val VALUES: List<String> = listOf(PRIVATE, LINK, PUBLIC)

    /** Text of a failed change (followed by the reason). */
    const val CHANGE_FAILED = "Couldn't change who can see it."

    /** [privacy] as the app treats it: an unknown value counts as private, so nothing is shared by mistake. */
    fun of(privacy: String?): String = when (privacy) {
        LINK -> LINK
        PUBLIC -> PUBLIC
        else -> PRIVATE
    }

    /** The option in the “Who can see it” and “Create new list” dialogs. */
    fun optionLabel(privacy: String): String = when (of(privacy)) {
        LINK -> "Anyone with the link"
        PUBLIC -> "Public"
        else -> "Private (only you)"
    }

    /** The line under each option in “Who can see it”. */
    fun optionText(privacy: String): String = when (of(privacy)) {
        LINK -> "Not listed in Community Lists. Anyone you send the link to can open it."
        PUBLIC -> "Listed in Community Lists and on your public profile."
        else -> "Only you can see it."
    }

    /** The short label under a list's name in My Lists. */
    fun rowLabel(privacy: String?): String = when (of(privacy)) {
        LINK -> "Anyone with the link"
        PUBLIC -> "Public"
        else -> "Private"
    }

    /** The Snackbar after the change was saved. */
    fun savedText(privacy: String, listName: String): String = when (of(privacy)) {
        LINK -> "Anyone with the link can see “$listName” now."
        PUBLIC -> "“$listName” is public now."
        else -> "Only you can see “$listName” now."
    }

    /** Its link opens for other people (link and public lists; the site refuses private ones). */
    fun canShare(privacy: String?): Boolean = of(privacy) != PRIVATE
}

/** The website links the app shares (spec §1.10) and the subjects that go with them. */
object ListLinks {
    private val HASH = Regex("^[a-f0-9]+$")

    /** A list or user hash as the site's routes accept it (lower-case hex). */
    fun isHash(value: String?): Boolean = value != null && HASH.matches(value)

    /** A custom list's page: https://watchwhatwhere.com/list/<hash>. */
    fun list(hash: String): String = SITE_BASE_URL + "list/" + hash

    /** A member's public profile: https://watchwhatwhere.com/user/<hash>. */
    fun profile(userHash: String): String = SITE_BASE_URL + "user/" + userHash

    /** A member's public watch list or seen list: https://watchwhatwhere.com/user/<hash>/watchlist. */
    fun userList(userHash: String, type: PublicUserListType): String = profile(userHash) + "/" + type.key

    /** “<list> - WatchWhatWhere” (also for a profile: “<name> - WatchWhatWhere”). */
    fun subject(name: String): String = "$name - WatchWhatWhere"

    /** “<user name>'s Watch List - WatchWhatWhere” / “...'s Seen List - WatchWhatWhere”. */
    fun userListSubject(userName: String, type: PublicUserListType): String = "$userName's ${type.title} - WatchWhatWhere"
}

/** What “Share link” does for one of the user's lists (spec F10.5). */
sealed interface ListShare {
    /** Open the share sheet with [url]. */
    data class Send(val url: String) : ListShare

    /** The list is private: explain, and offer “Who can see it…”. */
    data object Private : ListShare

    /** The list has no hash (not expected): [NO_LINK]. */
    data object NoLink : ListShare

    companion object {
        const val NO_LINK = "This list has no link yet. Pull to refresh and try again."

        fun decide(privacy: String?, hash: String?): ListShare {
            if (!ListPrivacy.canShare(privacy)) return Private
            val linkHash = hash?.takeIf { ListLinks.isHash(it) } ?: return NoLink
            return Send(ListLinks.list(linkHash))
        }
    }
}

/** Counts and dates on the list pages (the website's wording, spec F11). */
object ListTexts {
    /** “1 title” / “<n> titles”. */
    fun titleCount(count: Int): String = if (count == 1) "1 title" else "$count titles"

    /** The name of a community list, or “Untitled List” (lists.js). */
    fun communityListName(nama: String): String = nama.trim().ifEmpty { "Untitled List" }

    /**
     * A failed pull to refresh on Community Lists (the lists shown stay): “Couldn't refresh the
     * lists. <why>”. The site's own refusal, “Couldn't load the lists. Please try again later.”,
     * isn't said twice.
     */
    fun communityRefreshFailed(error: Throwable): String {
        val why = error.userMessage()
        return if (why == PublicListsJson.COMMUNITY_FAILED) "Couldn't refresh the lists. Please try again later."
        else "Couldn't refresh the lists. $why"
    }

    /** The name of a list on a profile, or “Untitled” (userProfile.js). */
    fun profileListName(nama: String): String = nama.trim().ifEmpty { "Untitled" }

    /** A member's name, or “User”. */
    fun ownerName(name: String?): String = name?.trim()?.takeIf { it.isNotEmpty() } ?: "User"

    /** The first letter for an avatar without a photo (“?” for a name without one). */
    fun initial(name: String): String =
        name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"

    /** “MMM d, yyyy” of a unix time in seconds (the website's formatDate), or null for 0. */
    fun date(updatedAtSeconds: Long, locale: Locale, zone: TimeZone = TimeZone.getDefault()): String? {
        if (updatedAtSeconds <= 0) return null
        return SimpleDateFormat("MMM d, yyyy", locale).apply { timeZone = zone }.format(Date(updatedAtSeconds * 1000))
    }

    /**
     * How long ago a list changed, as Community Lists shows it (lists.js formatDate): “just now”
     * (under a minute, also for a time ahead of the phone's clock), “<m>m ago”, “<h>h ago”,
     * “<d>d ago” (under 7 days), else the date. Null for 0 (the age is left out).
     */
    fun age(updatedAtSeconds: Long, nowMillis: Long, locale: Locale, zone: TimeZone = TimeZone.getDefault()): String? {
        if (updatedAtSeconds <= 0) return null
        val seconds = (nowMillis - updatedAtSeconds * 1000).floorDiv(1000L)
        return when {
            seconds < MINUTE -> "just now"
            seconds < HOUR -> "${seconds / MINUTE}m ago"
            seconds < DAY -> "${seconds / HOUR}h ago"
            seconds < WEEK -> "${seconds / DAY}d ago"
            else -> date(updatedAtSeconds, locale, zone)
        }
    }

    /**
     * [age] in whole words for TalkBack (“5 minutes ago”, “1 hour ago”, “3 days ago”), so the
     * “m” of “5m ago” isn't read as metres.
     */
    fun spokenAge(updatedAtSeconds: Long, nowMillis: Long, locale: Locale, zone: TimeZone = TimeZone.getDefault()): String? {
        if (updatedAtSeconds <= 0) return null
        val seconds = (nowMillis - updatedAtSeconds * 1000).floorDiv(1000L)
        fun unit(n: Long, word: String) = if (n == 1L) "1 $word ago" else "$n ${word}s ago"
        return when {
            seconds < MINUTE -> "just now"
            seconds < HOUR -> unit(seconds / MINUTE, "minute")
            seconds < DAY -> unit(seconds / HOUR, "hour")
            seconds < WEEK -> unit(seconds / DAY, "day")
            else -> date(updatedAtSeconds, locale, zone)
        }
    }

    private const val MINUTE = 60L
    private const val HOUR = 3600L
    private const val DAY = 86_400L
    private const val WEEK = 604_800L
}

/** What a list's owner did with a title, as TalkBack says it (spec F11.3). */
object OwnerBadges {
    /** One phrase per badge, in the order they are drawn. */
    fun phrases(item: PublicListItem, owner: String): List<String> = buildList {
        when (item.ownerVote) {
            "up" -> add("$owner liked this")
            "down" -> add("$owner disliked this")
        }
        if (item.ownerList) add("$owner wants to watch this")
        if (item.ownerSeen) add("$owner has seen this")
        if (item.ownerReview) add("$owner reviewed this")
    }

    /** What TalkBack says after the title: “free” and the owner's badges, or null when none. */
    fun stateDescription(item: PublicListItem, owner: String): String? =
        (listOfNotNull("free".takeIf { item.isFree }) + phrases(item, owner)).joinToString(", ").ifEmpty { null }
}
