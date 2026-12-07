package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.model.ArtistDetail
import com.watchwhatwhere.app.data.model.EpisodeLinks
import com.watchwhatwhere.app.data.model.TitleDetail
import com.watchwhatwhere.app.data.model.TitleItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Where the site's Adult genre lists come from (the site itself; a fake in tests). */
fun interface AdultListSource {
    /** Title ids of one block of /jsonc/type/<type>/Adult starting at [offset]; empty past the end. */
    suspend fun page(type: String, offset: Int): List<Long>
}

/**
 * Adult content is never shown in the app (Google Play policy on sexual content).
 *
 * The site has no adult flag on list entries, so this keeps a blocklist of title ids:
 *  - the ids in the site's Adult genre lists of every title type, refreshed from the site at most
 *    once a day (all pages until an empty one; these lists are only read here, never shown);
 *  - every title whose own page lists "Adult" among its genres ([recordDetail]);
 *  - [ADULT_SEED_IDS], so it works from the very first launch.
 * It is saved in no-backup storage. Every repository that returns titles filters through it, and
 * a title page with the Adult genre is shown as not available.
 */
class AdultFilter(
    private val file: File,
    private val json: Json,
    private val source: AdultListSource,
    private val pageSize: () -> Int = { DEFAULT_PAGE_SIZE },
    private val clock: () -> Long = System::currentTimeMillis,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    seed: LongArray = ADULT_SEED_IDS
) {
    @Serializable
    private data class Stored(
        /** Last complete refresh from the site (epoch ms). */
        val refreshedAt: Long = 0L,
        /** Last refresh attempt, successful or not (so a failing site isn't asked on every screen). */
        val lastAttemptAt: Long = 0L,
        /** Ids from the Adult genre lists, as of [refreshedAt]. */
        val listIds: List<Long> = emptyList(),
        /** Ids whose title page had the Adult genre. */
        val detailIds: List<Long> = emptyList()
    )

    private val seedIds: Set<Long> = seed.toHashSet()
    private val lock = Mutex()
    private val refreshLock = Mutex()
    private var stored = Stored()           // guarded by lock
    @Volatile private var loaded = false

    private val _blockedIds = MutableStateFlow(seedIds)
    /** Every blocked title id (it only grows within a session, except when a refresh replaces the list). */
    val blockedIds: StateFlow<Set<Long>> = _blockedIds.asStateFlow()

    fun isBlocked(id: Long): Boolean = id in _blockedIds.value

    /** [items] without blocked titles ([idOf] null = not a title: kept). */
    fun <T> filter(items: List<T>, idOf: (T) -> Long?): List<T> {
        val blocked = _blockedIds.value
        return if (items.none { idOf(it)?.let(blocked::contains) == true }) items
        else items.filterNot { idOf(it)?.let(blocked::contains) == true }
    }

    fun filterTitles(items: List<TitleItem>): List<TitleItem> = filter(items) { it.id }

    /** The title's own page says it is adult. */
    fun isAdult(detail: TitleDetail): Boolean =
        detail.genres?.any { it.trim().equals(ADULT_GENRE, ignoreCase = true) } == true

    /**
     * A title page with blocked titles left out of its recommendations, similar titles,
     * collections and episodes, and without the link to a blocked series.
     */
    fun clean(detail: TitleDetail): TitleDetail = detail.copy(
        rec = detail.rec?.let(::filterTitles),
        sim = detail.sim?.let(::filterTitles),
        colls = detail.colls?.map { c -> c.copy(others = c.others?.let(::filterTitles)) },
        episodes = detail.episodes?.let { episodes -> filter(episodes) { it.titleId } },
        maintitle = detail.maintitle?.takeUnless { EpisodeLinks.seriesId(it)?.let(::isBlocked) == true }
    )

    /** An artist page with blocked titles left out of the filmography. */
    fun clean(artist: ArtistDetail): ArtistDetail =
        artist.copy(princ = artist.princ?.let { credits -> filter(credits) { it.data?.id ?: it.titleid } })

    /** Read the saved list (once per process; the seed applies until then). */
    suspend fun ensureLoaded() {
        if (loaded) return
        withContext(io) {
            lock.withLock {
                if (!loaded) {
                    stored = read()
                    loaded = true
                    publish()
                }
            }
        }
    }

    /** What a title's own page said: remember adult ones (and forget ones that no longer are). */
    suspend fun recordDetail(id: Long, adult: Boolean) {
        ensureLoaded()
        withContext(io) {
            lock.withLock {
                val known = id in stored.detailIds
                if (adult == known) return@withLock
                stored = stored.copy(detailIds = if (adult) stored.detailIds + id else stored.detailIds - id)
                write(stored)
                publish()
            }
        }
    }

    /**
     * Refresh the list from the site if the last refresh is a day old (or [force]). Returns true
     * when it was refreshed. A failed refresh keeps the old list and is retried an hour later.
     */
    suspend fun refreshIfDue(force: Boolean = false): Boolean {
        ensureLoaded()
        if (!refreshLock.tryLock()) return false      // one refresh at a time
        try {
            return withContext(io) {
                val now = clock()
                val current = lock.withLock { stored }
                if (!force) {
                    val sinceRefresh = now - current.refreshedAt
                    val sinceAttempt = now - current.lastAttemptAt
                    if (sinceRefresh in 0 until REFRESH_INTERVAL_MS) return@withContext false
                    if (sinceAttempt in 0 until RETRY_AFTER_FAILURE_MS) return@withContext false
                }
                val ids = try {
                    fetchAll()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lock.withLock {
                        stored = stored.copy(lastAttemptAt = now)
                        write(stored)
                    }
                    return@withContext false
                }
                lock.withLock {
                    // No ids at all would mean the site lost its lists: keep the ones we have.
                    stored = if (ids.isEmpty()) stored.copy(refreshedAt = now, lastAttemptAt = now)
                    else stored.copy(refreshedAt = now, lastAttemptAt = now, listIds = ids.sorted())
                    write(stored)
                    publish()
                }
                true
            }
        } finally {
            refreshLock.unlock()
        }
    }

    private suspend fun fetchAll(): Set<Long> {
        val ids = HashSet<Long>()
        val step = pageSize().coerceAtLeast(1)
        for (type in ADULT_LIST_TYPES) {
            var offset = 0
            for (page in 0 until MAX_PAGES_PER_TYPE) {
                val block = source.page(type, offset)
                if (block.isEmpty()) break
                ids += block
                offset += step
            }
        }
        return ids
    }

    /** lock held. */
    private fun publish() {
        _blockedIds.value = HashSet<Long>(seedIds.size + stored.listIds.size + stored.detailIds.size).apply {
            addAll(seedIds)
            addAll(stored.listIds)
            addAll(stored.detailIds)
        }
    }

    private fun read(): Stored = try {
        if (file.exists()) json.decodeFromString(Stored.serializer(), file.readText()) else Stored()
    } catch (e: Exception) {
        Stored()    // unreadable: start again from the seed (the next refresh fills it)
    }

    private fun write(value: Stored) {
        try {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.encodeToString(Stored.serializer(), value))
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        } catch (e: Exception) {
            // Kept in memory for this run; the next refresh writes it again.
        }
    }

    companion object {
        const val ADULT_GENRE = "Adult"
        /** The title types whose Adult genre lists are read (the base types; the others are subsets). */
        val ADULT_LIST_TYPES = listOf(
            "movie", "video", "tvMovie", "tvSeries", "tvMiniSeries", "short", "tvSpecial", "tvShort", "videoGame"
        )
        const val DEFAULT_PAGE_SIZE = 100
        const val REFRESH_INTERVAL_MS = 24L * 60 * 60 * 1000
        const val RETRY_AFTER_FAILURE_MS = 60L * 60 * 1000
        private const val MAX_PAGES_PER_TYPE = 50
    }
}
