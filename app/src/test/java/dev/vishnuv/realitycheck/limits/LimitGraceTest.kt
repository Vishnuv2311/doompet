package dev.vishnuv.realitycheck.limits

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GraceBookTest {
    private val chrome = "com.android.chrome"
    private val maps = "com.google.android.apps.maps"
    private val day = "2026-11-03"
    private val min = 60_000L

    @Test fun openLastsFifteenMinutes() {
        val book = GraceBook(mutableMapOf())
        assertEquals(0L, book.leftMs(chrome, 1_000))
        assertTrue(book.open(chrome, day, nowMs = 1_000))
        assertEquals(15 * min, book.leftMs(chrome, 1_000))
        assertEquals(1 * min, book.leftMs(chrome, 1_000 + 14 * min))
        assertEquals(0L, book.leftMs(chrome, 1_000 + 15 * min))
    }

    @Test fun otherAppsUnaffected() {
        val book = GraceBook(mutableMapOf())
        book.open(chrome, day, 0)
        assertEquals(0L, book.leftMs(maps, 0))
        assertEquals(OPENS_PER_DAY, book.opensLeft(maps, day))
        assertEquals(OPENS_PER_DAY - 1, book.opensLeft(chrome, day))
    }

    @Test fun expiredIsZero() {
        val book = GraceBook(mutableMapOf())
        book.open(chrome, day, 0)
        assertEquals(0L, book.leftMs(chrome, 20 * min))
        assertEquals(0L, book.leftMs(chrome, 15 * min))
    }

    @Test fun threeOpensADay() {
        val book = GraceBook(mutableMapOf())
        assertTrue(book.open(chrome, day, 0))
        assertTrue(book.open(chrome, day, 20 * min))
        assertTrue(book.open(chrome, day, 40 * min))
        assertEquals(0, book.opensLeft(chrome, day))
        assertFalse(book.open(chrome, day, 60 * min))
        assertEquals(0L, book.leftMs(chrome, 60 * min))
    }

    @Test fun newDayResetsOpens() {
        val book = GraceBook(mutableMapOf())
        repeat(OPENS_PER_DAY) { book.open(chrome, day, it * 20 * min) }
        assertEquals(0, book.opensLeft(chrome, day))
        assertEquals(OPENS_PER_DAY, book.opensLeft(chrome, "2026-11-04"))
        assertTrue(book.open(chrome, "2026-11-04", 0))
    }

    @Test fun oldDatesDropped() {
        val saved = mutableMapOf("2026-11-02|$chrome" to 3, "2026-11-02|$maps" to 1)
        val book = GraceBook(saved)
        book.open(chrome, day, 0)
        assertEquals(mapOf("$day|$chrome" to 1), saved)
    }
}
