package dev.vishnuv.realitycheck.market

import com.google.firebase.Timestamp
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ListingTest {
    private val id = "0b7e1c3a-5d2f-4e8a-9c61-2f3a4b5c6d7e"
    private val creator = "0123456789abcdef"

    private fun doc(vararg overrides: Pair<String, Any?>): Map<String, Any?> {
        val base = mutableMapOf<String, Any?>(
            "status" to "live",
            "name" to "Moth vs Lamp",
            "idea" to "A moth keeps hitting a lamp",
            "style" to "CLAY",
            "frames" to 24L,
            "bytes" to 812345L,
            "stages" to listOf(0.0, 0.3, 0.65, 1.0),
            "stills" to (0..3).map { "market/$id/r2/s$it.webp" },
            "pack" to "market/$id/r2.doompet",
            "revision" to 2L,
            "handle" to "moth.ball",
            "creator" to creator,
            "sets" to listOf("bugs", "classics"),
            "rank" to 7L,
            "publishedAt" to Timestamp(1_700_000_000L, 5_000_000),
            "goneAt" to null,
            "somethingNew" to "ignored",
        )
        for ((k, v) in overrides) base[k] = v
        return base
    }

    private fun listing(frames: Int = 24, sets: List<String> = emptyList(), creator: String = this.creator) = Listing(
        "id", "n", "", KitStyle.CLAY, frames, 1, listOf(0f), listOf("s"), "p", 1, "abc", creator, sets, 0, 0,
    )

    @Test
    fun `a full live document returns every field`() {
        val l = parseListing(id, doc())!!
        assertEquals(id, l.id)
        assertEquals("Moth vs Lamp", l.name)
        assertEquals("A moth keeps hitting a lamp", l.idea)
        assertEquals(KitStyle.CLAY, l.style)
        assertEquals(24, l.frames)
        assertEquals(812345L, l.bytes)
        assertEquals(listOf(0f, 0.3f, 0.65f, 1f), l.stages)
        assertEquals((0..3).map { "market/$id/r2/s$it.webp" }, l.stills)
        assertEquals("market/$id/r2.doompet", l.pack)
        assertEquals(2, l.revision)
        assertEquals("moth.ball", l.handle)
        assertEquals(creator, l.creator)
        assertEquals(listOf("bugs", "classics"), l.sets)
        assertEquals(7, l.rank)
        assertEquals(1_700_000_000_005L, l.publishedAt)
    }

    @Test
    fun `numbers may arrive as whole doubles or ints`() {
        val l = parseListing(id, doc("frames" to 24.0, "bytes" to 100, "revision" to 2.0, "rank" to 3.0))!!
        assertEquals(24, l.frames)
        assertEquals(100L, l.bytes)
        assertEquals(2, l.revision)
        assertEquals(3, l.rank)
    }

    @Test
    fun `a fractional or non-number whole field is dropped`() {
        assertNull(parseListing(id, doc("frames" to 24.5)))
        assertNull(parseListing(id, doc("bytes" to "100")))
        assertNull(parseListing(id, doc("revision" to 1.5)))
        assertNull(parseListing(id, doc("rank" to Double.NaN)))
        assertNull(parseListing(id, doc("rank" to 1e30)))
    }

    @Test
    fun `an absent idea is empty`() {
        val d = doc().toMutableMap().also { it.remove("idea") }
        assertEquals("", parseListing(id, d)!!.idea)
    }

    @Test
    fun `a listing that is not live is dropped`() {
        assertNull(parseListing(id, doc("status" to "removed")))
        assertNull(parseListing(id, doc("status" to "withdrawn")))
        assertNull(parseListing(id, doc("status" to null)))
    }

    @Test
    fun `bad documents are dropped`() {
        assertNull(parseListing(id, doc("pack" to null)))
        assertNull(parseListing(id, doc("stills" to listOf("market/$id/r2/s0.webp"))))
        assertNull(parseListing(id, doc("frames" to 0L)))
        assertNull(parseListing(id, doc("frames" to 301L)))
        assertNotNull(parseListing(id, doc("frames" to 300L)))
        assertNotNull(parseListing(id, doc("frames" to 1L)))
        assertNull(parseListing(id, doc("style" to "FINGER_PAINT")))
        assertNull(parseListing(id, doc("style" to "clay")))
        assertNull(parseListing(id, doc("name" to "x".repeat(41))))
        assertNotNull(parseListing(id, doc("name" to "x".repeat(40))))
        assertNull(parseListing(id, doc("name" to "  ")))
        assertNull(parseListing(id, doc("idea" to "x".repeat(501))))
        assertNull(parseListing(id, doc("idea" to 5L)))
        assertNull(parseListing(id, doc("revision" to 0L)))
        assertNull(parseListing(id, doc("bytes" to -1L)))
        assertNull(parseListing(id, doc("stages" to emptyList<Double>(), "stills" to emptyList<String>())))
        assertNull(parseListing(id, doc("stages" to listOf(0.0, 1.5, 1.0, 1.0))))
        assertNull(parseListing(id, doc("stages" to listOf(0.0, -0.1, 0.5, 1.0))))
        assertNull(parseListing(id, doc("stages" to listOf(0.0, "x", 0.5, 1.0))))
        assertNull(parseListing(id, doc("stages" to "nope")))
        assertNull(parseListing(id, doc("sets" to "bugs")))
        assertNull(parseListing(id, doc("sets" to listOf("bugs", 3L))))
        assertNull(parseListing(id, doc("publishedAt" to 1_700_000_000L)))
        assertNull(parseListing(id, doc("publishedAt" to null)))
        assertNull(parseListing("", doc()))
        assertNull(parseListing("a/b", doc()))
    }

    @Test
    fun `creator and handle are checked`() {
        assertNull(parseListing(id, doc("creator" to "0123456789ABCDEF")))
        assertNull(parseListing(id, doc("creator" to "0123456789abcde")))
        assertNull(parseListing(id, doc("creator" to "0123456789abcdeg")))
        assertNull(parseListing(id, doc("creator" to null)))
        assertNull(parseListing(id, doc("handle" to "Moth Ball")))
        assertNull(parseListing(id, doc("handle" to "ab")))
        assertNull(parseListing(id, doc("handle" to null)))
    }

    @Test
    fun `files must sit under the listing's own folder`() {
        assertNull(parseListing(id, doc("pack" to "market/other/r2.doompet")))
        assertNull(parseListing(id, doc("pack" to "submissions/u1/s.doompet")))
        assertNull(parseListing(id, doc("pack" to "market/$id/../other/r2.doompet")))
        assertNull(parseListing(id, doc("pack" to "market/$id/")))
        assertNull(parseListing(id, doc("pack" to "gs://bucket/market/$id/r2.doompet")))
        assertNull(parseListing(id, doc("pack" to "/market/$id/r2.doompet")))
        assertNull(parseListing(id, doc("stills" to listOf("users/u/a.webp", "market/$id/r2/s1.webp", "market/$id/r2/s2.webp", "market/$id/r2/s3.webp"))))
        assertNull(parseListing(id, doc("stills" to listOf(5L, "market/$id/r2/s1.webp", "market/$id/r2/s2.webp", "market/$id/r2/s3.webp"))))
        assertNull(parseListing(id, doc("pack" to "market/$id/a b.doompet")))
    }

    @Test
    fun `stageAt follows the stage rule`() {
        val l = listing().copy(stages = listOf(0f, .3f, .65f, 1f))
        assertEquals(0, l.stageAt(0, 30))
        assertEquals(1, l.stageAt(9, 30))
        assertEquals(2, l.stageAt(20, 30))
        assertEquals(2, l.stageAt(29, 30))
        assertEquals(3, l.stageAt(30, 30))
        assertEquals(3, l.stageAt(45, 30))
        assertEquals(l.stageAt(0, 1), l.stageAt(0, 0))
        assertEquals(3, l.stageAt(1, 0))
    }

    @Test
    fun `style chips keep order and drop hidden creators`() {
        val a = listing(creator = "aaaaaaaaaaaaaaaa").copy(id = "a", style = KitStyle.CLAY)
        val b = listing(creator = "bbbbbbbbbbbbbbbb").copy(id = "b", style = KitStyle.CARTOON)
        val c = listing(creator = "cccccccccccccccc").copy(id = "c", style = KitStyle.CLAY)
        val all = listOf(a, b, c)
        assertEquals(listOf("a", "b", "c"), filterListings(all, ALL, emptySet()).map { it.id })
        assertEquals(listOf("a", "c"), filterListings(all, ALL, setOf("bbbbbbbbbbbbbbbb")).map { it.id })
        assertEquals(listOf("a", "c"), filterListings(all, "CLAY", emptySet()).map { it.id })
        assertEquals(listOf("c"), filterListings(all, "CLAY", setOf("aaaaaaaaaaaaaaaa")).map { it.id })
        assertEquals(emptyList<String>(), filterListings(all, "nothing", emptySet()).map { it.id })
        assertEquals(listOf(KitStyle.CARTOON, KitStyle.CLAY), stylesIn(all))
    }

    @Test
    fun `sections follow the collections, then the rest`() {
        val a = listing(sets = listOf("pets", "hot")).copy(id = "a")
        val b = listing(sets = listOf("pets")).copy(id = "b")
        val c = listing().copy(id = "c")
        val d = listing(sets = listOf("gone")).copy(id = "d")
        val shelves = listOf(MarketCollection("hot", "Trending", 0), MarketCollection("pets", "Animals", 1), MarketCollection("cars", "Vehicles", 2))
        val sections = sectionsOf(listOf(a, b, c, d), shelves)
        assertEquals(listOf("hot", "pets", REST), sections.map { it.id })
        assertEquals(listOf(listOf("a"), listOf("a", "b"), listOf("c", "d")), sections.map { s -> s.listings.map { it.id } })
        assertEquals(MORE_LABEL, sections.last().label)
    }

    @Test
    fun `shelves keep the admin's order while the rest follows the sort`() {
        val a = listing(sets = listOf("pets")).copy(id = "a")
        val b = listing(sets = listOf("pets")).copy(id = "b")
        val c = listing().copy(id = "c")
        val d = listing().copy(id = "d")
        val sections = sectionsOf(listOf(d, b, c, a), listOf(MarketCollection("pets", "Animals", 0)), curated = listOf(a, b, c, d))
        assertEquals(listOf(listOf("a", "b"), listOf("d", "c")), sections.map { s -> s.listings.map { it.id } })
    }

    @Test
    fun `with no collection in use the tray is one plain group`() {
        val a = listing().copy(id = "a")
        assertEquals(listOf(MarketSection(REST, null, listOf(a))), sectionsOf(listOf(a), listOf(MarketCollection("cars", "Vehicles", 0))))
        assertEquals(emptyList<MarketSection>(), sectionsOf(emptyList(), emptyList()))
    }

    @Test
    fun `handles are lowercased and checked`() {
        assertEquals("moth.ball", Handles.normalize(" Moth.Ball "))
        assertEquals("abc", Handles.normalize("ABC"))
        assertEquals("a_b", Handles.normalize("a_b"))
        assertNull(Handles.normalize("ab"))
        assertNull(Handles.normalize("a b"))
        assertNull(Handles.normalize("Ünïcode"))
        assertNull(Handles.normalize("a".repeat(21)))
        assertEquals("a".repeat(20), Handles.normalize("a".repeat(20)))
        assertNull(Handles.normalize("abc\ndef"))
        assertNull(Handles.normalize(""))
    }

    @Test
    fun `no config is empty`() {
        assertEquals(MarketConfig(emptyList(), 0), parseMarketConfig(null))
        assertEquals(MarketConfig(emptyList(), 0), parseMarketConfig(emptyMap()))
    }

    @Test
    fun `collections are sorted by order and bad ones dropped`() {
        val config = parseMarketConfig(
            mapOf(
                "termsVersion" to 3L,
                "maxWaiting" to 3L,
                "collections" to listOf(
                    mapOf("id" to "pets", "label" to "Pets", "order" to 2L),
                    mapOf("id" to "bugs", "label" to "Bugs", "order" to 1.0),
                    mapOf("id" to "", "label" to "Empty", "order" to 0L),
                    mapOf("id" to "nolabel", "order" to 4L),
                    mapOf("id" to "noorder", "label" to "No order"),
                    mapOf("id" to "bugs", "label" to "Again", "order" to 5L),
                    "junk",
                    null,
                    mapOf("id" to 4L, "label" to "Num", "order" to 1L),
                ),
            ),
        )
        assertEquals(listOf(MarketCollection("bugs", "Bugs", 1), MarketCollection("pets", "Pets", 2)), config.collections)
        assertEquals(3, config.termsVersion)
    }

    @Test
    fun `the submit limits are read, and a bad one is the server's default`() {
        val set = parseMarketConfig(mapOf("maxWaiting" to 5L, "maxPerDay" to 20.0))
        assertEquals(5, set.maxWaiting)
        assertEquals(20, set.maxPerDay)
        listOf(null, 0L, -2L, 1.5, "3").forEach { bad ->
            val config = parseMarketConfig(mapOf("maxWaiting" to bad, "maxPerDay" to bad))
            assertEquals(DEFAULT_MAX_WAITING, config.maxWaiting)
            assertEquals(DEFAULT_MAX_PER_DAY, config.maxPerDay)
        }
        assertEquals(3, DEFAULT_MAX_WAITING)
        assertEquals(10, DEFAULT_MAX_PER_DAY)
    }

    @Test
    fun `a malformed config never throws`() {
        assertEquals(MarketConfig(emptyList(), 0), parseMarketConfig(mapOf("collections" to "x", "termsVersion" to "y")))
        assertEquals(0, parseMarketConfig(mapOf("termsVersion" to 1.5)).termsVersion)
    }

    @Test
    fun `a path segment made only of dots is refused`() {
        assertNull(parseListing(id, doc("pack" to "market/$id/./r2.doompet")))
        assertNull(parseListing(id, doc("pack" to "market/$id/.")))
        assertNull(parseListing(id, doc("stills" to listOf("market/$id/r2/./s0.webp", "market/$id/r2/s1.webp", "market/$id/r2/s2.webp", "market/$id/r2/s3.webp"))))
        assertNotNull(parseListing(id, doc("pack" to "market/$id/r2.doompet")))
    }

    @Test
    fun `a collection named like the All chip or the rest is dropped`() {
        val config = parseMarketConfig(
            mapOf(
                "collections" to listOf(
                    mapOf("id" to "all", "label" to "All", "order" to 0L),
                    mapOf("id" to "rest", "label" to "More", "order" to 1L),
                    mapOf("id" to "bugs", "label" to "Bugs", "order" to 2L),
                ),
            ),
        )
        assertEquals(listOf(MarketCollection("bugs", "Bugs", 2)), config.collections)
    }

    @Test
    fun `a long collection label is cut to one short line`() {
        val config = parseMarketConfig(
            mapOf("collections" to listOf(mapOf("id" to "long", "label" to "  " + "x".repeat(100), "order" to 0L))),
        )
        assertEquals("x".repeat(MAX_COLLECTION_LABEL), config.collections.single().label)
    }

    @Test
    fun `counts are read when present`() {
        val l = parseListing(id, doc("uses" to 120L, "week" to 9.0, "lastWeek" to 3, "hot" to 4.5))!!
        assertEquals(120L, l.uses)
        assertEquals(9L, l.week)
        assertEquals(3L, l.lastWeek)
        assertEquals(4.5, l.hot, 0.0)
    }

    @Test
    fun `a listing without counts parses with zeros`() {
        val l = parseListing(id, doc())!!
        assertEquals(0L, l.uses)
        assertEquals(0L, l.week)
        assertEquals(0L, l.lastWeek)
        assertEquals(0.0, l.hot, 0.0)
    }

    @Test
    fun `bad counts read as zero and keep the listing`() {
        val l = parseListing(id, doc("uses" to -5L, "week" to "many", "hot" to Double.NaN))
        assertNotNull(l)
        assertEquals(0L, l!!.uses)
        assertEquals(0L, l.week)
        assertEquals(0L, l.lastWeek)
        assertEquals(0.0, l.hot, 0.0)
    }
}
