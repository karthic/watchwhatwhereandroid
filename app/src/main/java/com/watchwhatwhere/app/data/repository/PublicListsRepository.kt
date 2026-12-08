package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.model.CommunityList
import com.watchwhatwhere.app.data.model.PublicListPage
import com.watchwhatwhere.app.data.model.PublicProfile
import com.watchwhatwhere.app.data.model.PublicUserList
import com.watchwhatwhere.app.data.model.PublicUserListType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Other people's lists (spec F11): Community Lists, list pages, public profiles and public
 * watch/seen lists. None needs an account. They are other people's data and change often, so
 * nothing is saved on the phone (decision D29): offline, the screens show their error with Try
 * Again. Every title goes through the adult filter (spec §1.8).
 *
 * Refusals carry the site's text ([ServerMessageException]); an empty reply from viewlist or
 * viewuserlist is [ContentUnavailableException], never a session check.
 */
@Singleton
class PublicListsRepository @Inject constructor(
    private val api: WatchWhatWhereApi,
    private val adultFilter: AdultFilter
) {

    /**
     * Page [pageIndex] (from 0) of Community Lists, for a [Paginator]: the site's page
     * [pageIndex] + 1. The last page is the one where page >= pages (or that has no lists).
     */
    fun communityListsPage(pageIndex: Int): Flow<Resource<PageOf<CommunityList>>> = flow {
        emit(Resource.Loading)
        val page = pageIndex + 1
        val result = resultOf { PublicListsJson.communityLists(api.getPublicLists(page).string(), page) }
        result.fold(
            onSuccess = { emit(Resource.Data(PageOf(it.lists, isLast = it.lists.isEmpty() || page >= it.pages))) },
            onFailure = { emit(Resource.Failed(it)) }
        )
    }

    /** A member's public profile ([ServerMessageException] "User not found" for an unknown hash). */
    suspend fun publicProfile(userHash: String): Result<PublicProfile> = resultOf {
        PublicListsJson.publicProfile(api.getPublicProfile(userHash).string(), userHash)
    }

    /** A list page by its hash (refused with the site's text, e.g. "This list is private"). */
    suspend fun viewList(listHash: String): Result<PublicListPage> = resultOf {
        val body = api.postAction(mapOf("func" to "viewlist", "do" to "get", "hash" to listHash)).string()
        val page = PublicListsJson.viewList(body)
        adultFilter.ensureLoaded()
        page.copy(items = adultFilter.filter(page.items) { it.id })
    }

    /** A member's public watch list or seen list (refused with the site's text when private). */
    suspend fun viewUserList(userHash: String, type: PublicUserListType): Result<PublicUserList> = resultOf {
        val body = api.postAction(
            mapOf("func" to "viewuserlist", "do" to "get", "hash" to userHash, "listtype" to type.key)
        ).string()
        val list = PublicListsJson.viewUserList(body)
        adultFilter.ensureLoaded()
        list.copy(items = adultFilter.filter(list.items) { it.id })
    }
}
