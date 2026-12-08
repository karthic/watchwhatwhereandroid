package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.model.CommunityList
import com.watchwhatwhere.app.data.model.CommunityListsPage
import com.watchwhatwhere.app.data.model.ListOwner
import com.watchwhatwhere.app.data.model.PublicListItem
import com.watchwhatwhere.app.data.model.PublicListPage
import com.watchwhatwhere.app.data.model.PublicProfile
import com.watchwhatwhere.app.data.model.PublicProfileList
import com.watchwhatwhere.app.data.model.PublicUserList
import com.watchwhatwhere.app.di.SITE_BASE_URL
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Reading the replies of the public list endpoints (spec F11.1; checked against
 * inputs/getpubliclists.php, inputs/getpublicprofile.php and getdata.php viewlist/viewuserlist).
 * Numbers come as JSON numbers, numeric strings (PDO) or floats (PHP's ceil), so every number
 * is read leniently; a field of the wrong type counts as missing; entries that can't be used
 * (no id, no hash) are skipped.
 *
 * Refusals carry the site's text as a [ServerMessageException]; an empty reply from viewlist or
 * viewuserlist is [ContentUnavailableException] (the site doesn't run that function right now),
 * never "signed out": both work without an account (spec §1.3).
 */
object PublicListsJson {

    /** Community Lists' text when the site answers {"success":false,...} (spec F11.2). */
    const val COMMUNITY_FAILED = "Couldn't load the lists. Please try again later."

    /** A list page refused without a reason (the website's fallback, spec F11.3). */
    const val LIST_REFUSED = "This list could not be found or is private."

    /** A public watch/seen list refused without a reason (the website's fallback). */
    const val USER_LIST_REFUSED = "This list is private or does not exist"

    /** A profile refused without a reason (the website's fallback). */
    const val PROFILE_REFUSED = "User not found"

    /** getpubliclists.php: {"success":true,"lists":[...],"total","page","pages"}. */
    fun communityLists(body: String, requestedPage: Int): CommunityListsPage {
        val root = SiteJson.parse(body) as? JsonObject
            ?: throw UnexpectedResponseException("The site sent a reply the app can't read.")
        if (bool(root["success"]) != true) throw ServerMessageException(COMMUNITY_FAILED)
        val lists = (root["lists"] as? JsonArray).orEmpty().mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val hash = hash(obj["hash"]) ?: return@mapNotNull null
            val owner = obj["owner"] as? JsonObject
            CommunityList(
                nama = string(obj["nama"]).orEmpty(),
                hash = hash,
                updatedAt = long(obj["updated_at"])?.coerceAtLeast(0) ?: 0,
                itemCount = int(obj["item_count"])?.coerceAtLeast(0) ?: 0,
                owner = ListOwner(
                    name = string(owner?.get("name")).orEmpty(),
                    pictureUrl = pictureUrl(string(owner?.get("picture"))),
                    hash = hash(owner?.get("hash")).orEmpty()
                )
            )
        }
        return CommunityListsPage(
            lists = lists,
            page = int(root["page"]) ?: requestedPage,
            pages = int(root["pages"])?.coerceAtLeast(0) ?: 0
        )
    }

    /**
     * getpublicprofile.php: {"success":true,"name","picture","hash","watchlistPublic",
     * "seenlistPublic","watchCount","seenCount","lists":[...]}; refusals {"error":"User not found"}
     * or {"success":false,"error":"Server error"}.
     */
    fun publicProfile(body: String, requestedHash: String): PublicProfile {
        val root = SiteJson.parse(body) as? JsonObject
            ?: throw UnexpectedResponseException("The site sent a reply the app can't read.")
        refusal(root)?.let { throw ServerMessageException(it) }
        if (bool(root["success"]) == false) throw ServerMessageException(PROFILE_REFUSED)
        val lists = (root["lists"] as? JsonArray).orEmpty().mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            PublicProfileList(
                nama = string(obj["nama"]).orEmpty(),
                hash = hash(obj["hash"]) ?: return@mapNotNull null,
                updatedAt = long(obj["updated_at"])?.coerceAtLeast(0) ?: 0,
                itemCount = int(obj["item_count"])?.coerceAtLeast(0) ?: 0
            )
        }.distinctBy { it.hash }
        return PublicProfile(
            name = string(root["name"]).orEmpty(),
            pictureUrl = pictureUrl(string(root["picture"])),
            hash = hash(root["hash"]) ?: requestedHash,
            watchlistPublic = bool(root["watchlistPublic"]) == true,
            seenlistPublic = bool(root["seenlistPublic"]) == true,
            watchCount = int(root["watchCount"])?.coerceAtLeast(0) ?: 0,
            seenCount = int(root["seenCount"])?.coerceAtLeast(0) ?: 0,
            lists = lists
        )
    }

    /**
     * getdata.php viewlist: {"success":true,"list":{nama,owner,ownerHash,privacy},"items":[...]};
     * refusals {"success":false,"error":"Missing hash" / "List not found" / "This list is private"}.
     */
    fun viewList(body: String): PublicListPage {
        if (body.isBlank()) throw ContentUnavailableException()
        val root = SiteJson.parse(body) as? JsonObject
            ?: throw UnexpectedResponseException("The site sent a reply the app can't read.")
        if (bool(root["success"]) != true) throw ServerMessageException(refusal(root) ?: LIST_REFUSED)
        val list = root["list"] as? JsonObject
        return PublicListPage(
            name = string(list?.get("nama")).orEmpty(),
            owner = string(list?.get("owner")).orEmpty(),
            ownerHash = hash(list?.get("ownerHash")).orEmpty(),
            privacy = string(list?.get("privacy")).orEmpty(),
            items = items(root["items"])
        )
    }

    /**
     * getdata.php viewuserlist: {"name","items":[...],"updated":<unix or null>}; refusals
     * {"error":"Invalid request" / "User not found" / "This list is private"}.
     */
    fun viewUserList(body: String): PublicUserList {
        if (body.isBlank()) throw ContentUnavailableException()
        val root = SiteJson.parse(body) as? JsonObject
            ?: throw UnexpectedResponseException("The site sent a reply the app can't read.")
        refusal(root)?.let { throw ServerMessageException(it) }
        if (root["error"].isPresent() || bool(root["success"]) == false) {
            throw ServerMessageException(USER_LIST_REFUSED)
        }
        return PublicUserList(
            name = string(root["name"])?.trim()?.takeIf { it.isNotEmpty() } ?: "User",
            items = items(root["items"]),
            updated = long(root["updated"])?.takeIf { it > 0 }
        )
    }

    // ── fields ──────────────────────────────────────────────────────────────

    /** The titles of a list reply: entries without an id are skipped, each title once. */
    private fun items(element: JsonElement?): List<PublicListItem> =
        (element as? JsonArray).orEmpty().mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val id = long(obj["id"])?.takeIf { it > 0 } ?: return@mapNotNull null
            PublicListItem(
                id = id,
                nama = string(obj["nama"]),
                startYear = string(obj["startYear"]),
                posterPathSmall = string(obj["poster_path_small"]),
                posterPath = string(obj["poster_path"]),
                wu = (obj["wu"] as? JsonArray).orEmpty().mapNotNull { string(it)?.trim()?.lowercase() },
                ownerVote = string(obj["owner_vote"])?.takeIf { it == "up" || it == "down" },
                ownerList = flag(obj["owner_list"]),
                ownerSeen = flag(obj["owner_seen"]),
                ownerReview = flag(obj["owner_review"])
            )
        }.distinctBy { it.id }

    /** The site's reason in {"error":"..."}, or null. */
    private fun refusal(root: JsonObject): String? =
        (root["error"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }

    private fun JsonElement?.isPresent(): Boolean = this != null && this !is JsonNull &&
        !(this is JsonPrimitive && (booleanOrNull == false || (isString && content.isBlank())))

    /** A string, or a number's text; null for null, objects and arrays. */
    private fun string(element: JsonElement?): String? =
        (element as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull

    /** A whole number from a number, a numeric string or a float (PHP's ceil gives 3.0). */
    private fun long(element: JsonElement?): Long? {
        val p = element as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        p.longOrNull?.let { return it }
        val text = p.content.trim()
        text.toLongOrNull()?.let { return it }
        return text.toDoubleOrNull()?.takeIf { it.isFinite() }?.toLong()
    }

    private fun int(element: JsonElement?): Int? =
        long(element)?.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())?.toInt()

    /** true/false, also as "1"/"0" or "true"/"false"; null when absent or something else. */
    private fun bool(element: JsonElement?): Boolean? {
        val p = element as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        p.booleanOrNull?.let { return it }
        return when (p.content.trim()) {
            "1" -> true
            "0" -> false
            else -> null
        }
    }

    /** The owner badges: present and true (or "1"). */
    private fun flag(element: JsonElement?): Boolean = bool(element) == true

    /** A list or user hash: lower-case hex only (what the site's routes accept), else null. */
    private fun hash(element: JsonElement?): String? =
        string(element)?.trim()?.takeIf { ListLinks.isHash(it) }

    /**
     * A member's photo as an absolute https URL: the site's own uploads come site-relative
     * (/uploads/profiles/<id>.jpg?v=<mtime>), provider photos absolute; "" means none.
     */
    internal fun pictureUrl(raw: String?): String? {
        val url = raw?.trim()
        return when {
            url.isNullOrEmpty() -> null
            url.startsWith("https://") -> url
            url.startsWith("//") -> "https:$url"
            url.startsWith("/") -> SITE_BASE_URL.trimEnd('/') + url
            else -> null
        }
    }
}
