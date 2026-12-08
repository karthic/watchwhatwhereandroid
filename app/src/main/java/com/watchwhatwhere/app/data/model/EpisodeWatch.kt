package com.watchwhatwhere.app.data.model

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import okio.ByteString.Companion.encodeUtf8
import java.util.Locale

/** One episode in a Watch episodes tile (spec F6.2). */
data class EpisodeWatchRow(
    val episodeId: Long,
    /** The episode's watch-link id (the entry's id). */
    val wid: Long,
    /** “S2E4”, “S2”, “Specials E3” or “Specials”. */
    val label: String,
    /** The episode's name, "" when it has none. */
    val name: String
) {
    /** The site's click link that opens this episode on the tile's service (spec F6.3). */
    val watchUrl: String get() = EpisodeWatch.watchUrl(episodeId, wid)
}

/** One service and cost of the Watch episodes section, with its episodes in order. */
data class EpisodeWatchTile(
    val source: String,
    /** Lower case; "" when the site gave none. */
    val viewcost: String,
    /** The service's name (the source id when the site gave none). */
    val provider: String,
    /** "" when the site gave none. */
    val logo: String,
    /** Place of [viewcost] in [EpisodeWatch.COST_ORDER]; 999 when it isn't there. */
    val rank: Int,
    val rows: List<EpisodeWatchRow>
) {
    /** Unique within a section: one tile per source and cost. */
    val key: String get() = source + "\n" + viewcost

    /** The logo to load (the small copy of a site image), or null. */
    val logoUrl: String? get() = ImageUrls.normalize(logo)
}

/** The Watch episodes section: [single] = exactly one episode has links (one line, not tiles). */
data class EpisodeWatchModel(val single: Boolean, val tiles: List<EpisodeWatchTile>)

/**
 * The series page's “Watch episodes” section (spec F6), a port of the website's
 * TitlePage.episodeWatchModel / renderEpisodeWatch / episodeWatchWu (js/pages/title.js; server
 * twin render/title.php ssrtEpisodeWatchModel). Ids and numbers follow the website's rules for
 * JSON values: numbers and digit strings count, anything else is invalid.
 */
object EpisodeWatch {

    /** Cost order of the tiles (the website's viewcost rank). */
    val COST_ORDER = listOf("free", "ads", "sub", "subscription", "plus", "rent", "buy")

    private const val NO_RANK = 999
    private const val MAX_ID = 1_000_000_000_000_000L      // 10^15
    private const val MAX_NUMBER = 1_000_000_000L          // 10^9
    private val ID_TEXT = Regex("[0-9]{1,18}")
    private val ANY_NON_ZERO = Regex("[1-9]")
    private val NUMBER_TEXT = Regex("[0-9]{1,9}")
    private const val WATCH_REDIRECT_BASE = "https://watchwhatwhere.com/watch/"

    /**
     * ewId: a valid id as text, else "". Valid: a JSON integer 1 ≤ n < 10^15, or a string of 1-18
     * digits that isn't all zeros (kept as written).
     */
    fun ewId(element: JsonElement?): String {
        val value = element as? JsonPrimitive ?: return ""
        if (value is JsonNull) return ""
        if (value.isString) {
            val text = value.content
            return if (ID_TEXT.matches(text) && ANY_NON_ZERO.containsMatchIn(text)) text else ""
        }
        val number = wholeNumber(value) ?: return ""
        return if (number >= 1 && number < MAX_ID) number.toString() else ""
    }

    /** [ewId] of an id the app already read as a number. */
    fun ewId(id: Long?): String = if (id != null && id >= 1 && id < MAX_ID) id.toString() else ""

    /**
     * ewNum: a season, episode or year number, else 0. A JSON integer 1 ≤ n < 10^9, or a string
     * of 1-9 digits (its value, 0 included).
     */
    fun ewNum(element: JsonElement?): Int {
        val value = element as? JsonPrimitive ?: return 0
        if (value is JsonNull) return 0
        if (value.isString) {
            val text = value.content
            return if (NUMBER_TEXT.matches(text)) text.toInt() else 0
        }
        val number = wholeNumber(value) ?: return 0
        return if (number >= 1 && number < MAX_NUMBER) number.toInt() else 0
    }

    /** [ewNum] of a number the app already read. */
    fun ewNum(number: Int?): Int = if (number != null && number >= 1 && number < MAX_NUMBER) number else 0

    /** “S2E4”, “S2” (no episode number), “Specials E3”, “Specials”. */
    fun label(season: Int, episode: Int): String = when {
        season > 0 && episode > 0 -> "S${season}E$episode"
        season > 0 -> "S$season"
        episode > 0 -> "Specials E$episode"
        else -> "Specials"
    }

