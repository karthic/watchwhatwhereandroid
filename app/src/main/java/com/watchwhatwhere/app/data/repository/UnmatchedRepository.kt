package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.cache.ResponseCache
import com.watchwhatwhere.app.data.model.ProviderInfo
import com.watchwhatwhere.app.data.model.UnmatchedPage
import com.watchwhatwhere.app.data.model.UnmatchedTitle
import com.watchwhatwhere.app.data.model.ViewCosts
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URI
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The unmatched titles (spec F13): /jsonc/unmatched/<offset>, page by page for a [Paginator],
 * each block saved on the phone like Browse's (the saved copy first, then the fresh one). Entries
 * with a left-out word are dropped after counting ([UnmatchedTitles.isAllowed]), and each gets
 * its provider's name and logo from the config's providers (not the website's 1 MB
 * /jsonc/unmatched/providers, decision D11).
 */
@Singleton
class UnmatchedRepository internal constructor(
    private val api: WatchWhatWhereApi,
    private val loader: CachedLoader,
    /** The config's streaming services (content.providers). */
    private val providers: suspend () -> List<ProviderInfo>
) {
    @Inject
    constructor(
        api: WatchWhatWhereApi,
        cache: ResponseCache,
        configRepository: MobileConfigRepository
    ) : this(
        api = api,
        loader = CachedLoader(cache),
        providers = {
            configRepository.loadLocal()
            configRepository.config.value?.content?.providers.orEmpty()
        }
    )

    /** Block [pageIndex] (0, 1, 2...) of the unmatched titles. */
    fun page(pageIndex: Int): Flow<Resource<PageOf<UnmatchedTitle>>> {
        val offset = UnmatchedTitles.offsetOf(pageIndex)
        return loader.load(
            key = "unmatched_$offset",
            fetch = { api.getUnmatched(offset) },
            parse = { Parsed.Ok(UnmatchedTitles.page(it)) },
            // Past the end: an empty block, the end of the list.
            notFound = Parsed.Ok(UnmatchedPage(emptyList(), 0)),
            present = { page ->
                val bySource = providers().associateBy { it.source }
                Parsed.Ok(page.copy(items = page.items.map { UnmatchedTitles.withProvider(it, bySource) }))
            }
        ).map { resource ->
            // The end comes from the block's own size, counted before anything is left out.
            resource.mapData { page ->
                PageOf(
                    items = page.items.filter { UnmatchedTitles.isAllowed(it.title, it.description) },
                    isLast = UnmatchedTitles.isLast(page.rawCount)
                )
            }
        }
    }
}

/**
 * Reading and paging the unmatched titles (spec F13.1). The site serves static blocks of 100
 * at offsets 0, 100, 200...: after a block of n entries the next offset is offset + n, and the
 * list ends with a shorter block, an empty one ([] or {}) or HTTP 404.
 */
object UnmatchedTitles {

    /** Entries per block (mobileconfig unmatchedTitles offsetSize). */
    const val PAGE_SIZE = 100

    private val YEAR = Regex("(?<![0-9])[0-9]{4}(?![0-9])")

    /**
     * Words that leave an entry out when its title or description has one, whole and in any
     * case (spec F13.4, decision D12): these entries have no title id, so the adult filter
     * can't see them. Deliberately short.
     */
    private val ADULT_WORDS = Regex(
        "(?<![\\p{L}\\p{N}_])(porn|porno|pornographic|erotic|erotica|softcore|hentai|xxx)(?![\\p{L}\\p{N}_])",
        RegexOption.IGNORE_CASE
    )

    /** The offset after a block of [count] entries that started at [offset]. */
    fun nextOffset(offset: Int, count: Int): Int = offset + count

    /** A block of [rawCount] entries is the last one when it isn't full. */
    fun isLast(rawCount: Int): Boolean = rawCount < PAGE_SIZE

    /**
     * The offset of block [pageIndex] (0, 1, 2...): every block before the last is full, so
     * [nextOffset] from 0 makes PAGE_SIZE steps.
     */
    fun offsetOf(pageIndex: Int): Int = pageIndex * PAGE_SIZE

