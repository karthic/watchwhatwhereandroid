package com.watchwhatwhere.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonElement
import okio.ByteString.Companion.encodeUtf8
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Full title detail response
 */
@Serializable
data class TitleDetail(
    val id: Long,
    val nama: String,
    val typa: String,
    val genres: List<String>? = null,
    val data: TitleData? = null,
    val episodes: List<Episode>? = null,
    val videos: List<Video>? = null,
    val princ: List<CastMember>? = null,
    val prods: List<ProductionCompany>? = null,
    val colls: List<Collection>? = null,
    val rec: List<TitleItem>? = null,
    val sim: List<TitleItem>? = null,
    val reviews: List<Review>? = null,
    @SerialName("reviews_site")
    val reviewsSite: List<Review>? = null,
    val reviewcount: Int? = null,
    val watchurls: List<WatchUrl>? = null,
    /**
     * On an episode page (typa tvEpisode): its series {id, nama, typa, poster_path_small, ...};
     * {} on other titles. Kept as JSON so an unexpected shape never breaks the page: read it
     * with [EpisodeLinks.seriesOf].
     */
    val maintitle: JsonElement? = null,
    /** On an episode page: {id, titleid, episodeid, seasonnum, episodenum}; {} on other titles. */
    val episodeinfo: JsonElement? = null,
    /**
     * On a series page: each episode's watch links, [{episodeid, id, source, viewcost, logo,
     * provider}] (missing or [] on most titles). Kept as JSON: read with [EpisodeWatch].
     */
    val episodewatch: JsonElement? = null,
    /** The “Watch episodes” section, worked out once when the page is read ([EpisodeWatch.prepared]); not in the JSON. */
    @Transient
    val watchEpisodes: EpisodeWatchModel? = null,
    /**
     * Episode keys with a free watch link ([EpisodeWatch.freeEpisodeKeys]), or null when the page
     * has no episodewatch list; not in the JSON.
     */
    @Transient
    val freeEpisodeKeys: Set<String>? = null
)

@Serializable
data class TitleData(
    val overview: String? = null,
    val tagline: String? = null,
    val runtime: Int? = null,
    val runtimeMinutes: String? = null,
    val startYear: String? = null,
    val endYear: String? = null,
    @SerialName("backdrop_path")
    val backdropPath: String? = null,
    @SerialName("backdrop_path_small")
    val backdropPathSmall: String? = null,
    @SerialName("poster_path")
    val posterPath: String? = null,
    @SerialName("poster_path_small")
    val posterPathSmall: String? = null,
    val homepage: String? = null,
    @SerialName("origin_country")
    val originCountry: String? = null,
    @SerialName("vote_average")
    val voteAverage: Double? = null,
    val averageRating: String? = null,
    val numVotes: String? = null,
    val budget: Long? = null,
    val revenue: Long? = null,
    val status: String? = null,
    @SerialName("release_date")
    val releaseDate: String? = null,
    @SerialName("first_air_date")
    val firstAirDate: String? = null
) {
    /** The poster to load (always the small copy, see [ImageUrls]). */
    val posterUrl: String?
        get() = ImageUrls.small(posterPathSmall, posterPath)

    /** The header image: the small backdrop, or the small poster when there is no backdrop. */
    val backdropUrl: String?
        get() = ImageUrls.small(backdropPathSmall, backdropPath) ?: posterUrl

    // Get rating as a value out of 5 stars
    val starRating: Float?
        get() {
            val rating = averageRating?.toFloatOrNull() ?: voteAverage?.toFloat()
            return rating?.let { it / 2f }
        }
    
    // Format budget/revenue as currency
    fun formatMoney(amount: Long?): String? {
        if (amount == null || amount == 0L) return null
        return when {
            amount >= 1_000_000_000 -> "$${amount / 1_000_000_000.0}B"
            amount >= 1_000_000 -> "$${amount / 1_000_000.0}M"
            amount >= 1_000 -> "$${amount / 1_000.0}K"
            else -> "$$amount"
        }
    }
}