    /**
     * The section from the title JSON's [episodewatch] list and its [episodes] (spec F6.2), or
     * null when no entry can be shown. An entry needs a valid episode id and watch id, a source,
     * and its episode in [episodes] (the first episode with an id wins). One tile per source and
     * lower-cased cost, each episode once (the first entry wins), rows by season (Specials last),
     * episode, the episode's year and id; tiles by cost rank, then more episodes first, then
     * source and cost.
     */
    fun model(episodewatch: JsonElement?, episodes: List<Episode>?): EpisodeWatchModel? {
        val entries = episodewatch as? JsonArray ?: return null
        if (entries.isEmpty()) return null
        val byEpisode = HashMap<String, Episode>()
        episodes.orEmpty().forEach { episode ->
            val key = ewId(episode.episodeid)
            if (key.isNotEmpty() && key !in byEpisode) byEpisode[key] = episode
        }

        val tiles = LinkedHashMap<String, TileBuilder>()
        val withLinks = HashSet<String>()
        for (element in entries) {
            val entry = element as? JsonObject ?: continue
            val episodeKey = ewId(entry["episodeid"])
            val watchKey = ewId(entry["id"])
            val source = string(entry["source"])
            if (episodeKey.isEmpty() || watchKey.isEmpty() || source.isNullOrEmpty()) continue
            val episode = byEpisode[episodeKey] ?: continue
            val viewcost = string(entry["viewcost"])?.lowercase(Locale.ROOT).orEmpty()
            val tile = tiles.getOrPut(source + "\n" + viewcost) {
                TileBuilder(source, viewcost, COST_ORDER.indexOf(viewcost).takeIf { it >= 0 } ?: NO_RANK)
            }
            if (tile.provider.isEmpty()) string(entry["provider"])?.takeIf { it.isNotEmpty() }?.let { tile.provider = it }
            if (tile.logo.isEmpty()) string(entry["logo"])?.takeIf { it.isNotEmpty() }?.let { tile.logo = it }
            if (!tile.seen.add(episodeKey)) continue        // one row per episode in a tile
            withLinks += episodeKey
            val season = ewNum(episode.seasonnum)
            val number = ewNum(episode.episodenum)
            val year = ewNum(episode.episodeinfo?.startYear)
            tile.rows += SortedRow(
                row = EpisodeWatchRow(
                    episodeId = episodeKey.toLong(),
                    wid = watchKey.toLong(),
                    label = label(season, number),
                    name = episode.name.orEmpty()
                ),
                key = longArrayOf(
                    if (season > 0) 0 else 1, season.toLong(),
                    if (number > 0) 0 else 1, number.toLong(),
                    if (year > 0) 0 else 1, year.toLong(),
                    episodeKey.toLong()
                )
            )
        }
        if (tiles.isEmpty()) return null

        val ordered = tiles.values.sortedWith(
            compareBy<TileBuilder> { it.rank }
                .thenByDescending { it.rows.size }
                .thenBy { it.source }
                .thenBy { it.viewcost }
        )
        return EpisodeWatchModel(
            single = withLinks.size == 1,
            tiles = ordered.map { tile ->
                EpisodeWatchTile(
                    source = tile.source,
                    viewcost = tile.viewcost,
                    provider = tile.provider.ifEmpty { tile.source },
                    logo = tile.logo,
                    rank = tile.rank,
                    rows = tile.rows.sortedWith(ROW_ORDER).map { it.row }
                )
            }
        )
    }

    /**
     * The tiles in the user's order (spec F6.2 step 10): with preferences, priority services
     * first, then the others, then hidden ones (still shown, dimmed); a stable sort, so the cost
     * order stays within each group. Without preferences (signed out, none set): as they are.
     */
    fun ordered(tiles: List<EpisodeWatchTile>, prefs: Map<String, String>): List<EpisodeWatchTile> {
        if (prefs.isEmpty()) return tiles
        return tiles.sortedBy {
            when (prefs[it.source]) {
                "prio" -> 0
                "hide" -> 2
                else -> 1
            }
        }
    }

    /**
     * The tile whose episode sheet is open ([key], [EpisodeWatchTile.key]) among [tiles], or null
     * when none is open or that tile is gone (e.g. the page was refreshed): the sheet then closes
     * and its key is dropped, so it can't open again by itself later.
     */
    fun tileOf(tiles: List<EpisodeWatchTile>, key: String?): EpisodeWatchTile? =
        key?.let { open -> tiles.firstOrNull { it.key == open } }

    /**
     * The site's click link for an episode on a service (spec F6.3):
     * https://watchwhatwhere.com/watch/ + Base64 of {"id":<episode id>,"wid":<watch id>}, the
     * same encoding as [WatchUrl.clickUrl]. The site counts the click and sends the browser on.
     */
    fun watchUrl(episodeId: Long, wid: Long): String =
        WATCH_REDIRECT_BASE + "{\"id\":$episodeId,\"wid\":$wid}".encodeUtf8().base64()

    /**
     * Episode keys ([ewId] of the entries' episode id) that have a watch link costing exactly
     * “free” (spec F6.6), or null when the title JSON has no episodewatch list (then each
     * episode's own wu list decides, [isFree]). “ads” doesn't count.
     */
    fun freeEpisodeKeys(episodewatch: JsonElement?): Set<String>? {
        val entries = episodewatch as? JsonArray ?: return null
        val keys = HashSet<String>()
        for (element in entries) {
            val entry = element as? JsonObject ?: continue
            val key = ewId(entry["episodeid"])
            if (key.isNotEmpty() && string(entry["viewcost"]) == "free") keys += key
        }
        return keys
    }

