package com.watchwhatwhere.app.data.api

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.FieldMap
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * Watch Rooms over HTTP (spec F14.2). Every rooms.php call is a form POST with the CSRF header
 * (CsrfInterceptor; the site checks it on every dowhat, listrooms and getguestauth included) and
 * the session cookie when signed in. Replies come back raw: RoomsJson reads them, and the token
 * calls also need the reply's Date header (the room clock).
 */
interface RoomsApi {

    /**
     * POST inputs/rooms.php with dowhat=listrooms | getguestauth | getauth | createroom | joinroom |
     * updateroom | deleteroom | togglefavorite and that call's fields.
     */
    @FormUrlEncoded
    @POST("inputs/rooms.php")
    suspend fun rooms(@FieldMap fields: Map<String, String>): Response<ResponseBody>

    /** Online counts of the rooms the requester may see: {"<hash>": <count>, ...} or {}. No CSRF (GET). */
    @GET("inputs/room_counts.php")
    suspend fun roomCounts(): Response<ResponseBody>

    /**
     * YouTube details through the site: dowhat=video_title&id=<11 chars> → {"success":true,"title"};
     * dowhat=playlist&id=<playlist id> → {"success":true,"videos":[{video_id,title}]} or {"error"}.
     */
    @GET("inputs/youtube.php")
    suspend fun youtube(@Query("dowhat") dowhat: String, @Query("id") id: String): Response<ResponseBody>
}