@Serializable
data class Episode(
    val id: Long? = null,
    val episodeid: Long? = null,
    val name: String? = null,
    val nama: String? = null,  // Some responses use nama
    val seasonnum: Int? = null,
    val episodenum: Int? = null,
    @SerialName("still_path_small")
    val stillPathSmall: String? = null,
    @SerialName("still_path")
    val stillPath: String? = null,
    val episodeinfo: EpisodeInfo? = null,
    /** The costs of the episode's watch links as an older title file lists them (rarely on the episode itself). */
    val wu: JsonElement? = null
) {
    val displayName: String
        get() = "S${seasonnum ?: 0}E${episodenum ?: 0} - ${name ?: nama ?: "Episode"}"
    
    // Get still image from episodeinfo if not directly available (always the small copy)
    val resolvedStillPath: String?
        get() = ImageUrls.small(stillPathSmall, stillPath) ?: ImageUrls.small(episodeinfo?.stillPathSmall)

    /**
     * The episode's own title page: episodeid, else id, else episodeinfo.id (the website's order,
     * js/components/mediaCard.js); null when it has none (shown, but not openable).
     */
    val titleId: Long?
        get() = listOf(episodeid, id, episodeinfo?.id).firstOrNull { it != null && it > 0 }
}

@Serializable
data class EpisodeInfo(
    val id: Long? = null,
    val nama: String? = null,
    @SerialName("still_path_small")
    val stillPathSmall: String? = null,
    @SerialName("poster_path_small")
    val posterPathSmall: String? = null,
    /** The episode's year (a string or a number); orders a Watch episodes tile ([EpisodeWatch]). */
    val startYear: JsonElement? = null,
    /** The costs of the episode's watch links (["free","plus"]): its card's FREE badge without an episodewatch list. */
    val wu: JsonElement? = null
)

@Serializable
data class Video(
    val id: Long? = null,
    val nama: String? = null,
    val videokey: String? = null,
    val typa: String? = null
) {
    val youtubeThumbnail: String?
        get() = videokey?.let { "https://img.youtube.com/vi/$it/0.jpg" }
    
    val youtubeUrl: String?
        get() = videokey?.let { "https://www.youtube.com/watch?v=$it" }
}

@Serializable
data class CastMember(
    val artistid: Long? = null,
    val name: String? = null,
    val category: String? = null,
    val characters: List<String>? = null,
    @SerialName("profile_path_small")
    val profilePathSmall: String? = null,
    @SerialName("profile_path")
    val profilePath: String? = null
) {
    /** The photo to load (always the small copy, see [ImageUrls]). */
    val profileUrl: String?
        get() = ImageUrls.small(profilePathSmall, profilePath)
}

@Serializable
data class ProductionCompany(
    val id: Long,
    val nama: String,
    @SerialName("logo_path")
    val logoPath: String? = null
) {
    val logoUrl: String?
        get() = ImageUrls.small(logoPath)
}

@Serializable
data class Collection(
    val id: Long? = null,
    val nama: String? = null,
    val others: List<TitleItem>? = null
)

@Serializable
data class Review(
    val author: String? = null,
    val content: String? = null,
    val data: String? = null, // Date string (TMDB reviews)
    val source: String? = null, // "user" or "tmdb"
    /**
     * When a member review (reviews_site) was written: unix seconds, sent as a number or a
     * numeric string (both decode). With the author it names the review in a report.
     */
    val tima: Long? = null
) {
    /**
     * The date to show: a TMDB review's own date (its first 10 characters), else the day of a
     * member review's [tima] ("MMM d, yyyy" in [locale], like the Lists tab), else null.
     */
    fun dateText(locale: Locale, zone: TimeZone = TimeZone.getDefault()): String? {
        data?.trim()?.takeIf { it.isNotEmpty() }?.let { return it.take(10) }
        val seconds = tima?.takeIf { it > 0 } ?: return null
        return SimpleDateFormat("MMM d, yyyy", locale).apply { timeZone = zone }.format(Date(seconds * 1000))
    }
}

/** Why a review is reported: [value] is what the site expects (func=report), [label] what the user reads. */
enum class ReviewReportReason(val value: String, val label: String) {
    SPAM("spam", "Spam"),
    HARASSMENT("harassment", "Harassment or hate"),
    SEXUAL("sexual", "Sexual content"),
    SPOILERS("spoilers", "Spoilers"),
    OTHER("other", "Something else")
}

