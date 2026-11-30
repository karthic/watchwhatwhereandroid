package com.watchwhatwhere.app.di

import android.content.Context
import android.os.Build
import com.watchwhatwhere.app.BuildConfig
import com.watchwhatwhere.app.data.api.MobileConfigApi
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** The site the app talks to. */
const val SITE_BASE_URL = "https://watchwhatwhere.com/"

/**
 * Cookie store for the site session (loginname, wwlogged) and the CSRF token.
 *
 * Kept by the app itself in no-backup storage, not in the WebView cookie database: nothing
 * else needs these cookies, it can't fail on devices with a missing/updating WebView, and the
 * session is never copied to another device. Session cookies (no expiry) live in memory only.
 */
@Singleton
class PersistentCookieJar @Inject constructor(
    @ApplicationContext context: Context,
    private val json: Json
) : CookieJar {

    @Serializable
    private data class StoredCookie(
        val name: String,
        val value: String,
        val expiresAt: Long,
        val domain: String,
        val path: String,
        val secure: Boolean,
        val httpOnly: Boolean,
        val hostOnly: Boolean
    )

    private val file = File(context.noBackupFilesDir, "cookies.json")
    private val lock = Any()
    private var cookies: MutableList<Cookie>? = null

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        synchronized(lock) {
            val all = loadLocked()
            val now = System.currentTimeMillis()
            for (cookie in cookies) {
                all.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
                if (cookie.expiresAt > now) all.add(cookie)
            }
            persistLocked(all)
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        val all = loadLocked()
        val now = System.currentTimeMillis()
        if (all.removeAll { it.expiresAt <= now }) persistLocked(all)
        all.filter { it.matches(url) }
    }

    /** Value of a cookie that would be sent to [url], or null. */
    fun value(url: HttpUrl, name: String): String? =
        loadForRequest(url).firstOrNull { it.name == name }?.value

    /** Remove the named cookies (all cookies when [names] is null). */
    fun clear(names: Set<String>? = null) = synchronized(lock) {
        val all = loadLocked()
        if (names == null) all.clear() else all.removeAll { it.name in names }
        persistLocked(all)
    }

    private fun loadLocked(): MutableList<Cookie> {
        cookies?.let { return it }
        val loaded = try {
            if (file.exists()) {
                json.decodeFromString<List<StoredCookie>>(file.readText()).map { s ->
                    Cookie.Builder()
                        .name(s.name)
                        .value(s.value)
                        .expiresAt(s.expiresAt)
                        .path(s.path)
                        .apply {
                            if (s.hostOnly) hostOnlyDomain(s.domain) else domain(s.domain)
                            if (s.secure) secure()
                            if (s.httpOnly) httpOnly()
                        }
                        .build()
                }.toMutableList()
            } else {
                mutableListOf()
            }
        } catch (e: Exception) {
            // Unreadable store: start empty (the user signs in again).
            mutableListOf()
        }
        cookies = loaded
        return loaded
    }

    private fun persistLocked(all: List<Cookie>) {
        val stored = all.filter { it.persistent }.map {
            StoredCookie(it.name, it.value, it.expiresAt, it.domain, it.path, it.secure, it.httpOnly, it.hostOnly)
        }
        try {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(stored))
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        } catch (_: Exception) {
            // Cookies stay in memory for this run.
        }
    }
}

/**
 * The site checks a double-submit CSRF token on every POST (inputs/csrf.php): cookie
 * csrf_token (64 hex) and the same value in the X-CSRF-Token header. Like the website's
 * js/api.js, the app creates the cookie itself when it has none.
 */
