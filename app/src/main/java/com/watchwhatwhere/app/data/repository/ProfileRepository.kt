package com.watchwhatwhere.app.data.repository

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.model.CreateListResponse
import com.watchwhatwhere.app.data.model.ProfilePageResponse
import com.watchwhatwhere.app.data.model.ProfileResponse
import com.watchwhatwhere.app.data.model.ProfileTitleItem
import com.watchwhatwhere.app.data.model.Review
import com.watchwhatwhere.app.data.model.ReviewItem
import com.watchwhatwhere.app.data.model.ReviewPageResponse
import com.watchwhatwhere.app.data.model.ReviewReportReason
import com.watchwhatwhere.app.data.model.ReviewReports
import com.watchwhatwhere.app.data.model.TagResponse
import com.watchwhatwhere.app.data.model.UserList
import com.watchwhatwhere.app.data.model.UserListItem
import com.watchwhatwhere.app.data.model.UserListItemsResponse
import com.watchwhatwhere.app.data.model.UserListsResponse
import com.watchwhatwhere.app.di.SignOutHook
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** What a change to the user's data touched, so a screen reloads only the lists it can affect. */
enum class ProfileChange {
    /** Watchlist, seen, votes and star ratings: the Watchlist, Seen and Rated lists. */
    TAGS,

    /** The user's own reviews: the Reviews list. */
    REVIEWS,

    /**
     * Custom lists: created, renamed or deleted, titles added or removed, and shares (the site
     * adds a shared title to the default share list, creating "My Shares" when there is none).
     */
    LISTS
}

/**
 * How many changes of each [ProfileChange] kind the site accepted (wherever in the app they
 * were made). A screen keeps the value it has taken into account and reloads what
 * [kindsSince] names.
 */
data class ProfileChanges(val tags: Int = 0, val reviews: Int = 0, val lists: Int = 0) {
    operator fun get(kind: ProfileChange): Int = when (kind) {
        ProfileChange.TAGS -> tags
        ProfileChange.REVIEWS -> reviews
        ProfileChange.LISTS -> lists
    }

    /** Every change, of any kind. */
    val total: Int get() = tags + reviews + lists

    /** One more change of [kind]. */
    operator fun plus(kind: ProfileChange): ProfileChanges = when (kind) {
        ProfileChange.TAGS -> copy(tags = tags + 1)
        ProfileChange.REVIEWS -> copy(reviews = reviews + 1)
        ProfileChange.LISTS -> copy(lists = lists + 1)
    }

    /** The kinds of change made since [earlier] (a value this one grew from). */
    fun kindsSince(earlier: ProfileChanges): Set<ProfileChange> =
        ProfileChange.entries.filterTo(LinkedHashSet()) { this[it] != earlier[it] }
}

/**
 * The signed-in user's own data: watchlist, seen, rated, reviews, custom lists, tags and the
 * default share list. All of it is personal: it is never saved on the phone (memory only, and
 * cleared on sign-out through [SignOutHook]) and never logged.
 *
 * Every action reads the site's reply: a refusal (HTTP 200 {"success":false,"error":"..."}, for
 * example the 10-list cap) is a failure carrying the site's message ([ServerMessageException]).
 * An empty reply (the site's "nobody is signed in") is confirmed with a session check first
 * ([SessionProbe]): [NotSignedInException] when the session really ended, else
 * [ActionUnavailableException] (or the check's network error).
 */
