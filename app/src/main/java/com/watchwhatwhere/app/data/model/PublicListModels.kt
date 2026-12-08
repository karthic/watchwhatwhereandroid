package com.watchwhatwhere.app.data.model

// ─────────────────────────────────────────────
// Other people's lists (spec F11): Community Lists, list pages, public profiles and public
// watch/seen lists. Read with PublicListsJson (the shapes vary: PDO strings for numbers, PHP
// floats, missing fields); never saved on the phone.
// ─────────────────────────────────────────────

/**
 * A title on someone's list (getdata.php viewlist / viewuserlist), with what the list's owner
 * did with it. [ownerList] and [ownerSeen] come only when the owner's watch/seen list is public.
 */
data class PublicListItem(
    val id: Long,
    val nama: String? = null,
    val startYear: String? = null,
    val posterPathSmall: String? = null,
    val posterPath: String? = null,
    /** The title's watch-link costs ("free", "sub", ...). */
    val wu: List<String> = emptyList(),
    /** "up" (liked) or "down" (disliked), else null. */
    val ownerVote: String? = null,
    val ownerList: Boolean = false,
    val ownerSeen: Boolean = false,
    val ownerReview: Boolean = false
) {
    /** The name to show: the title's name, or its id when the site has none (as the website). */
    val name: String
        get() = nama?.trim()?.takeIf { it.isNotEmpty() } ?: id.toString()

    val year: String?
        get() = startYear?.trim()?.takeIf { it.isNotEmpty() && it != "0" }

    val displayTitle: String
        get() = year?.let { "$name ($it)" } ?: name

    val posterUrl: String?
        get() = ImageUrls.small(posterPathSmall, posterPath)

    /** It can be watched free somewhere (the website's "Free" badge; "ads" doesn't count). */
    val isFree: Boolean
        get() = "free" in wu
}

/** Who a community list belongs to. [hash] is blank when the site sent none (no profile link). */
data class ListOwner(
    val name: String,
    /** Absolute https URL of the owner's photo, or null (show the initial). */
    val pictureUrl: String?,
    val hash: String
)

/** One list of Community Lists (inputs/getpubliclists.php). */
data class CommunityList(
    val nama: String,
    val hash: String,
    /** Unix seconds; 0 when unknown. */
    val updatedAt: Long,
    val itemCount: Int,
    val owner: ListOwner
)

/** One page of Community Lists: [page] of [pages] (30 lists a page, from 1). */
data class CommunityListsPage(
    val lists: List<CommunityList>,
    val page: Int,
    val pages: Int
)

/** A public list on someone's profile (inputs/getpublicprofile.php lists[]). */
data class PublicProfileList(
    val nama: String,
    val hash: String,
    /** Unix seconds; 0 when unknown. */
    val updatedAt: Long,
    val itemCount: Int
)

/** A member's public profile (inputs/getpublicprofile.php). */
data class PublicProfile(
    val name: String,
    /** Absolute https URL of the photo, or null (show the initial). */
    val pictureUrl: String?,
    val hash: String,
    val watchlistPublic: Boolean,
    val seenlistPublic: Boolean,
    val watchCount: Int,
    val seenCount: Int,
    val lists: List<PublicProfileList>
)

/** A list page (getdata.php viewlist): the list, its owner and its titles. */
data class PublicListPage(
    val name: String,
    val owner: String,
    /** The owner's user hash, blank when the site sent none (no profile link then). */
    val ownerHash: String,
    val privacy: String,
    val items: List<PublicListItem>
)

/** A member's public watch list or seen list (getdata.php viewuserlist). */
data class PublicUserList(
    /** The owner's name ("User" when the site has none). */
    val name: String,
    val items: List<PublicListItem>,
    /** Unix seconds of the last change, or null when unknown. */
    val updated: Long?
)

/** The two lists a member can make public: the site's listtype and how the app names them. */
enum class PublicUserListType(val key: String, val title: String) {
    WATCHLIST("watchlist", "Watch List"),
    SEENLIST("seenlist", "Seen List");

    companion object {
        /** The type for a route or listtype value ("watchlist", "seenlist"), else null. */
        fun fromKey(key: String?): PublicUserListType? = entries.firstOrNull { it.key == key }
    }
}
