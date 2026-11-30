package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.BuildConfig
import com.watchwhatwhere.app.data.api.AppAuthApi
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.di.SITE_BASE_URL
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Opens site pages that need the person signed in on the website (account deletion) already
 * signed in: the app asks the server for a one-time /app-web link with its own session. Falls
 * back to the plain page when that isn't possible (signed out, offline, server refused).
 */
@Singleton
class WebHandoff @Inject constructor(
    private val api: AppAuthApi,
    private val auth: AuthRepository
) {
    suspend fun urlFor(path: String): String {
        val plain = SITE_BASE_URL.trimEnd('/') + path
        if (auth.authState.value !is AuthState.Authenticated) return plain
        return try {
            val body = api.webMint(app = BuildConfig.APP_LOGIN_APP, next = path).body()
            val url = body?.url
            if (body?.ok == true && url != null && url.startsWith(SITE_BASE_URL + "app-web?t=")) url else plain
        } catch (e: Exception) {
            plain
        }
    }
}
