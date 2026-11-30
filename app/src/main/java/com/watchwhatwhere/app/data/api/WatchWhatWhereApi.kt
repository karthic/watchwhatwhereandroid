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
     * Generic POST action for profile, tag, review, report, userlist, viewlist, provpref endpoints.
     * All share the same getdata.php endpoint but with different func/do/dowhat params.
     * Read the reply with SiteJson.actionReply (refusals are HTTP 200 {"success":false,...}).
     */
    @FormUrlEncoded
    @POST("inputs/getdata.php")
    suspend fun postAction(
        @FieldMap fields: Map<String, String>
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
}
