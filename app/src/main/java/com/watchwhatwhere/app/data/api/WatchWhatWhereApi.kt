package com.watchwhatwhere.app.data.api

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Field
import retrofit2.http.FieldMap
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * The site's API. Public data is read with GETs (/jsonc/..., cacheable by Cloudflare and by the
 * app's HTTP cache); everything personal is a POST to inputs/getdata.php (CSRF header added by
 * CsrfInterceptor). Public replies come back raw ([Response] of [ResponseBody]): the repositories
 * read them with SiteJson, because the site's shapes vary ({} for an empty list, HTTP 200
 * {"error":true} for a hidden title, [] for an empty map).
 */
interface WatchWhatWhereApi {

    // ─────────────────────────────────────────────
    // Auth endpoints (still POST to getdata.php)
    // ─────────────────────────────────────────────

    /**
     * Check the current session. Returns myinfo if a valid login cookie exists.
     * Returns empty body if no session, so we use ResponseBody to handle it.
     */
    @FormUrlEncoded
    @POST("inputs/getdata.php")
    suspend fun checkSession(
        @Field("func") func: String = "login",
        @Field("do") doAction: String = "get"
    ): ResponseBody

    /**
     * Login with an OAuth provider. Sends provider-specific fields to the server.
     */
    @FormUrlEncoded
    @POST("inputs/getdata.php")
    suspend fun loginWithProvider(
        @Field("func") func: String = "login",
        @Field("do") doAction: String = "get",
        @FieldMap fields: Map<String, String>
    ): ResponseBody

    /**
     * End the session on the server (deletes its token file) and clear the session cookies.
     */
    @FormUrlEncoded
    @POST("inputs/getdata.php")
    suspend fun logout(
        @Field("func") func: String = "logout",
        @Field("do") doAction: String = "get"
    ): Response<ResponseBody>

    /**
     * Redeem a one-time sign-in ticket from https://watchwhatwhere.com/app-login
     * (server: inputs/app_auth.php). Sets the session cookies on success: {"ok":true}.
     */
    @FormUrlEncoded
    @POST("inputs/app_auth.php")
    suspend fun redeemSignInTicket(
        @Field("action") action: String = "redeem",
        @Field("app") app: String,
        @Field("ticket") ticket: String,
        @Field("verifier") verifier: String
    ): Response<ResponseBody>

    // ─────────────────────────────────────────────
    // Public data endpoints (GET /jsonc/...)
    // ─────────────────────────────────────────────

    /** Home page rows: {"trend":[...],"movie":[...],...}. */
    @GET("jsonc/home")
    suspend fun getHome(): Response<ResponseBody>

    /** First block of a type list (same as offset 0; the URL the website uses, so the edge cache is shared). */
    @GET("jsonc/type/{type}")
    suspend fun getTypes(
        @Path("type") type: String
    ): Response<ResponseBody>

    /** First block of a type list in one genre. */
    @GET("jsonc/type/{type}/{genre}")
    suspend fun getTypesWithGenre(
        @Path("type") type: String,
        @Path("genre") genre: String
    ): Response<ResponseBody>

    /** Block of a type list starting at [offset] (a multiple of the page size, 100). */
    @GET("jsonc/type/{type}/{offset}")
    suspend fun getTypesWithOffset(
        @Path("type") type: String,
        @Path("offset") offset: Int
    ): Response<ResponseBody>

    @GET("jsonc/type/{type}/{genre}/{offset}")
    suspend fun getTypesWithGenreAndOffset(
        @Path("type") type: String,
        @Path("genre") genre: String,
        @Path("offset") offset: Int
    ): Response<ResponseBody>

    /** Titles of a production company. */
    @GET("jsonc/prod/{companyId}")
    suspend fun getProdCompanyTitles(
        @Path("companyId") companyId: Long
    ): Response<ResponseBody>

    @GET("jsonc/prod/{companyId}/{offset}")
    suspend fun getProdCompanyTitlesWithOffset(
        @Path("companyId") companyId: Long,
        @Path("offset") offset: Int
    ): Response<ResponseBody>

    /**
     * A production company's info header (spec F9): {id, nama, logo_path, logo_path_small,
     * origin_country, homepage, description}; {} when the site has none.
     */
    @GET("jsonc/prod/{companyId}/info")
    suspend fun getProdCompanyInfo(
        @Path("companyId") companyId: Long
    ): Response<ResponseBody>

