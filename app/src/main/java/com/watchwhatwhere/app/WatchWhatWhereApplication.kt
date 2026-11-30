package com.watchwhatwhere.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Provider

@HiltAndroidApp
class WatchWhatWhereApplication : Application(), ImageLoaderFactory {

    // The app's OkHttpClient (same connection pool, User-Agent; images are public, so the
    // cookie jar only ever sends the CSRF cookie to our own host).
    @Inject lateinit var okHttpClient: Provider<OkHttpClient>

    /**
     * Posters and backdrops are kept on disk (250 MB, least recently used first) so pages seen
     * before still show their images offline. Image URLs are content-hashed file names that
     * never change, so a cached copy is always used instead of revalidating with the server.
     */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient { okHttpClient.get() }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(250L * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
}
