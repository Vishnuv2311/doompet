package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarketViewModelTest {
    private fun listing(id: String) = Listing(
        id, "n", "", KitStyle.CLAY, 10, 1, listOf(0f), listOf("s"), "p", 1, "abc", "0123456789abcdef", emptyList(), 0, 0,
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

    @Test fun `throw one moves the stage three on and stops at the limit`() {
        assertEquals(13, stageCountAfterThrow(10, 30))
        assertEquals(30, stageCountAfterThrow(28, 30))
        assertEquals(30, stageCountAfterThrow(30, 30))
        // A limit below 1 counts as 1
        assertEquals(1, stageCountAfterThrow(0, 0))
    }
}
