package com.watchwhatwhere.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Artist/Person detail response
 */
@Serializable
data class ArtistDetail(
    val id: Long,
    val nama: String,
    val data: ArtistData? = null,
    val princ: List<ArtistCredit>? = null
)

@Serializable
data class ArtistData(
    val biography: String? = null,
    val birthday: String? = null,
    val deathday: String? = null,
    @SerialName("place_of_birth")
    val placeOfBirth: String? = null,
    val gender: String? = null,
    @SerialName("known_for_department")
    val knownForDepartment: String? = null,
    val primaryProfession: String? = null,
    @SerialName("tmdb_also_known_as")
    val alsoKnownAs: String? = null,
    @SerialName("profile_path")
    val profilePath: String? = null,
    @SerialName("profile_path_small")
    val profilePathSmall: String? = null
) {
    /** The photo to load (always the small copy, see [ImageUrls]). */
    val profileUrl: String?
        get() = ImageUrls.small(profilePathSmall, profilePath)
}

@Serializable
data class ArtistCredit(
    val category: String? = null,
    val titleid: Long? = null,
    val name: String? = null,
    val data: TitleItem? = null
)

/**
 * One row of GET /jsonc/search?q= (server: inputs/getsearchjson.php). Titles carry
 * poster_path (already the small copy) and startYear; artists come back in the same array with
 * typa "artist" and a profile_path instead. Ids and ratings are strings.
 */
@Serializable
data class SearchResult(
    val id: String,
    val typa: String,
    val nama: String,
    @SerialName("poster_path")
    val posterPath: String? = null,
    @SerialName("profile_path")
    val profilePath: String? = null,
    val startYear: String? = null,
    val rating: String? = null
) {
    val isArtist: Boolean
        get() = typa == "artist"

    fun toTitleItem(): TitleItem? = id.toLongOrNull()?.let {
        TitleItem(
            id = it,
            nama = nama,
            typa = typa,
            posterPathSmall = posterPath?.takeIf { p -> p.isNotBlank() },
            startYear = startYear?.takeIf { y -> y.isNotBlank() },
            rating = rating?.toDoubleOrNull()
        )
    }

    fun toArtistResult(): ArtistSearchResult? = id.toLongOrNull()?.let {
        ArtistSearchResult(id = it, name = nama, profilePath = profilePath?.takeIf { p -> p.isNotBlank() })
    }
}

/** An artist found by search: open it with the artist screen (its id is an artist id, not a title id). */
data class ArtistSearchResult(
    val id: Long,
    val name: String,
    val profilePath: String? = null
) {
    val profileUrl: String?
        get() = ImageUrls.small(profilePath)
}
