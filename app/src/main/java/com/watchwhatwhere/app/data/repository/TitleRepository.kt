package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.cache.ResponseCache
import com.watchwhatwhere.app.data.model.ArtistDetail
import com.watchwhatwhere.app.data.model.ArtistSearchResult
import com.watchwhatwhere.app.data.model.EpisodeWatch
import com.watchwhatwhere.app.data.model.HomeResponse
import com.watchwhatwhere.app.data.model.PageInfo
import com.watchwhatwhere.app.data.model.PageInfoJson
import com.watchwhatwhere.app.data.model.Provider
import com.watchwhatwhere.app.data.model.SearchResult
import com.watchwhatwhere.app.data.model.TitleDetail
import com.watchwhatwhere.app.data.model.TitleItem
import com.watchwhatwhere.app.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.ResponseBody
import retrofit2.HttpException
import retrofit2.Response
import javax.inject.Inject
import javax.inject.Singleton

/** Outcome of a search. */
sealed interface SearchOutcome {
    /**
     * [titles] (adult ones left out) and [artists] are separate: an artist id opens the artist
     * screen, never a title. [incomplete] = the site ran out of time and returned only part of
     * the matches (say "results may be incomplete").
     */
    data class Results(
        val titles: List<TitleItem>,
        val artists: List<ArtistSearchResult>,
        val incomplete: Boolean = false
    ) : SearchOutcome {
        val isEmpty: Boolean get() = titles.isEmpty() && artists.isEmpty()
    }

    /** Too many searches from this connection (30 a minute): "wait a minute and try again". */
    data object RateLimited : SearchOutcome

    data class Failed(val error: Throwable) : SearchOutcome
}

/**
 * Public data of the site (home, lists, titles, artists, search, streaming services) plus the
 * user's streaming-service preferences.
 *
 * Every public screen uses the same pattern: a [Flow] of [Resource] that shows the copy saved on
 * the phone at once and then the fresh one (see [CachedLoader]); lists are read page by page
 * with a [Paginator] built on [typePage], [providerPage] and [prodCompanyPage]. Adult titles are
 * left out everywhere ([AdultFilter]) and hidden/removed titles and artists come back as
 * [Resource.NotAvailable] (their saved copy is deleted).
 */
