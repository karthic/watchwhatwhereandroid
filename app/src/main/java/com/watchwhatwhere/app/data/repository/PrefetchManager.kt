package com.watchwhatwhere.app.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.PowerManager
import android.util.Log
import androidx.core.content.edit
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.watchwhatwhere.app.data.model.TitleDetail
import com.watchwhatwhere.app.data.net.ConnectivityObserver
import com.watchwhatwhere.app.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Saves the first home titles (and their small images) on the phone so they open instantly and
 * offline. Deliberately small and polite:
 *  - at most once a day, for the first [MAX_TITLES] titles of the home page (no adult titles),
 *    titles saved less than a day ago are skipped;
 *  - small images only: poster, backdrop and the first few cast photos;
 *  - only on an unmetered, working (validated) network, not with Data Saver on, not in Battery
 *    Saver and not on a low battery; checked again before every item, so it stops as soon as
 *    that changes;
 *  - one item at a time on Dispatchers.IO, cancellable ([cancel]); no polling: it runs when the
 *    home page has loaded.
 */
@Singleton
class PrefetchManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val titleRepository: TitleRepository,
    private val connectivity: ConnectivityObserver,
    private val adultFilter: AdultFilter,
    @ApplicationScope private val appScope: CoroutineScope
) {
    companion object {
        private const val TAG = "PrefetchManager"
        private const val PREFS_NAME = "prefetch_prefs"
        private const val KEY_LAST_RUN = "last_run_at"
        const val MAX_TITLES = 60
        const val CAST_PHOTOS_PER_TITLE = 6
        const val INTERVAL_MS = 24L * 60 * 60 * 1000
        private const val LOW_BATTERY_PERCENT = 20
        private const val IMAGE_DECODE_PX = 300
    }

    data class Status(
        val running: Boolean = false,
        val titlesDone: Int = 0,
        val titlesTotal: Int = 0,
        /** When the last run started (epoch ms), 0 = never. */
        val lastRunAt: Long = 0L
    )

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status.asStateFlow()

    private var job: Job? = null

    /** The home page loaded fresh from the site: maybe save its first titles (see the class comment). */
    fun onHomeLoaded(titleIds: List<Long>) {
        if (job?.isActive == true) return
        job = appScope.launch(Dispatchers.IO) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val lastRun = prefs.getLong(KEY_LAST_RUN, 0L)
            if (now - lastRun in 0 until INTERVAL_MS) return@launch
            if (!allowedNow()) return@launch
            adultFilter.ensureLoaded()
            val ids = titleIds.asSequence().distinct().filterNot(adultFilter::isBlocked).take(MAX_TITLES).toList()
            if (ids.isEmpty()) return@launch
            prefs.edit { putLong(KEY_LAST_RUN, now) }
            _status.value = Status(running = true, titlesTotal = ids.size, lastRunAt = now)
            try {
                for (id in ids) {
                    ensureActive()
                    if (!allowedNow()) break
                    val detail = titleRepository.prefetchTitle(id, freshForMs = INTERVAL_MS)
                    if (detail != null) {
                        for (url in smallImagesOf(detail)) {
                            ensureActive()
                            if (!allowedNow()) break
                            saveImage(url)
                        }
                    }
                    _status.update { it.copy(titlesDone = it.titlesDone + 1) }
                }
            } finally {
                _status.update { it.copy(running = false) }
                Log.d(TAG, "Prefetch finished: ${_status.value.titlesDone}/${ids.size} titles")
            }
        }
    }

    /** Stop a run in progress. */
    fun cancel() {
        job?.cancel()
    }

    private fun smallImagesOf(detail: TitleDetail): List<String> = buildList {
        detail.data?.posterUrl?.let(::add)
        detail.data?.backdropUrl?.let(::add)
        detail.princ.orEmpty().asSequence().mapNotNull { it.profileUrl }.take(CAST_PHOTOS_PER_TITLE).forEach(::add)
    }.distinct()

    private suspend fun saveImage(url: String) {
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(IMAGE_DECODE_PX)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build()
        context.imageLoader.execute(request)    // failures are just not saved
    }

    /** Unmetered working network, no Data Saver, no Battery Saver, battery not low. */
    private fun allowedNow(): Boolean {
        if (!connectivity.isUnmetered()) return false
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        if (cm.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED) return false
        if (context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true) return false
        val battery = context.getSystemService(BatteryManager::class.java) ?: return true
        val level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return battery.isCharging || level !in 0..LOW_BATTERY_PERCENT
    }
}
