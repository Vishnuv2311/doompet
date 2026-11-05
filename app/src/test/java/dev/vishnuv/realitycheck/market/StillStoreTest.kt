package dev.vishnuv.realitycheck.market

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StillStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun keepsWhatWasWritten() {
        val store = StillStore(tmp.root)
        store.write("market/a/r1/s0.webp", byteArrayOf(1, 2, 3))
        assertArrayEquals(byteArrayOf(1, 2, 3), store.read("market/a/r1/s0.webp"))
        assertNull(store.read("market/a/r2/s0.webp"))
    }

    @Test
    fun hostilePathsStayInRoot() {
        val store = StillStore(tmp.root)
        store.write("../../etc/passwd", byteArrayOf(9))
        store.write("/abs/olute", byteArrayOf(8))
        assertTrue(tmp.root.listFiles()!!.all { it.parentFile == tmp.root })
        assertArrayEquals(byteArrayOf(9), store.read("../../etc/passwd"))
    }

    @Test
    fun oldestUsedGoFirstPastTheCap() {
        val store = StillStore(tmp.root, maxBytes = 10)
        store.write("a", ByteArray(4))
        store.file("a").setLastModified(1_000)
        store.write("b", ByteArray(4))
        store.file("b").setLastModified(2_000)
        store.read("a") // a is now the newest used
        store.write("c", ByteArray(4))
        assertNull(store.read("b"))
        assertEquals(4, store.read("a")!!.size)
        assertEquals(4, store.read("c")!!.size)
    }

    @Test
    fun dropForgets() {
        val store = StillStore(tmp.root)
        store.write("a", byteArrayOf(1))
        store.drop("a")
        assertNull(store.read("a"))
    }
}