class CsrfInterceptor(private val cookieJar: PersistentCookieJar) : Interceptor {
    private val random = SecureRandom()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.method == "GET" || request.method == "HEAD" || request.url.host != SITE_HOST) {
            return chain.proceed(request)
        }
        val token = ensureToken(request.url)
        return chain.proceed(request.newBuilder().header("X-CSRF-Token", token).build())
    }

    @Synchronized
    private fun ensureToken(url: HttpUrl): String {
        cookieJar.value(url, "csrf_token")?.takeIf { HEX64.matches(it) }?.let { return it }
        val bytes = ByteArray(32).also(random::nextBytes)
        val token = bytes.joinToString("") { "%02x".format(it) }
        val cookie = Cookie.Builder()
            .name("csrf_token")
            .value(token)
            .hostOnlyDomain(SITE_HOST)
            .path("/")
            .secure()
            .expiresAt(System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000)
            .build()
        cookieJar.saveFromResponse(SITE_BASE_URL.toHttpUrl(), listOf(cookie))
        return token
    }

    companion object {
        private val SITE_HOST = SITE_BASE_URL.toHttpUrl().host
        private val HEX64 = Regex("^[a-f0-9]{64}$")
    }
}

/**
 * The site's JSON GETs are read through the HTTP cache only to revalidate: a stored copy is
 * re-checked with the server every time (If-None-Match / If-Modified-Since, answered 304 by
 * Cloudflare without the body), never shown unchecked. Showing saved copies offline is the
 * repositories' job (ResponseCache). Without this, OkHttp would treat files with an old
 * Last-Modified and no Cache-Control (mobileconfig.json) as fresh for weeks. A request that sets
 * its own Cache-Control (search) keeps it.
 */
class RevalidateInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.method != "GET" || request.header("Cache-Control") != null) return chain.proceed(request)
        return chain.proceed(request.newBuilder().cacheControl(ALWAYS_REVALIDATE).build())
    }

    private companion object {
        val ALWAYS_REVALIDATE: CacheControl = CacheControl.Builder().maxAge(0, TimeUnit.SECONDS).build()
    }
}

/** Identifies the app to the server (its logs and Cloudflare rules). */
class UserAgentInterceptor : Interceptor {
    private val userAgent = userAgent(BuildConfig.VERSION_NAME, Build.VERSION.RELEASE, Build.MODEL)

    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())

    companion object {
        /**
         * The User-Agent value, safe for an HTTP header. OkHttp throws on any header character
         * other than '\t' and ' '..'~' (on its dispatcher thread, which kills the app), and some
         * phones have non-ASCII model names such as "红米 Note 12": every other character
         * becomes '_'.
         */
        fun userAgent(versionName: String, androidRelease: String?, model: String?): String =
            headerSafe("WatchWhatWhere-Android/$versionName (Android $androidRelease; $model)")

        internal fun headerSafe(value: String): String = buildString(value.length) {
            for (c in value) append(if (c == '\t' || c in ' '..'~') c else '_')
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        explicitNulls = false
    }

    @Provides
    @Singleton
    fun provideCookieJar(jar: PersistentCookieJar): CookieJar = jar

    @Provides
    @Singleton
    fun provideOkHttpClient(cookieJar: PersistentCookieJar): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .addInterceptor(UserAgentInterceptor())
            .addInterceptor(CsrfInterceptor(cookieJar))
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
        if (BuildConfig.DEBUG) {
            // Request lines only, and never in release builds (URLs and cookies stay out of logcat).
            builder.addInterceptor(HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("Cookie")
                redactHeader("Set-Cookie")
                redactHeader("X-CSRF-Token")
            })
        }
        return builder.build()
    }

    /**
     * The API uses the app's client plus a small HTTP disk cache (20 MB, least recently used
     * first), so unchanged JSON costs a 304 instead of a download. Images (Coil) use the plain
     * client: they have their own disk cache.
     */
    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, json: Json, @ApplicationContext context: Context): Retrofit {
        val apiClient = okHttpClient.newBuilder()
            .cache(Cache(File(context.cacheDir, "http"), HTTP_CACHE_BYTES))
            .addInterceptor(RevalidateInterceptor())
            .build()
        return Retrofit.Builder()
            .baseUrl(SITE_BASE_URL)
            .client(apiClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    private const val HTTP_CACHE_BYTES = 20L * 1024 * 1024

    @Provides
    @Singleton
    fun provideWatchWhatWhereApi(retrofit: Retrofit): WatchWhatWhereApi =
        retrofit.create(WatchWhatWhereApi::class.java)

    @Provides
    @Singleton
    fun provideMobileConfigApi(retrofit: Retrofit): MobileConfigApi =
        retrofit.create(MobileConfigApi::class.java)
}
