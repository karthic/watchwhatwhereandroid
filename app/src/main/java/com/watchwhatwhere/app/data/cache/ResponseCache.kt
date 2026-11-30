package com.watchwhatwhere.app.data.cache

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import java.io.File
import java.io.IOException
import kotlin.random.Random

/**
 * Saved copies of the site's PUBLIC JSON (home, lists, titles, artists), so a page seen before
 * opens instantly and still shows offline. Never use it for personal data (profile, lists,
 * tags, preferences): those are not written to disk.
 *
 *  - One file per key, named by the SHA-256 of the key (no collisions between keys).
 *  - Writes go to a temp file that is then renamed over the old one, so a reader or a killed
 *    process never sees half a file.
 *  - Bounded: past [maxBytes] the least recently used entries are deleted (reads count as use).
 *  - Each entry remembers when it was saved ([Entry.savedAt]), so screens can say how old an
 *    offline copy is.
 *  - All disk work runs on [io].
 */
class ResponseCache(
    private val dir: File,
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
    /** Old cache folders to delete once (the previous format used String.hashCode names). */
    private val legacyDirs: List<File> = emptyList()
) {
    /** A saved copy: the server's [text] and when it was saved (epoch ms). */
    data class Entry(val text: String, val savedAt: Long)

    private val writeLock = Mutex()
    private var knownSize: Long = -1L   // bytes on disk; -1 until first counted (guarded by writeLock)

    suspend fun get(key: String): Entry? = withContext(io) {
        val file = fileFor(key)
        val raw = try {
            file.readText()
        } catch (e: IOException) {
            return@withContext null     // not cached (or removed meanwhile)
        }
        val entry = decode(raw)
        if (entry == null) {
            remove(key)
        } else {
            file.setLastModified(clock())   // least-recently-used order
        }
        entry
    }

    suspend fun put(key: String, text: String): Unit = withContext(io) {
        writeLock.withLock {
            ensureCounted()
            val file = fileFor(key)
            val oldSize = if (file.exists()) file.length() else 0L
            val tmp = File(dir, file.name + "." + Random.nextLong().toULong().toString(16) + TMP_SUFFIX)
            try {
                tmp.writeText(HEADER + clock() + "\n" + text)
                if (!tmp.renameTo(file)) {
                    file.delete()
                    if (!tmp.renameTo(file)) throw IOException("rename failed")
                }
                file.setLastModified(clock())
                knownSize += file.length() - oldSize
            } catch (e: IOException) {
                tmp.delete()
                return@withLock     // a cache that can't be written is just a cache miss later
            }
            if (knownSize > maxBytes) trim(keep = file)
        }
    }

    suspend fun remove(key: String): Unit = withContext(io) {
        writeLock.withLock {
            val file = fileFor(key)
            if (file.exists()) {
                val size = file.length()
                if (file.delete() && knownSize >= 0) {
                    knownSize -= size
                }
            }
        }
    }

    suspend fun clear(): Unit = withContext(io) {
        writeLock.withLock {
            dir.listFiles()?.forEach { it.delete() }
            knownSize = 0L
        }
    }

    /** Bytes used on disk. */
    suspend fun sizeBytes(): Long = withContext(io) {
        writeLock.withLock {
            ensureCounted()
            knownSize
        }
    }

    // ── internals (writeLock held where noted) ─────────────────────────────

    private fun fileFor(key: String) = File(dir, key.encodeUtf8().sha256().hex() + SUFFIX)

    private fun decode(raw: String): Entry? {
        if (!raw.startsWith(HEADER)) return null
        val end = raw.indexOf('\n')
        if (end < 0) return null
        val savedAt = raw.substring(HEADER.length, end).toLongOrNull() ?: return null
        return Entry(raw.substring(end + 1), savedAt)
    }

    /** writeLock held. Counts the bytes on disk once, clearing leftovers of earlier runs. */
    private fun ensureCounted() {
        if (knownSize >= 0) return
        legacyDirs.forEach { if (it.exists()) it.deleteRecursively() }
        dir.mkdirs()
        var total = 0L
        dir.listFiles()?.forEach { f ->
            when {
                f.name.endsWith(TMP_SUFFIX) -> f.delete()   // a write interrupted by a process kill
                f.name.endsWith(SUFFIX) -> total += f.length()
                else -> f.delete()
            }
        }
        knownSize = total
    }

    /** writeLock held. Delete least recently used entries until 90 % of [maxBytes] is left. */
    private fun trim(keep: File) {
        val files = leastRecentlyUsedFirst(dir.listFiles { f -> f.name.endsWith(SUFFIX) } ?: return)
        var total = files.sumOf { it.length() }
        val target = maxBytes * 9 / 10
        for (f in files) {
            if (total <= target) break
            if (f == keep) continue
            val size = f.length()
            if (f.delete()) total -= size
        }
        knownSize = total
    }

    companion object {
        const val DEFAULT_MAX_BYTES = 40L * 1024 * 1024

        /**
         * [files] oldest first. Each file's time is read once, before sorting: get() touches
         * files without the write lock, and a key that changes during the sort breaks its
         * contract (TimSort throws "Comparison method violates its general contract!").
         */
        internal fun leastRecentlyUsedFirst(
            files: Array<File>,
            lastUsed: (File) -> Long = File::lastModified
        ): List<File> =
            files.map { it to lastUsed(it) }.sortedBy { it.second }.map { it.first }

        private const val HEADER = "WWW1 "
        private const val SUFFIX = ".json"
        private const val TMP_SUFFIX = ".tmp"
    }
}
