package dev.vishnuv.realitycheck.market

import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MarketCacheTest {
    private lateinit var root: File

    @Before
    fun setUp() {
        root = createTempDirectory("market-cache").toFile()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun fill(cache: MarketCache, id: String, revision: Int, size: Int, modified: Long): File =
        cache.file(id, revision).apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(size))
            setLastModified(modified)
        }

    @Test
    fun `trim removes the oldest files until the cache fits`() {
        val cache = MarketCache(root, maxBytes = 100)
        val oldest = fill(cache, "a", 1, 40, 1_000)
        val middle = fill(cache, "b", 1, 40, 2_000)
        val newest = fill(cache, "c", 1, 40, 3_000)
        cache.trim()
        assertFalse(oldest.exists())
        assertTrue(middle.exists())
        assertTrue(newest.exists())
    }

    @Test
    fun `trim removes as many as it takes`() {
        val cache = MarketCache(root, maxBytes = 50)
        val a = fill(cache, "a", 1, 40, 1_000)
        val b = fill(cache, "b", 1, 40, 2_000)
        val c = fill(cache, "c", 1, 40, 3_000)
        cache.trim()
        assertFalse(a.exists())
        assertFalse(b.exists())
        assertTrue(c.exists())
    }

    @Test
    fun `trim leaves a cache that already fits`() {
        val cache = MarketCache(root, maxBytes = 100)
        val a = fill(cache, "a", 1, 50, 1_000)
        val b = fill(cache, "b", 1, 50, 2_000)
        cache.trim()
        assertTrue(a.exists())
        assertTrue(b.exists())
    }

    @Test
    fun `drop deletes one revision and no other`() {
        val cache = MarketCache(root)
        val r1 = fill(cache, "a", 1, 10, 1_000)
        val r2 = fill(cache, "a", 2, 10, 1_000)
        val other = fill(cache, "b", 1, 10, 1_000)
        cache.drop("a", 1)
        assertFalse(r1.exists())
        assertTrue(r2.exists())
        assertTrue(other.exists())
        cache.drop("a", 1)
    }

    @Test
    fun `leftover partial downloads are swept and whole files stay`() {
        val cache = MarketCache(root)
        val whole = fill(cache, "a", 1, 10, 1_000)
        val part = cache.partial("a", 2).apply { writeBytes(ByteArray(5)) }
        val other = cache.partial("b", 1).apply { writeBytes(ByteArray(5)) }
        cache.clearPartials()
        assertTrue(whole.exists())
        assertFalse(part.exists())
        assertFalse(other.exists())
    }

    @Test
    fun `trim ignores partial downloads`() {
        val cache = MarketCache(root, maxBytes = 10)
        val part = cache.partial("a", 1).apply { parentFile?.mkdirs(); writeBytes(ByteArray(50)) }
        cache.trim()
        assertTrue(part.exists())
    }

    @Test
    fun `a revision has its own file`() {
        val cache = MarketCache(root)
        assertFalse(cache.file("a", 1) == cache.file("a", 2))
        assertEquals(cache.file("a", 1), cache.file("a", 1))
    }

    @Test
    fun `an id can't leave the cache folder`() {
        val cache = MarketCache(root)
        for (id in listOf("../x", "..", "a/../../x", "/etc/passwd", "a\\..\\x", "")) {
            val file = cache.file(id, 1).canonicalFile
            assertEquals("for \"$id\"", root.canonicalFile, file.parentFile)
        }
    }

    @Test
    fun `different odd ids don't share a file`() {
        val cache = MarketCache(root)
        assertFalse(cache.file("a/b", 1) == cache.file("a_b", 1))
        assertFalse(cache.file("../x", 1) == cache.file("..\\x", 1))
    }
}