    /**
     * A block's body: a JSON array of entries ({} is an empty block). Entries that aren't
     * objects are skipped; anything else is an error.
     */
    fun page(body: String): UnmatchedPage = when (val root = SiteJson.parse(body)) {
        is JsonArray -> UnmatchedPage(root.mapNotNull { entry(it) }, root.size)
        is JsonObject -> if (root.isEmpty()) UnmatchedPage(emptyList(), 0)
            else throw UnexpectedResponseException("The site sent a list the app can't read.")
        else -> throw UnexpectedResponseException("The site sent a list the app can't read.")
    }

    /** One entry, or null when it isn't an object. Fields of the wrong type count as missing. */
    fun entry(element: JsonElement): UnmatchedTitle? {
        val obj = element as? JsonObject ?: return null
        val pageUrl = text(obj["pageurl"]).orEmpty()
        return UnmatchedTitle(
            title = text(obj["title"]).orEmpty(),
            year = year(text(obj["releasedate"])),
            source = text(obj["source"]).orEmpty(),
            watchUrl = httpsUrl(pageUrl),
            actors = (obj["actors"] as? JsonArray).orEmpty().mapNotNull { text(it) },
            description = text(obj["description"]),
            imageUrl = posterUrl(text(obj["imageurl"])),
            viewcost = text(obj["viewcost"]).orEmpty(),
            pageUrl = pageUrl
        )
    }

    /** The first four-digit group of a release date ("2025-07-01" → "2025"), or null. */
    fun year(releaseDate: String?): String? = releaseDate?.let { YEAR.find(it)?.value }

    /**
     * A poster address the app can load (it allows HTTPS only): https as it is, http:// turned
     * into https:// (the provider hosts serve the same images over HTTPS), anything else null.
     */
    fun posterUrl(url: String?): String? {
        val u = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            u.startsWith("https://", ignoreCase = true) -> u
            u.startsWith("http://", ignoreCase = true) -> "https://" + u.substring("http://".length)
            else -> null
        }
    }

    /** [url] when it is an https address with a host (the Watch button), else null. */
    fun httpsUrl(url: String?): String? {
        val u = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri = try {
            URI(u)
        } catch (e: Exception) {
            return null
        }
        if (uri.scheme?.lowercase(Locale.ROOT) != "https" || uri.host.isNullOrBlank()) return null
        return u
    }

    /** False when the title or the description has one of the left-out words (spec F13.4). */
    fun isAllowed(title: String, description: String?): Boolean =
        !ADULT_WORDS.containsMatchIn(title) && (description == null || !ADULT_WORDS.containsMatchIn(description))

    /**
     * [item] with its provider's name and logo from the config's providers (source → label,
     * logo); an unknown source keeps its id as the name and has no logo.
     */
    fun withProvider(item: UnmatchedTitle, providers: Map<String, ProviderInfo>): UnmatchedTitle {
        val provider = providers[item.source] ?: return item.copy(provider = item.source, providerLogoUrl = null)
        return item.copy(
            provider = provider.label.ifBlank { item.source },
            providerLogoUrl = provider.logoUrl
        )
    }

    /** The card for TalkBack: “<title>, <year>, <cost words> on <provider>”. */
    fun cardDescription(item: UnmatchedTitle): String = buildString {
        append(item.displayTitle)
        item.year?.let { append(", ").append(it) }
        append(", ").append(ViewCosts.words(item.viewcost))
        if (item.provider.isNotBlank()) append(" on ").append(item.provider)
    }

    /**
     * The details sheet's year and cost badge for TalkBack: “<year>, <Cost words>” (“2025, Free”;
     * just the cost without a year). The badge itself is silent, and nothing else in the sheet
     * says the cost.
     */
    fun yearAndCost(item: UnmatchedTitle): String =
        listOfNotNull(item.year, ViewCosts.capitalisedWords(item.viewcost)).joinToString(", ")

    /** “Cast: <a>, <b>, …”, or null without names. */
    fun castLine(item: UnmatchedTitle): String? =
        item.actors.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "Cast: ")

    /** A trimmed, non-empty JSON string, else null. */
    private fun text(element: JsonElement?): String? {
        val value = element as? JsonPrimitive ?: return null
        if (value is JsonNull || !value.isString) return null
        return value.content.trim().takeIf { it.isNotEmpty() }
    }
}
