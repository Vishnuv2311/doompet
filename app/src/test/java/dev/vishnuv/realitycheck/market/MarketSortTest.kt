package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.ui.builder.KitStyle
import java.text.Collator
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarketSortTest {
    private val now = 1_000_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun listing(
        id: String,
        name: String = id,
        publishedAt: Long = 0,
        uses: Long = 0,
        week: Long = 0,
        lastWeek: Long = 0,
        hot: Double = 0.0,
    ) = Listing(
        id, name, "", KitStyle.CLAY, 10, 1, listOf(0f), listOf("s"), "p", 1, "abc", "0123456789abcdef", emptyList(), 0, publishedAt,
        uses = uses, week = week, lastWeek = lastWeek, hot = hot,
    )

    private fun ids(l: List<Listing>) = l.map { it.id }

    @Test fun `the first visit opens on Hot`() {
        assertEquals(MarketSort.HOT, sortForVisit(lastVisit = null, visit = 1, current = MarketSort.NAME))
    }

    @Test fun `the same visit keeps its sort`() {
        // A rotation, or back from a page opened from the market
        assertEquals(MarketSort.POPULAR, sortForVisit(lastVisit = 3, visit = 3, current = MarketSort.POPULAR))
    }

    @Test fun `a new visit goes back to Hot`() {
        assertEquals(MarketSort.HOT, sortForVisit(lastVisit = 3, visit = 4, current = MarketSort.TRENDING))
    }

    @Test fun `hot sorts by hot and keeps query order on ties`() {
        val out = sortListings(listOf(listing("a", hot = 1.0), listing("b", hot = 5.0), listing("c", hot = 1.0)), MarketSort.HOT)
        assertEquals(listOf("b", "a", "c"), ids(out))
    }

    @Test fun `a new scene starts on hot with a head start that halves every two days`() {
        val day = 24L * 60 * 60 * 1000
        val old = listing("old", publishedAt = now - 30 * day, hot = 6.0)
        val fresh = listing("fresh", publishedAt = now - day / 2, hot = 0.0)
        assertEquals(listOf("fresh", "old"), ids(sortListings(listOf(old, fresh), MarketSort.HOT, now = now)))
        // After six days the head start is 10 / 8 = 1.25, under a scene people use
        val week = listing("week", publishedAt = now - 6 * day, hot = 0.0)
        assertEquals(listOf("old", "week"), ids(sortListings(listOf(week, old), MarketSort.HOT, now = now)))
        assertEquals(1.25, week.hotNow(now), 1e-9)
    }

    @Test fun `trending ranks by smoothed growth, then this week`() {
        val x = listing("x", week = 30, lastWeek = 10)
        val y = listing("y", week = 100, lastWeek = 90)
        assertEquals(listOf("x", "y"), ids(sortListings(listOf(y, x), MarketSort.TRENDING)))
        // Both grow by exactly 2.0, so the bigger week comes first
        val p = listing("p", week = 30, lastWeek = 10)
        val q = listing("q", week = 70, lastWeek = 30)
        assertEquals(listOf("q", "p"), ids(sortListings(listOf(p, q), MarketSort.TRENDING)))
    }

    @Test fun `popular sorts by uses`() {
        val out = sortListings(listOf(listing("a", uses = 3), listing("b", uses = 9), listing("c", uses = 5)), MarketSort.POPULAR)
        assertEquals(listOf("b", "c", "a"), ids(out))
    }

    @Test fun `name sorts ignoring case and accents`() {
        val collator = Collator.getInstance(Locale.ENGLISH).apply { strength = Collator.PRIMARY }
        val out = sortListings(listOf(listing("1", "zebra"), listing("2", "Émile"), listing("3", "apple")), MarketSort.NAME, collator)
        assertEquals(listOf("apple", "Émile", "zebra"), out.map { it.name })
    }

    @Test fun `popular labels a count from 50 uses`() {
        val labels = tileLabels(listOf(listing("a", uses = 2400), listing("b", uses = 49)), MarketSort.POPULAR, now)
        assertEquals(TileLabel(TileLabel.Kind.COUNT, "2.4K"), labels["a"])
        assertNull(labels["b"])
    }

    @Test fun `trending labels growth of 1_2 or more with 10 uses a week`() {
        val x = listing("x", week = 30, lastWeek = 10)
        val y = listing("y", week = 100, lastWeek = 90)
        val slow = listing("s", week = 9, lastWeek = 0) // ratio 1.9, but only 9 uses this week
        val labels = tileLabels(listOf(x, y, slow), MarketSort.TRENDING, now)
        assertEquals(TileLabel(TileLabel.Kind.TREND, "2.0×"), labels["x"])
        assertNull(labels["y"])
        assertNull(labels["s"])
    }

    @Test fun `hot labels the top 3 that have heat`() {
        val list = listOf(listing("a", hot = 9.0), listing("b", hot = 8.0), listing("c", hot = 7.0), listing("d", hot = 6.0), listing("e"))
        val labels = tileLabels(list, MarketSort.HOT, now)
        assertEquals(setOf("a", "b", "c"), labels.filterValues { it.kind == TileLabel.Kind.HOT }.keys)
        assertNull(labels["d"])
        // No heat never earns it
        assertNull(tileLabels(listOf(listing("z")), MarketSort.HOT, now)["z"])
    }

    @Test fun `new shows for a week, except under name`() {
        val fresh = listing("f", publishedAt = now - 2 * day)
        val old = listing("o", publishedAt = now - 8 * day)
        for (sort in listOf(MarketSort.HOT, MarketSort.TRENDING, MarketSort.POPULAR)) {
            val labels = tileLabels(listOf(fresh, old), sort, now)
            assertEquals(TileLabel.Kind.NEW, labels["f"]!!.kind)
            assertNull(labels["o"])
        }
        assertEquals(emptyMap<String, TileLabel>(), tileLabels(listOf(fresh, old), MarketSort.NAME, now))
    }

    @Test fun `counts are cut, not rounded`() {
        assertEquals("999", compactCount(999))
        assertEquals("1K", compactCount(1000))
        assertEquals("2.4K", compactCount(2449))
        assertEquals("12K", compactCount(12345))
        assertEquals("1.2M", compactCount(1_250_000))
    }
}