/**
 * Reporting a review to the site (POST getdata.php func=report do=put, inputs/getdata.php
 * putData::report). The site names a review the way the title JSON lists it: a member review by
 * the title id, its [Review.tima] and its author; a TMDB review by the title id, its author and
 * its date (optional).
 */
object ReviewReports {
    /** The site refuses longer author names (mb_strlen, so counted in code points). */
    const val MAX_AUTHOR_LENGTH = 100

    private val SITE_DATE = Regex("""\d{4}-\d{2}-\d{2}([ T]\d{2}:\d{2}(:\d{2})?)?""")
    private val DAY = Regex("""\d{4}-\d{2}-\d{2}""")

    /** PHP's trim() set: the site trims the author with it before looking the review up. */
    private const val PHP_TRIM = " \t\n\r\u0000\u000B"

    /** A member review (from reviews_site; the title page marks them "user"). */
    fun isMember(review: Review): Boolean = review.source == "user"

    /**
     * The author as the site looks it up (trimmed like PHP's trim(), so a name with other
     * spaces around it still matches), or null when the site couldn't take it (empty or too long).
     */
    fun authorOf(review: Review): String? {
        val author = review.author?.trim { it in PHP_TRIM }?.takeIf { it.isNotEmpty() } ?: return null
        return author.takeIf { it.codePointCount(0, it.length) <= MAX_AUTHOR_LENGTH }
    }

    /**
     * The date the site accepts for a TMDB review: [data] when it is yyyy-MM-dd (optionally with
     * a time), else its first 10 characters when they are yyyy-MM-dd, else "" (no date).
     */
    fun tmdbDate(data: String?): String {
        val text = data?.trim().orEmpty()
        if (SITE_DATE.matches(text)) return text
        val day = text.take(10)
        return if (DAY.matches(day)) day else ""
    }

    /** Can the site identify this review (so it can be reported from the app)? */
    fun canSend(review: Review): Boolean =
        authorOf(review) != null && (!isMember(review) || (review.tima ?: 0L) > 0L)

    /** The form fields of a report, or null when the site couldn't identify the review ([canSend]). */
    fun fields(titleId: Long, review: Review, reason: ReviewReportReason): Map<String, String>? {
        if (titleId <= 0 || !canSend(review)) return null
        val author = authorOf(review) ?: return null
        val fields = linkedMapOf(
            "func" to "report",
            "do" to "put",
            "titleid" to titleId.toString(),
            "reason" to reason.value,
            "author" to author
        )
        if (isMember(review)) {
            fields["tima"] = review.tima.toString()
        } else {
            fields["source"] = "tmdb"
            fields["date"] = tmdbDate(review.data)
        }
        return fields
    }
}

@Serializable
data class WatchUrl(
    val id: Long,
    val titleid: Long? = null,
    val source: String? = null,
    val viewcost: String? = null, // free, sub, buy, rent
    val pageurl: String? = null,
    val logo: String? = null,
    val imageurl: String? = null
) {
    val displayName: String
        get() = source?.replace("_", " ")?.replaceFirstChar { it.uppercase() } ?: "Watch"
    
    val isFree: Boolean
        get() = viewcost == "free"

    val logoUrl: String?
        get() = ImageUrls.normalize(logo)

    /**
     * The link to open when the user taps this option: the site's click redirect
     * (https://watchwhatwhere.com/watch/<base64 {"id":titleId,"wid":id}>, inputs/watch.php), the
     * same link the website uses. The site counts the click, refuses titles hidden since this
     * page was saved, and redirects to [pageurl]. Falls back to [pageurl] without a title id.
     */
    val clickUrl: String?
        get() {
            if (pageurl.isNullOrBlank()) return null
            val title = titleid ?: return pageurl
            return WATCH_REDIRECT_BASE + "{\"id\":$title,\"wid\":$id}".encodeUtf8().base64()
        }
}

private const val WATCH_REDIRECT_BASE = "https://watchwhatwhere.com/watch/"
