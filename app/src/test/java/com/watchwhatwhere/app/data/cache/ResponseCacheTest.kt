package com.watchwhatwhere.app.data.cache

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class ResponseCacheTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private var now = 1_000_000L

    private fun TestScope.cache(dir: File, maxBytes: Long = ResponseCache.DEFAULT_MAX_BYTES, legacy: List<File> = emptyList()) =
        ResponseCache(dir, maxBytes, io = UnconfinedTestDispatcher(testScheduler), clock = { now }, legacyDirs = legacy)

    @Test
    fun savedCopyComesBackWithItsSaveTime() = runTest {
        val c = cache(tmp.newFolder("c"))
        assertNull(c.get("home"))
        c.put("home", """{"trend":[]}""")
        val entry = c.get("home")
        assertNotNull(entry)
        assertEquals("""{"trend":[]}""", entry!!.text)
        assertEquals(1_000_000L, entry.savedAt)
    }

    @Test
    fun putReplacesAndRemoveDeletes() = runTest {
        val c = cache(tmp.newFolder("c"))
        c.put("title_1", "old")
        now += 5_000
        c.put("title_1", "new")
        assertEquals("new", c.get("title_1")!!.text)
        assertEquals(now, c.get("title_1")!!.savedAt)
        c.remove("title_1")
        assertNull(c.get("title_1"))
    }

    @Test
    fun keysWithTheSameHashCodeDoNotCollide() = runTest {
        // "Aa" and "BB" have the same String.hashCode(); the old cache mixed such keys up.
        assertEquals("Aa".hashCode(), "BB".hashCode())
        val c = cache(tmp.newFolder("c"))
        c.put("Aa", "first")
        c.put("BB", "second")
        c.put("title_1", "title")
        c.put("artist_1", "artist")
        assertEquals("first", c.get("Aa")!!.text)
        assertEquals("second", c.get("BB")!!.text)
        assertEquals("title", c.get("title_1")!!.text)
        assertEquals("artist", c.get("artist_1")!!.text)
    }

    @Test
    fun unreadableFileIsDropped() = runTest {
        val dir = tmp.newFolder("c")
        val c = cache(dir)
        c.put("k", "value")
        val file = dir.listFiles()!!.single()
        file.writeText("truncated garbage")
        assertNull(c.get("k"))
        assertFalse(file.exists())
    }

    @Test
    fun leastRecentlyUsedEntriesAreEvicted() = runTest {
        val dir = tmp.newFolder("c")
        val body = "x".repeat(100)
        val entrySize = ("WWW1 " + now + "\n" + body).length.toLong()
        // Room for 3 entries, not 4.
        val c = cache(dir, maxBytes = entrySize * 3 + entrySize / 2)
        c.put("a", body); now += 1_000
        c.put("b", body); now += 1_000
        c.put("c", body); now += 1_000
        assertNotNull(c.get("a"))      // a is used again: b is now the least recently used
        now += 1_000
        c.put("d", body)
        assertNotNull(c.get("a"))
        assertNull(c.get("b"))
        assertNotNull(c.get("c"))
        assertNotNull(c.get("d"))
        assertTrue(c.sizeBytes() <= entrySize * 3 + entrySize / 2)
    }

    @Test
    fun evictionOrderReadsEachFileTimeOnce() {
        // To the sort, a get() touching a file mid-trim looks like a time that changes between
        // reads. Here every later read says "just used": only the first read may count.
        val files = Array(200) { File("entry$it.json") }
        val firstTime = files.associateWith { f -> (f.name.filter(Char::isDigit).toLong() * 7919) % 200 }
        val reads = mutableMapOf<File, Int>()
        val ordered = ResponseCache.leastRecentlyUsedFirst(files) { f ->
            val n = (reads[f] ?: 0) + 1
            reads[f] = n
            if (n == 1) firstTime.getValue(f) else Long.MAX_VALUE - n
        }
        assertEquals(files.toSet(), reads.keys)
        assertTrue(reads.values.all { it == 1 })
        assertEquals(files.sortedBy { firstTime.getValue(it) }, ordered)
    }

    @Test
    fun interruptedWritesAndTheOldCacheFolderAreCleanedUp() = runTest {
        val dir = tmp.newFolder("c")
        val stale = File(dir, "abc.json.123.tmp").apply { writeText("half") }
        val legacy = tmp.newFolder("api_cache")
        File(legacy, "12345").writeText("old format")
        val c = cache(dir, legacy = listOf(legacy))
        c.put("k", "v")
        assertFalse(stale.exists())
        assertFalse(legacy.exists())
        assertEquals("v", c.get("k")!!.text)
    }

    @Test
    fun clearEmptiesTheCache() = runTest {
        val c = cache(tmp.newFolder("c"))
        c.put("a", "1")
        c.put("b", "2")
        c.clear()
        assertNull(c.get("a"))
        assertEquals(0L, c.sizeBytes())
    }
}