    /** A title page; HTTP 200 {"error":true,"a":1} when it is hidden or doesn't exist. */
    @GET("jsonc/title/{titleId}")
    suspend fun getTitleDetail(
        @Path("titleId") titleId: String
    ): Response<ResponseBody>

    /** An artist page; HTTP 200 {"error":true,"a":1} when hidden or unknown. */
    @GET("jsonc/artist/{artistId}")
    suspend fun getArtist(
        @Path("artistId") artistId: String
    ): Response<ResponseBody>

    // ─────────────────────────────────────────────
    // Search (GET /jsonc/search?q=, server: inputs/getsearchjson.php)
    // ─────────────────────────────────────────────

    /**
     * Titles and artists matching [query] (artists have typa "artist"). Limited to 30 searches a
     * minute per connection: HTTP 429 {"error":"rate_limited"} after that. A copy up to 10
     * minutes old may come from the HTTP cache (repeated searches don't count against the limit).
     */
    @Headers("Cache-Control: max-age=600")
    @GET("jsonc/search")
    suspend fun search(
        @Query("q") query: String
    ): Response<ResponseBody>

    // ─────────────────────────────────────────────
    // Profile, Tags, Reviews, Lists (POST to getdata.php)
    // ─────────────────────────────────────────────

    /**
     * Generic POST action for profile, tag, review, report, userlist and provpref (read the reply
     * with SiteJson.actionReply: refusals are HTTP 200 {"success":false,...}), and for the public
     * viewlist and viewuserlist (read with PublicListsJson). All share the same getdata.php
     * endpoint with different func/do/dowhat params.
     */
    @FormUrlEncoded
    @POST("inputs/getdata.php")
    suspend fun postAction(
        @FieldMap fields: Map<String, String>
    ): ResponseBody

    // ─────────────────────────────────────────────
    // Other people's lists (no sign-in needed; read with PublicListsJson)
    // ─────────────────────────────────────────────

    /**
     * Community Lists: page [page] (from 1, 30 lists a page) of the public lists with at least
     * one title, most recently changed first. The site doesn't check CSRF here; the header goes
     * with every POST anyway (CsrfInterceptor).
     */
    @FormUrlEncoded
    @POST("inputs/getpubliclists.php")
    suspend fun getPublicLists(
        @Field("page") page: Int
    ): ResponseBody

    /**
     * A member's public profile by their user [hash]: name, photo, public lists, and whether
     * their watch and seen lists are public. No CSRF check on the site either.
     */
    @FormUrlEncoded
    @POST("inputs/getpublicprofile.php")
    suspend fun getPublicProfile(
        @Field("hash") hash: String
    ): ResponseBody

    // ─────────────────────────────────────────────
    // Provider titles (GET /jsonc/prov/{source})
    // ─────────────────────────────────────────────

    /** Titles available on a streaming service. */
    @GET("jsonc/prov/{source}")
    suspend fun getProviderTitles(
        @Path("source") source: String
    ): Response<ResponseBody>

    @GET("jsonc/prov/{source}/{genre}")
    suspend fun getProviderTitlesWithGenre(
        @Path("source") source: String,
        @Path("genre") genre: String
    ): Response<ResponseBody>

    @GET("jsonc/prov/{source}/{offset}")
    suspend fun getProviderTitlesWithOffsetOnly(
        @Path("source") source: String,
        @Path("offset") offset: Int
    ): Response<ResponseBody>

    @GET("jsonc/prov/{source}/{genre}/{offset}")
    suspend fun getProviderTitlesWithOffset(
        @Path("source") source: String,
        @Path("genre") genre: String,
        @Path("offset") offset: Int
    ): Response<ResponseBody>

    /**
     * A streaming service's info header (spec F9): {source, nama, logo, homepage, description};
     * {} when the site has none.
     */
    @GET("jsonc/prov/{source}/info")
    suspend fun getProviderInfo(
        @Path("source") source: String
    ): Response<ResponseBody>

    // ─────────────────────────────────────────────
    // Unmatched titles (GET /jsonc/unmatched/{offset}, static files)
    // ─────────────────────────────────────────────

    /**
     * Watch links not matched to a title yet (spec F13), from [offset] (0, 100, 200...): a JSON
     * array of up to 100 {title, releasedate, source, pageurl, actors, description, imageurl,
     * viewcost}; HTTP 404 past the end.
     */
    @GET("jsonc/unmatched/{offset}")
    suspend fun getUnmatched(
        @Path("offset") offset: Int
    ): Response<ResponseBody>
}