    /**
     * Whether an episode card gets the “FREE” badge (spec F6.6): with an episodewatch list
     * ([freeKeys] not null), when the episode (by its episodeid, else its id) has a free link
     * there; without one, when the episode's own wu list (else its episodeinfo's) has "free".
     */
    fun isFree(episode: Episode, freeKeys: Set<String>?): Boolean {
        if (freeKeys != null) {
            val key = ewId(episode.episodeid).ifEmpty { ewId(episode.id) }
            return key.isNotEmpty() && key in freeKeys
        }
        val wu = listOf(episode.wu, episode.episodeinfo?.wu).firstOrNull { isTruthy(it) } as? JsonArray ?: return false
        return wu.any { it is JsonPrimitive && it.isString && it.content == "free" }
    }

    /** A series page with its Watch episodes section and free badges worked out (once, off the main thread). */
    fun prepared(detail: TitleDetail): TitleDetail = detail.copy(
        watchEpisodes = model(detail.episodewatch, detail.episodes),
        freeEpisodeKeys = freeEpisodeKeys(detail.episodewatch)
    )

    private class TileBuilder(val source: String, val viewcost: String, val rank: Int) {
        var provider = ""
        var logo = ""
        val seen = HashSet<String>()
        val rows = ArrayList<SortedRow>()
    }

    private class SortedRow(val row: EpisodeWatchRow, val key: LongArray)

    private val ROW_ORDER = Comparator<SortedRow> { a, b ->
        for (i in a.key.indices) {
            val c = a.key[i].compareTo(b.key[i])
            if (c != 0) return@Comparator c
        }
        0
    }

    /** A JSON string's text (not trimmed), or null for anything else. */
    private fun string(element: JsonElement?): String? {
        val value = element as? JsonPrimitive ?: return null
        if (value is JsonNull || !value.isString) return null
        return value.content
    }

    /** A JSON number that is a whole number, as a Long (null for anything else or out of range). */
    private fun wholeNumber(value: JsonPrimitive): Long? {
        value.content.toLongOrNull()?.let { return it }
        val number = value.content.toDoubleOrNull() ?: return null
        if (number.isNaN() || number.isInfinite() || number != Math.floor(number)) return null
        if (number >= MAX_ID.toDouble() || number < 0) return null
        return number.toLong()
    }

    /** JavaScript truthiness of a JSON value (the website's a.wu || t.wu). */
    private fun isTruthy(element: JsonElement?): Boolean = when (element) {
        null, JsonNull -> false
        is JsonArray, is JsonObject -> true
        is JsonPrimitive -> when {
            element.isString -> element.content.isNotEmpty()
            element.booleanOrNull != null -> element.booleanOrNull == true
            else -> element.content.toDoubleOrNull()?.let { it != 0.0 && !it.isNaN() } ?: false
        }
    }
}

/** The texts of the Watch episodes section (spec F6.4), what the screen shows and TalkBack reads. */
object EpisodeWatchTexts {

    private const val HIDDEN = ", hidden in your preferences"

    /** “1 episode”, “12 episodes”. */
    fun count(n: Int): String = if (n == 1) "1 episode" else "$n episodes"

    /** The one-episode line: “S2E5 “Name””, or the label alone when the episode has no name. */
    fun singleLine(row: EpisodeWatchRow): String =
        if (row.name.isBlank()) row.label else "${row.label} “${row.name}”"

    /** A provider chip of the one-episode line: “Watch S2E5 on Plex, free”. */
    fun chipDescription(row: EpisodeWatchRow, tile: EpisodeWatchTile, hidden: Boolean): String =
        "Watch ${row.label} on ${tile.provider}, ${ViewCosts.words(tile.viewcost)}" + if (hidden) HIDDEN else ""

    /** A tile: “Plex, free, 12 episodes”. */
    fun tileDescription(tile: EpisodeWatchTile, hidden: Boolean): String =
        "${tile.provider}, ${ViewCosts.words(tile.viewcost)}, ${count(tile.rows.size)}" + if (hidden) HIDDEN else ""

    /** The episode sheet's subtitle: “Free with ads · 12 episodes”. */
    fun sheetSubtitle(tile: EpisodeWatchTile): String =
        "${ViewCosts.capitalisedWords(tile.viewcost)} · ${count(tile.rows.size)}"

    /** A row of the sheet: “S2E4 · All In”, or the label alone. */
    fun rowText(row: EpisodeWatchRow): String =
        if (row.name.isBlank()) row.label else "${row.label} · ${row.name}"

    /** A row for TalkBack: “S2E4, All In, opens Plex”. */
    fun rowDescription(row: EpisodeWatchRow, tile: EpisodeWatchTile): String =
        if (row.name.isBlank()) "${row.label}, opens ${tile.provider}"
        else "${row.label}, ${row.name}, opens ${tile.provider}"
}
