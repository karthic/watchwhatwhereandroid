package com.watchwhatwhere.app.data.api

import kotlinx.serialization.Serializable
import retrofit2.Response
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST

/** Phone-app handoff endpoints on the site (server: inputs/app_auth.php, inputs/app_auth_lib.php). */
interface AppAuthApi {
    /**
     * Trade the app's session for a 60-second, single-use link that signs the browser in and
     * opens [next] (/delete, /privacy, /tos or /contact). The page asks "Continue as <name>"
     * before anything happens.
     */
    @FormUrlEncoded
    @POST("inputs/app_auth.php")
    suspend fun webMint(
        @Field("action") action: String = "webmint",
        @Field("app") app: String,
        @Field("next") next: String
    ): Response<WebMintResponse>
}

@Serializable
data class WebMintResponse(
    val ok: Boolean? = null,
    val url: String? = null,
    val error: String? = null
)