@Singleton
class TitleRepository @Inject constructor(
    private val api: WatchWhatWhereApi,
    private val cache: ResponseCache,
    private val json: Json,
    private val adultFilter: AdultFilter,
    private val configRepository: MobileConfigRepository,
    private val sessionProbe: SessionProbe,
    @ApplicationScope private val appScope: CoroutineScope
) {
    private val loader = CachedLoader(cache)

    private val _providerPrefsVersion = MutableStateFlow(0)
    /**
     * Goes up when a streaming-service preference change is sent ([setProviderPref],
     * [deleteProviderPref]) and again when the site accepted it: an open title page then
     * fetches the preferences again instead of waiting for its usual refresh. The bump on
     * sending covers a change whose screen was closed before the answer came (the request is
     * cancelled then, but the site may still have applied it).
     */
    val providerPrefsVersion: StateFlow<Int> = _providerPrefsVersion.asStateFlow()

    /** Titles per list block on the site (mobileconfig api.paginationSize). */
    val pageSize: Int
        get() = configRepository.config.value?.api?.paginationSize?.takeIf { it > 0 } ?: DEFAULT_PAGE_SIZE

    // ── Home ────────────────────────────────────────────────────────────────

    /** Home rows. Also refreshes the adult blocklist in the background when it is a day old. */
    fun home(): Flow<Resource<HomeResponse>> = loader.load(
        key = "home",
        fetch = { api.getHome() },
        parse = { Parsed.Ok(json.decodeFromString(HomeResponse.serializer(), it)) },
        present = { home ->
            adultFilter.ensureLoaded()
            Parsed.Ok(home.mapRows(adultFilter::filterTitles))
        }
    ).onStart { refreshAdultFilterInBackground() }

    // ── Title and artist pages ─────────────────────────────────────────────

    /**
     * A title page. Adult titles (Adult genre, or in the site's Adult lists) and titles hidden on
     * the site are [Resource.NotAvailable]; recommendations, similar titles and collections have
     * adult titles left out.
     */
    fun title(titleId: Long): Flow<Resource<TitleDetail>> = loader.load(
        key = titleKey(titleId),
        fetch = { api.getTitleDetail(titleId.toString()) },
        parse = { body -> parseItem(body) { json.decodeFromJsonElement(TitleDetail.serializer(), it) } },
        present = { detail -> presentTitle(titleId, detail) }
    ).onStart { refreshAdultFilterInBackground() }

    /** An artist page, with adult titles left out of the filmography. */
    fun artist(artistId: Long): Flow<Resource<ArtistDetail>> = loader.load(
        key = "artist_$artistId",
        fetch = { api.getArtist(artistId.toString()) },
        parse = { body -> parseItem(body) { json.decodeFromJsonElement(ArtistDetail.serializer(), it) } },
        present = { artist ->
            adultFilter.ensureLoaded()
            Parsed.Ok(adultFilter.clean(artist))
        }
    )

    /**
     * For the background prefetch: make sure a saved copy of this title exists that is less than
     * [freshForMs] old, fetching it if needed. Returns the title, or null (offline, gone, adult).
     */
    suspend fun prefetchTitle(titleId: Long, freshForMs: Long): TitleDetail? {
        val entry = cache.get(titleKey(titleId))
        if (entry != null && System.currentTimeMillis() - entry.savedAt in 0 until freshForMs) {
            val saved = try {
                parseItem(entry.text) { json.decodeFromJsonElement(TitleDetail.serializer(), it) }
            } catch (e: Exception) {
                null
            }
            if (saved is Parsed.Ok) {
                return when (val shown = presentTitle(titleId, saved.value)) {
                    is Parsed.Ok -> shown.value
                    is Parsed.Gone -> null
                }
            }
        }
        return when (val last = title(titleId).last()) {
            is Resource.Data -> last.value.takeIf { last.refreshError == null }
            else -> null
        }
    }

    // ── Lists, page by page (page 0, 1, 2... of [pageSize] titles) ─────────

    /** A page of a type list (movie, tvSeries, trend, free...), optionally in one genre. */
    fun typePage(type: String, genre: String?, pageIndex: Int): Flow<Resource<PageOf<TitleItem>>> {
        val g = genre?.takeIf { it.isNotBlank() }
        if (isAdultGenre(g)) return endOfList()
        val offset = pageIndex * pageSize
        return listPage("type_${type}_${g.orEmpty()}_$offset") {
            when {
                g != null && offset > 0 -> api.getTypesWithGenreAndOffset(type, g, offset)
                g != null -> api.getTypesWithGenre(type, g)
                offset > 0 -> api.getTypesWithOffset(type, offset)
                else -> api.getTypes(type)
            }
        }
    }

    /** A page of the titles on a streaming service, optionally in one genre. */
    fun providerPage(source: String, genre: String?, pageIndex: Int): Flow<Resource<PageOf<TitleItem>>> {
        val g = genre?.takeIf { it.isNotBlank() }
        if (isAdultGenre(g)) return endOfList()
        val offset = pageIndex * pageSize
        return listPage("prov_${source}_${g.orEmpty()}_$offset") {
            when {
                g != null && offset > 0 -> api.getProviderTitlesWithOffset(source, g, offset)
                g != null -> api.getProviderTitlesWithGenre(source, g)
                offset > 0 -> api.getProviderTitlesWithOffsetOnly(source, offset)
                else -> api.getProviderTitles(source)
            }
        }
    }

    /** A page of a production company's titles. */
    fun prodCompanyPage(companyId: Long, pageIndex: Int): Flow<Resource<PageOf<TitleItem>>> {
        val offset = pageIndex * pageSize
        return listPage("prod_${companyId}_$offset") {
            if (offset > 0) api.getProdCompanyTitlesWithOffset(companyId, offset) else api.getProdCompanyTitles(companyId)
        }
    }

    // ── Info headers of provider and company pages (spec F9) ──────────────

    /**
     * A streaming service's info header (/jsonc/prov/<source>/info), saved like its titles: the
     * saved copy first, then the fresh one. Null (no info, not an error) for {}, a missing file
     * or an info without its source; a failure shows as [Resource.Failed] (the page goes on
     * without a header).
     */
    fun providerInfo(source: String): Flow<Resource<PageInfo?>> = loader.load(
        key = "provinfo_$source",
        fetch = { api.getProviderInfo(source) },
        parse = { Parsed.Ok(PageInfoJson.provider(SiteJson.parse(it))) },
        notFound = Parsed.Ok(null)
    )

    /** A production company's info header (/jsonc/prod/<id>/info), as [providerInfo]. */
    fun prodCompanyInfo(companyId: Long): Flow<Resource<PageInfo?>> = loader.load(
        key = "prodinfo_$companyId",
        fetch = { api.getProdCompanyInfo(companyId) },
        parse = { Parsed.Ok(PageInfoJson.company(SiteJson.parse(it))) },
        notFound = Parsed.Ok(null)
    )

    // ── Search ──────────────────────────────────────────────────────────────

    /** Search titles and artists (GET /jsonc/search?q=). */
    suspend fun search(query: String): SearchOutcome = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext SearchOutcome.Results(emptyList(), emptyList())
        try {
            val response = api.search(q)
            if (response.code() == 429) {
                response.errorBody()?.close()
                return@withContext SearchOutcome.RateLimited
            }
            if (!response.isSuccessful) {
                response.errorBody()?.close()
                throw HttpException(response)
            }
            // The site caches a search for a day, but only 5 minutes when it ran out of time.
            val incomplete = response.headers()["Cache-Control"]?.contains("max-age=300") == true
            val rows = when (val root = SiteJson.parse(response.body()?.use { it.string() }.orEmpty())) {
                is JsonArray -> root
                is JsonObject -> if (root.isEmpty()) JsonArray(emptyList())
                    else throw UnexpectedResponseException("The site sent search results the app can't read.")
                else -> throw UnexpectedResponseException("The site sent search results the app can't read.")
            }
            val results = rows.mapNotNull {
                try {
                    json.decodeFromJsonElement(SearchResult.serializer(), it)
                } catch (e: SerializationException) {
                    null
                } catch (e: IllegalArgumentException) {
                    null
                }
            }
            adultFilter.ensureLoaded()
            SearchOutcome.Results(
                titles = adultFilter.filterTitles(results.filterNot { it.isArtist }.mapNotNull { it.toTitleItem() }),
                artists = results.filter { it.isArtist }.mapNotNull { it.toArtistResult() },
                incomplete = incomplete
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            SearchOutcome.Failed(e)
        }
    }

    // ── Streaming services ─────────────────────────────────────────────────

    /**
     * Every streaming service, from the configuration (content.providers: the same list as the
     * Providers tab, with labels and small logos) instead of the old 1 MB providers.json, which
     * had null costs and missed services.
     */
    suspend fun getProviders(): Result<List<Provider>> {
        configRepository.loadLocal()
        val providers = configRepository.config.value?.content?.providers.orEmpty()
        if (providers.isEmpty()) {
            return Result.failure(UnexpectedResponseException("No streaming services are available right now."))
        }
        return Result.success(providers.map {
            Provider(
                source = it.source,
                viewcost = it.viewcost.ifBlank { null },
                logo = it.logo.ifBlank { null },
                label = it.label.ifBlank { null }
            )
        })
    }

    /** Set a streaming-service preference ("prio" or "hide"); fails with the site's message when refused. */
    suspend fun setProviderPref(source: String, status: String): Result<Unit> = changingPrefs {
        signedInAction(mapOf("func" to "provpref", "do" to "put", "source" to source, "status" to status))
    }

    /** Reset a streaming-service preference to the default. */
    suspend fun deleteProviderPref(source: String): Result<Unit> = changingPrefs {
        signedInAction(mapOf("func" to "provpref", "do" to "del", "source" to source))
    }

    /** The user's preferences: source -> "prio" | "hide" (empty when none). Never saved on the phone. */
    suspend fun getProviderPrefs(): Result<Map<String, String>> = resultOf {
        val root = signedInAction(mapOf("func" to "provpref", "do" to "get"))
        SiteJson.stringMap((root as? JsonObject)?.get("prefs"))
    }

    // ── internals ──────────────────────────────────────────────────────────

    /**
     * A signed-in-only getdata.php POST: the site's refusal is thrown with its message, and an
     * empty reply is confirmed with a session check first ([SessionProbe]).
     */
    private suspend fun signedInAction(fields: Map<String, String>): JsonElement {
        val body = api.postAction(fields).string()
        return try {
            SiteJson.actionReply(body)
        } catch (e: NotSignedInException) {
            throw sessionProbe.confirmNoSession()
        }
    }

    private fun titleKey(titleId: Long) = "title_$titleId"

    private fun prefsChanged() = _providerPrefsVersion.update { it + 1 }

    /**
     * Send a preference change: [providerPrefsVersion] moves when it is sent (the site may apply
     * it even if this call is cancelled, e.g. its screen closed) and again when it was accepted.
     */
    private inline fun changingPrefs(send: () -> Unit): Result<Unit> {
        prefsChanged()
        return resultOf(send).onSuccess { prefsChanged() }
    }

    private fun refreshAdultFilterInBackground() {
        appScope.launch {
            resultOf { adultFilter.refreshIfDue() }
        }
    }

    private suspend fun presentTitle(titleId: Long, detail: TitleDetail): Parsed<TitleDetail> {
        adultFilter.ensureLoaded()
        val adult = adultFilter.isAdult(detail)
        adultFilter.recordDetail(titleId, adult)
        return if (adult || adultFilter.isBlocked(titleId)) Parsed.Gone(NotAvailableReason.ADULT)
        // Watch episodes from the episodes left after the filter (spec §1.8), worked out here,
        // off the main thread (a daily soap lists thousands of episodes).
        else Parsed.Ok(EpisodeWatch.prepared(adultFilter.clean(detail)))
    }

    /** A title or artist body: the site's {"error":true} means hidden or removed. */
    private fun <T> parseItem(body: String, decode: (JsonElement) -> T): Parsed<T> {
        val root = SiteJson.parse(body)
        return if (SiteJson.isErrorBody(root)) Parsed.Gone(NotAvailableReason.REMOVED) else Parsed.Ok(decode(root))
    }

    private fun listPage(
        key: String,
        fetch: suspend () -> Response<ResponseBody>
    ): Flow<Resource<PageOf<TitleItem>>> = loader.load(
        key = key,
        fetch = fetch,
        parse = { Parsed.Ok(SiteJson.parseTitleList(json, it)) },
        notFound = Parsed.Ok(TitleList(emptyList(), 0)),     // no such list: empty, the end
        present = { list ->
            adultFilter.ensureLoaded()
            Parsed.Ok(list)
        }
    ).map { resource ->
        // The end is an empty block ({} or []), never a short one: the site drops hidden titles
        // from its blocks of 100. Adult titles are left out after counting.
        resource.mapData { list -> PageOf(adultFilter.filterTitles(list.items), isLast = list.rawCount == 0) }
    }

    private fun isAdultGenre(genre: String?) = genre?.trim()?.equals(AdultFilter.ADULT_GENRE, ignoreCase = true) == true

    private fun endOfList(): Flow<Resource<PageOf<TitleItem>>> =
        flowOf(Resource.Data(PageOf(emptyList(), isLast = true)))

    private companion object {
        const val DEFAULT_PAGE_SIZE = 100
    }
}
