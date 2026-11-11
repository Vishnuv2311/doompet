package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.MarketFeed
import dev.vishnuv.realitycheck.market.MarketSort
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarketViewModelTest {
    private fun listing(id: String, creator: String = "0123456789abcdef") = Listing(
        id, "n", "", KitStyle.CLAY, 10, 1, listOf(0f), listOf("s"), "p", 1, "abc", creator, emptyList(), 0, 0,
    )

    private val a = listing("a")
    private val b = listing("b")

    @Test fun `a selection that is still visible stays`() {
        assertEquals("b", selectionAfter("b", listOf(a, b)))
    }

    @Test fun `a selection that left the list gives way to the first`() {
        assertEquals("a", selectionAfter("x", listOf(a, b)))
    }

    @Test fun `no selection takes the first`() {
        assertEquals("a", selectionAfter(null, listOf(a, b)))
    }

    @Test fun `nothing visible selects nothing`() {
        assertNull(selectionAfter(null, emptyList()))
        assertNull(selectionAfter("a", emptyList()))
    }

    @Test fun `throw one moves the stage three on, stops at the limit, then starts over`() {
        assertEquals(13, stageCountAfterThrow(10, 30))
        assertEquals(30, stageCountAfterThrow(28, 30))
        // At the limit it starts over, healthy
        assertEquals(0, stageCountAfterThrow(30, 30))
        // A limit below 1 counts as 1
        assertEquals(1, stageCountAfterThrow(0, 0))
    }

    @Test fun `only the listing being fetched reads Getting it`() {
        val state = MarketUiState(usingId = "a")
        assertEquals(UseLook.GETTING, useLook(state, a, broken = false))
        // Another listing's button is off while one is being fetched, never "Getting it"
        assertEquals(UseLook.OFF, useLook(state, b, broken = false))
        assertEquals(UseLook.USE, useLook(MarketUiState(), b, broken = false))
    }

    @Test fun `a broken listing cannot be used and the one in use reads In use`() {
        assertEquals(UseLook.OFF, useLook(MarketUiState(), a, broken = true))
        assertEquals(UseLook.IN_USE, useLook(MarketUiState(inUseListing = "a"), a, broken = false))
    }

    @Test fun `the state sorts what it shows`() {
        val few = listing("a").copy(uses = 1)
        val many = listing("b").copy(uses = 9)
        val state = MarketUiState(feed = MarketFeed.Ready(listOf(few, many), offline = false), sort = MarketSort.POPULAR)
        assertEquals(listOf(many, few), state.visible())
        // The market opens on Hot
        assertEquals(MarketSort.HOT, MarketUiState().sort)
    }

    @Test fun `the door counts the list without hidden creators`() {
        val ready = MarketFeed.Ready(listOf(a, b, listing("c", creator = "other")), offline = false)
        assertEquals(3, doorCount(ready, emptySet()))
        assertEquals(1, doorCount(ready, setOf("0123456789abcdef")))
        assertNull(doorCount(MarketFeed.Loading, emptySet()))
    }
}
