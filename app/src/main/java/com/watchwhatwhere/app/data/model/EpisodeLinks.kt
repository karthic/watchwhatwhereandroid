package com.watchwhatwhere.app.data.model

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** The series an episode page belongs to: maintitle, with the episode's place from episodeinfo. */
data class SeriesLink(
    val seriesId: Long,
    /** The series' name ("" when the site gave none: the row then says "View series"). */
    val name: String,
    val posterUrl: String?,
    /** Season and episode number, both or neither (0 is a real value: specials). */
    val season: Int?,
    val episode: Int?
)

/**
 * Links between a series and its episodes on title pages (spec F5), as the website makes them:
 * an episode card opens /title/<episodeid || id || episodeinfo.id> (js/components/mediaCard.js),
 * and an episode page links back to its series from maintitle and episodeinfo (render/title.php
 * "title-parent-series"). On every other title the site sends {} for both objects; anything that
 * isn't an object with a usable id counts as absent, never as an error.
 */
object EpisodeLinks {

    /** The series link of a tvEpisode page, or null (another type, or no usable maintitle). */
    fun seriesOf(detail: TitleDetail): SeriesLink? {
        if (detail.typa != "tvEpisode") return null
        val series = detail.maintitle as? JsonObject ?: return null
        val id = positiveId(series["id"]) ?: return null
        val position = positionOf(detail.episodeinfo)
        return SeriesLink(
            seriesId = id,
            name = text(series["nama"]),
            posterUrl = ImageUrls.small(text(series["poster_path_small"]), text(series["poster_path"])),
            season = position?.first,
            episode = position?.second
        )
    }

    /** The series id of a maintitle object, or null for {}, a missing object or a missing id. */
    fun seriesId(maintitle: JsonElement?): Long? = positiveId((maintitle as? JsonObject)?.get("id"))

    /**
     * Season and episode of an episodeinfo object, or null unless both are whole numbers of 0 or
     * more (the website prints them only when both are there).
     */
    fun positionOf(episodeinfo: JsonElement?): Pair<Int, Int>? {
        val info = episodeinfo as? JsonObject ?: return null
        val season = count(info["seasonnum"]) ?: return null
        val episode = count(info["episodenum"]) ?: return null
        return season to episode
    }

    /** A season or episode number: a whole number from 0 up. */
    private fun count(element: JsonElement?): Int? =
        number(element)?.takeIf { it >= 0L && it <= Int.MAX_VALUE.toLong() }?.toInt()

    /** An id the site sent as a number or a numeric string, when it is above 0. */
    private fun positiveId(element: JsonElement?): Long? = number(element)?.takeIf { it > 0 }

    private fun number(element: JsonElement?): Long? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        return primitive.longOrNull ?: primitive.content.trim().toLongOrNull()
    }

    private fun text(element: JsonElement?): String {
        val primitive = element as? JsonPrimitive ?: return ""
        if (primitive is JsonNull || !primitive.isString) return ""
        return primitive.content.trim()
    }
}