@Singleton
class ProfileRepository @Inject constructor(
    private val api: WatchWhatWhereApi,
    private val json: Json,
    private val adultFilter: AdultFilter,
    // Lazy: the session prober (AuthRepository) runs this repository's sign-out hook.
    private val sessionProbe: Lazy<SessionProbe>,
    @ApplicationContext private val context: Context
) : SignOutHook {
    companion object {
        private const val TAG = "ProfileRepo"
        // Older versions kept the default share list id here, device-wide (now per account, on the site).
        private const val LEGACY_PREFS = "wwwprefs"
        private const val LEGACY_KEY_DEFAULT_SHARE_LIST = "default_share_list_id"
    }

    private val _defaultShareListId = MutableStateFlow<String?>(null)
    /**
     * The account's default share list (kept by the site per account: "Share" adds titles to
     * it). Null when the account has none or it hasn't been loaded ([refreshDefaultShareList]).
     */
    val defaultShareListId: StateFlow<String?> = _defaultShareListId.asStateFlow()

    private val _changes = MutableStateFlow(ProfileChanges())
    /**
     * Moves after every change the site accepted to the user's tags (watchlist, seen, votes,
     * ratings), reviews or lists (shares included), wherever in the app it was made, counted by
     * [ProfileChange] kind: screens that show those lists reload the ones it can affect.
     * Refused or failed changes don't count.
     */
    val changes: StateFlow<ProfileChanges> = _changes.asStateFlow()

    // ─────────────────────────────────────────────
    // Profile lists (watchlist, seenlist, rated, reviews): pages for a Paginator
    // ─────────────────────────────────────────────

    /** Page [pageIndex] (from 0, 50 titles) of the watchlist. */
    fun watchlistPage(pageIndex: Int): Flow<Resource<PageOf<ProfileTitleItem>>> = profilePage("watchlist", pageIndex)

    fun seenListPage(pageIndex: Int): Flow<Resource<PageOf<ProfileTitleItem>>> = profilePage("seenlist", pageIndex)

    fun ratedPage(pageIndex: Int): Flow<Resource<PageOf<ProfileTitleItem>>> = profilePage("rated", pageIndex)

    /** Page [pageIndex] (from 0, 20 reviews) of the user's reviews. */
    fun reviewsPage(pageIndex: Int): Flow<Resource<PageOf<ReviewItem>>> = pageFlow {
        val response = json.decodeFromJsonElement(
            ReviewPageResponse.serializer(),
            action("func" to "profile", "do" to "get", "dowhat" to "reviews", "page" to pageIndex.toString())
        )
        adultFilter.ensureLoaded()
        PageOf(
            adultFilter.filter(response.items) { it.title?.id },
            isLast = !response.hasMore || response.items.isEmpty()
        )
    }

    private fun profilePage(dowhat: String, pageIndex: Int): Flow<Resource<PageOf<ProfileTitleItem>>> = pageFlow {
        val response = json.decodeFromJsonElement(
            ProfilePageResponse.serializer(),
            action("func" to "profile", "do" to "get", "dowhat" to dowhat, "page" to pageIndex.toString())
        )
        adultFilter.ensureLoaded()
        // The site's hasMore counts only titles it can show, so it is a reliable end.
        PageOf(adultFilter.filter(response.items) { it.id }, isLast = !response.hasMore || response.items.isEmpty())
    }

    private fun <T> pageFlow(load: suspend () -> PageOf<T>): Flow<Resource<PageOf<T>>> = flow {
        emit(Resource.Loading)
        val page = try {
            load()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emit(Resource.Failed(e))
            return@flow
        }
        emit(Resource.Data(page))
    }

    // ─────────────────────────────────────────────
    // Custom user lists
    // ─────────────────────────────────────────────

    suspend fun getUserLists(): Result<List<UserList>> = resultOf {
        when (val root = action("func" to "userlist", "do" to "get", "dowhat" to "getlists")) {
            is JsonObject -> json.decodeFromJsonElement(UserListsResponse.serializer(), root).lists
            else -> emptyList()     // [] = no lists
        }
    }

    /**
     * The titles of one list: [ListItems.items] to show (adult titles left out) and
     * [ListItems.order], every title id the site sent, in the list's order.
     */
    suspend fun getListItems(listId: String): Result<ListItems> = resultOf {
        val items = when (val root = action("func" to "userlist", "do" to "get", "dowhat" to "getitems", "listid" to listId)) {
            is JsonObject -> json.decodeFromJsonElement(UserListItemsResponse.serializer(), root).items
            else -> emptyList()
        }
        adultFilter.ensureLoaded()
        ListItems(items = adultFilter.filter(items) { it.id }, order = items.map { it.id }.distinct())
    }

    /**
     * Create a list ([privacy] private, link or public; private unless the user chose otherwise).
     * Returns the new list (null if the site didn't send it back). Fails with the site's message,
     * e.g. "Maximum of 10 share lists allowed".
     */
    suspend fun createList(name: String, privacy: String = "private"): Result<UserList?> = changing(ProfileChange.LISTS) {
        val root = action("func" to "userlist", "do" to "put", "dowhat" to "createlist", "nama" to name, "privacy" to privacy)
        (root as? JsonObject)?.let { json.decodeFromJsonElement(CreateListResponse.serializer(), it).list }
    }

    suspend fun deleteList(listId: String): Result<Unit> = changing(ProfileChange.LISTS) {
        action("func" to "userlist", "do" to "del", "dowhat" to "dellist", "listid" to listId)
        if (_defaultShareListId.value == listId) _defaultShareListId.value = null
    }

    suspend fun renameList(listId: String, name: String): Result<Unit> = changing(ProfileChange.LISTS) {
        action("func" to "userlist", "do" to "put", "dowhat" to "renamelist", "listid" to listId, "nama" to name)
    }

    suspend fun removeFromList(listId: String, titleId: String): Result<Unit> = changing(ProfileChange.LISTS) {
        action("func" to "userlist", "do" to "del", "dowhat" to "delitem", "listid" to listId, "titleid" to titleId)
    }

    /**
     * Add a title to one of the user's lists (fails with "List not found" for a list that isn't
     * theirs). The site gives it no place in the list's order: Undo of a removal sends
     * [reorderList] next to put it back where it was.
     */
    suspend fun addToList(listId: String, titleId: String): Result<Unit> = changing(ProfileChange.LISTS) {
        action("func" to "userlist", "do" to "put", "dowhat" to "additem", "listid" to listId, "titleid" to titleId)
    }

    /**
     * Put a list's titles in [order] (title ids; position = index). Ids the list doesn't hold are
     * ignored by the site; an empty order is refused there ("Invalid order"), so it isn't sent.
     */
    suspend fun reorderList(listId: String, order: List<Long>): Result<Unit> = changing(ProfileChange.LISTS) {
        require(order.isNotEmpty()) { "Nothing to reorder." }
        action("func" to "userlist", "do" to "put", "dowhat" to "reorderlist", "listid" to listId, "order" to ListOrder.json(order))
    }

    /**
     * Change who can see the list [listId]: [ListPrivacy.PRIVATE], [ListPrivacy.LINK] or
     * [ListPrivacy.PUBLIC]. Only those three are sent (the site would store anything else as
     * public).
     */
    suspend fun updatePrivacy(listId: String, privacy: String): Result<Unit> = changing(ProfileChange.LISTS) {
        require(privacy in ListPrivacy.VALUES) { "Unknown privacy." }
        action("func" to "userlist", "do" to "put", "dowhat" to "updateprivacy", "listid" to listId, "privacy" to privacy)
    }

    /** Remove every title from the list [listId] (the list itself stays). */
    suspend fun clearList(listId: String): Result<Unit> = changing(ProfileChange.LISTS) {
        action("func" to "userlist", "do" to "del", "dowhat" to "emptylist", "listid" to listId)
    }

    /**
     * Copy titles into the list [listId] from [source]: [ListCopy.WATCHLIST], [ListCopy.SEEN] or
     * another list's hash ([ListCopy.parseLink]; never a whole link, see there). Returns how many
     * titles were added (the ones the list already had don't count). Fails with the site's text:
     * "List not found", "Invalid list URL", "List not found or is private".
     */
    suspend fun copyItems(listId: String, source: String): Result<Int> = changing(ProfileChange.LISTS) {
        ListCopy.countOf(
            action("func" to "userlist", "do" to "put", "dowhat" to "copyitems", "listid" to listId, "source" to source)
        )
    }

    // ─────────────────────────────────────────────
    // Default share list (per account, kept by the site)
    // ─────────────────────────────────────────────

    /** Load the account's default share list id from the site. */
    suspend fun refreshDefaultShareList(): Result<String?> = resultOf {
        forgetLegacyShareListId()
        val root = action("func" to "profile", "do" to "get", "dowhat" to "getprofile")
        val id = (root as? JsonObject)?.let { json.decodeFromJsonElement(ProfileResponse.serializer(), it) }
            ?.profile?.defaultshare?.takeIf { it.isNotBlank() && it != "0" }
        _defaultShareListId.value = id
        id
    }

    /** Make [listId] the account's default share list (null: none). */
    suspend fun setDefaultShareList(listId: String?): Result<Unit> = resultOf {
        action("func" to "userlist", "do" to "put", "dowhat" to "setdefaultshare", "listid" to (listId ?: "0"))
        _defaultShareListId.value = listId
    }

    /**
     * Share a title: the site adds it to the account's default share list, creating "My Shares"
     * when the account has none (the same as the website's Share button). Fails with the site's
     * message when it can't (e.g. the 10-list cap).
     */
    suspend fun shareTitle(titleId: String): Result<Unit> = changing(ProfileChange.LISTS) {
        action("func" to "tag", "do" to "put", "titleid" to titleId, "tag" to "share")
        if (_defaultShareListId.value == null) {
            // The site may have just created the default list.
            refreshDefaultShareList()
        }
    }

    // ─────────────────────────────────────────────
    // Profile settings (Edit profile, spec F12)
    // ─────────────────────────────────────────────

    /** The account's name, email, photo, list privacy and email opt-in (getprofile). */
    suspend fun getProfileSettings(): Result<ProfileSettings> = resultOf {
        profileSettings(ProfileSettingsJson.GET_FIELDS)
    }

    /**
     * Save every field of [form], and the new photo when one was picked ([photoBase64], the JPEG
     * as Base64), in one updateprofile. Returns the profile as the site now has it. A refusal is
     * a [ServerMessageException] with all of the site's reasons joined by ", " (the site saves
     * field by field, so it may have kept some; the next Save sends them all again).
     */
    suspend fun updateProfile(form: ProfileForm, photoBase64: String?): Result<ProfileSettings> = resultOf {
        profileSettings(ProfileSettingsJson.updateFields(form, photoBase64))
    }

    /**
     * The welcome step of a new account (spec F12.5): the name, the email opt-in and the photo
     * when one was picked, in one updateprofile ([ProfileSettingsJson.welcomeFields]).
     */
    suspend fun saveWelcome(name: String, emailOptIn: Boolean, photoBase64: String?): Result<ProfileSettings> = resultOf {
        profileSettings(ProfileSettingsJson.welcomeFields(name, emailOptIn, photoBase64))
    }

    /** POST a profile request and read the profile it answers with ([ProfileSettingsJson.settings]). */
    private suspend fun profileSettings(fields: Map<String, String>): ProfileSettings {
        val body = api.postAction(fields).string()
        return try {
            ProfileSettingsJson.settings(body)
        } catch (e: ServerMessageException) {
            Log.w(TAG, "profile/${fields["dowhat"]} refused")
            throw e
        } catch (_: NotSignedInException) {
            throw sessionProbe.get().confirmNoSession()
        }
    }

    // ─────────────────────────────────────────────
    // Tagging (vote, list, seen, star, share)
    // ─────────────────────────────────────────────

    /**
     * Tag a title: [tag] is list (the watchlist), seen, vote or star, or share (with del: take
     * it out of the default share list, a change to the custom lists).
     */
    suspend fun tagTitle(
        titleId: String,
        tag: String,
        action: String = "put",
        extras: Map<String, String> = emptyMap()
    ): Result<Unit> = changing(if (tag == "share") ProfileChange.LISTS else ProfileChange.TAGS) {
        val fields = mutableMapOf("func" to "tag", "do" to action, "titleid" to titleId, "tag" to tag)
        fields.putAll(extras)
        actionFields(fields)
    }

    /** This user's tags on a title (none: all empty; the site sends [] then). */
    suspend fun getTags(titleId: String): Result<TagResponse> = resultOf {
        when (val root = action("func" to "tag", "do" to "get", "titleid" to titleId)) {
            is JsonObject -> json.decodeFromJsonElement(TagResponse.serializer(), root)
            else -> TagResponse()
        }
    }

    // ─────────────────────────────────────────────
    // Reviews
    // ─────────────────────────────────────────────

    /**
     * The user's own review of a title, or null. Without one the site sends the JSON string "[]"
     * (null, [] and {} count the same); an empty reply is the site's "nobody is signed in",
     * confirmed with a session check like every signed-in call ([SessionProbe]).
     */
    suspend fun getUserReview(titleId: String): Result<String?> = resultOf {
        when (val root = action("func" to "review", "do" to "get", "titleid" to titleId)) {
            is JsonObject -> (root["content"] as? JsonPrimitive)?.contentOrNull
            else -> null
        }
    }

    suspend fun submitReview(titleId: String, content: String): Result<Unit> = changing(ProfileChange.REVIEWS) {
        action("func" to "review", "do" to "put", "titleid" to titleId, "content" to content)
    }

    suspend fun deleteReview(titleId: String): Result<Unit> = changing(ProfileChange.REVIEWS) {
        action("func" to "review", "do" to "del", "titleid" to titleId)
    }

    /**
     * Report someone's review to the WatchWhatWhere team (func=report). Fails with the site's
     * message when it refuses (e.g. the daily limit of 20 reports); when the site answers nothing,
     * with [NotSignedInException] if the session ended, else [ActionUnavailableException] (the
     * site isn't taking reports right now); and with [IllegalArgumentException] for a review the
     * site couldn't identify ([ReviewReports.canSend]: check it first).
     */
    suspend fun reportReview(titleId: Long, review: Review, reason: ReviewReportReason): Result<Unit> = resultOf {
        val fields = ReviewReports.fields(titleId, review, reason)
            ?: throw IllegalArgumentException("This review can't be reported from the app.")
        actionFields(fields)
    }

    // ─────────────────────────────────────────────
    // Sign-out
    // ─────────────────────────────────────────────

    override suspend fun onSignedOut() {
        _defaultShareListId.value = null
        forgetLegacyShareListId()
    }

    /** Older versions kept a device-wide default share list id: no longer used, so removed. */
    private suspend fun forgetLegacyShareListId() = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
        if (prefs.contains(LEGACY_KEY_DEFAULT_SHARE_LIST)) {
            prefs.edit { remove(LEGACY_KEY_DEFAULT_SHARE_LIST) }
        }
    }

    // ─────────────────────────────────────────────
    // internals
    // ─────────────────────────────────────────────

    /** [resultOf] for a change to the user's data: counts it in [changes] when the site accepted it. */
    private inline fun <T> changing(kind: ProfileChange, block: () -> T): Result<T> =
        resultOf(block).onSuccess { _changes.update { it + kind } }

    private suspend fun action(vararg fields: Pair<String, String>) = actionFields(mapOf(*fields))

    /**
     * POST and check the reply (throws the site's refusal; an empty reply is confirmed with a
     * session check, see [SessionProbe]). The body is never logged: it is personal.
     */
    private suspend fun actionFields(fields: Map<String, String>): JsonElement {
        val body = api.postAction(fields).string()
        return try {
            SiteJson.actionReply(body)
        } catch (e: ServerMessageException) {
            Log.w(TAG, "${fields["func"]}/${fields["do"]} refused")
            throw e
        } catch (e: NotSignedInException) {
            throw sessionProbe.get().confirmNoSession()
        }
    }
}
