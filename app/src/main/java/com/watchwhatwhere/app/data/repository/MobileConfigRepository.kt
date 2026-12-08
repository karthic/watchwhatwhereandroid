package com.watchwhatwhere.app.data.repository

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit
import com.watchwhatwhere.app.data.api.MobileConfigApi
import com.watchwhatwhere.app.data.model.MobileConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository for fetching and caching the remote mobile config.
 * - loadLocal(): last fetched copy (SharedPreferences) or the bundled asset, instantly
 * - refresh(): the live https://watchwhatwhere.com/mobileconfig.json, at start and again when the
 *   app comes back to the front after 15 minutes ([SessionCheckPolicy])
 * - Falls back to cached config on network failure
 * - Exposes a StateFlow<MobileConfig> for reactive access
 * - Remembers which app.version the "new version available" banner was dismissed for
 */
@Singleton
class MobileConfigRepository @Inject constructor(
    private val api: MobileConfigApi,
    private val json: Json,
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "MobileConfigRepo"
        private const val PREFS_NAME = "mobile_config_prefs"
        private const val KEY_CONFIG_JSON = "config_json"
        private const val KEY_LAST_FETCH = "last_fetch_timestamp"
        private const val KEY_UPDATE_BANNER_DISMISSED = "update_banner_dismissed_version"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow<MobileConfig?>(null)
    val config: StateFlow<MobileConfig?> = _config.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /** When the live config was last fetched in this run ([SystemClock.elapsedRealtime]), or null. */
    @Volatile
    var lastRefreshAt: Long? = null
        private set

    /**
     * Load the config from disk (last fetched copy, or the bundled default) without touching
     * the network, so startup never waits for it. Safe to call more than once.
     */
    suspend fun loadLocal() = withContext(Dispatchers.IO) {
        if (_config.value != null) return@withContext
        loadFromCache()
        if (_config.value == null) loadBundledDefault()
    }

    /** Fetch the live config from the server (small, and cached by Cloudflare). */
    suspend fun refresh(): Result<MobileConfig> {
        _isLoading.value = true
        try {
            return fetchFromNetwork()
        } finally {
            _isLoading.value = false
        }
    }

    /**
     * Force a refresh from the network, regardless of cache age.
     */
    suspend fun forceRefresh(): Result<MobileConfig> = refresh()

    /**
     * Fetch config from the network and cache it.
     */
    private suspend fun fetchFromNetwork(): Result<MobileConfig> = withContext(Dispatchers.IO) {
        try {
            val config = sanitize(api.getConfig())
            // Cache the raw JSON
            val configJson = json.encodeToString(config)
            prefs.edit {
                putString(KEY_CONFIG_JSON, configJson)
                putLong(KEY_LAST_FETCH, System.currentTimeMillis())
            }
            _config.value = config
            lastRefreshAt = SystemClock.elapsedRealtime()
            Log.d(TAG, "Config fetched from network: v${config.app.version}, minVersion=${config.app.minVersion}")
            Result.success(config)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch config from network", e)
            // If we have no cached config at all, load from bundled asset
            if (_config.value == null) {
                loadBundledDefault()
            }
            Result.failure(e)
        }
    }

    /**
     * Load config from SharedPreferences cache.
     */
    private fun loadFromCache() {
        val cachedJson = prefs.getString(KEY_CONFIG_JSON, null) ?: return
        try {
            val config = sanitize(json.decodeFromString<MobileConfig>(cachedJson))
            _config.value = config
            Log.d(TAG, "Config loaded from cache: v${config.app.version}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse cached config", e)
        }
    }

    /**
     * Load the bundled mobileconfig.json from assets as the default config.
     * This ensures the app always has a complete config even on first launch
     * with no network and no cache.
     */
    private fun loadBundledDefault() {
        try {
            val assetJson = context.assets.open("mobileconfig.json").bufferedReader().use { it.readText() }
            val config = sanitize(json.decodeFromString<MobileConfig>(assetJson))
            _config.value = config
            Log.d(TAG, "Config loaded from bundled asset: v${config.app.version}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load bundled config, using Kotlin defaults", e)
            _config.value = MobileConfig()
        }
    }

    /**
     * Compare two version names ("1.0.6" vs "1.1.0"). Returns true if [current] is lower than
     * [minimum]. Suffixes such as "-debug" are ignored.
     */
    fun isUpdateRequired(current: String, minimum: String): Boolean = Versions.isUpdateRequired(current, minimum)

    /**
     * Adjust a config for the app: the "Adult" genre is never offered (Google Play policy
     * on sexual content), whatever the server's list says.
     */
    private fun sanitize(config: MobileConfig): MobileConfig =
        config.copy(content = config.content.copy(genres = config.content.genres.filterNot { it.equals("Adult", ignoreCase = true) }))

    /** The app.version the user dismissed the "new version available" banner for, or null. */
    fun dismissedUpdateVersion(): String? = prefs.getString(KEY_UPDATE_BANNER_DISMISSED, null)

    /** Don't offer [version] again (the banner returns for another, newer app.version). */
    fun dismissUpdateBanner(version: String) {
        prefs.edit { putString(KEY_UPDATE_BANNER_DISMISSED, version.trim()) }
    }

    /**
     * Get the store URL to open for updates.
     * Falls back to the Play Store listing if the config has no store URL.
     */
    fun getUpdateUrl(): String {
        val config = _config.value ?: return "https://play.google.com/store/apps/details?id=com.watchwhatwhere.app"
        return config.app.playStoreUrl.ifBlank {
            "https://play.google.com/store/apps/details?id=com.watchwhatwhere.app"
        }
    }
}

/** Version-name comparison for the forced-update check and the update banner. */
object Versions {
    /**
     * True if [current] ("1.0.6") is lower than [minimum] ("1.1.0"). Suffixes such as "-debug"
     * are ignored, missing parts count as 0, and unreadable parts as 0.
     */
    fun isUpdateRequired(current: String, minimum: String): Boolean {
        fun parts(v: String) = v.trim().substringBefore('-').split(".").map { p -> p.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        val currentParts = parts(current)
        val minimumParts = parts(minimum)
        val maxLen = maxOf(currentParts.size, minimumParts.size)
        for (i in 0 until maxLen) {
            val c = currentParts.getOrElse(i) { 0 }
            val m = minimumParts.getOrElse(i) { 0 }
            if (c < m) return true
            if (c > m) return false
        }
        return false // equal
    }
}

/**
 * The "A new version of WatchWhatWhere is available." banner (spec F2): offered while the installed
 * version is below the config's app.version ([latest]), unless the forced-update screen shows
 * (below [minVersion]) or the user dismissed this very app.version ([dismissed]).
 */
object UpdateBanner {
    fun shouldShow(installed: String, latest: String, minVersion: String, dismissed: String?): Boolean {
        val target = latest.trim()
        if (target.isEmpty() || !Versions.isUpdateRequired(installed, target)) return false
        if (Versions.isUpdateRequired(installed, minVersion)) return false
        return dismissed?.trim() != target
    }
}
