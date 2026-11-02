package dev.vishnuv.realitycheck.ui.builder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MakeStateTest {
    private val ready = MakeState(signedIn = true, description = "a car", serverStops = listOf(20), frames = 20, price = 1, credits = 5)

    @Test fun `stops come from the server, and a remade scene keeps its own count`() {
        assertEquals(listOf(10, 20, 30), MakeState(serverStops = listOf(10, 20, 30), frames = 20).stops)
        assertEquals(listOf(10, 20, 30, 64), MakeState(serverStops = listOf(10, 20, 30), frames = 64).stops)
    }

    @Test fun `nothing is offered before the server answers`() {
        assertEquals(emptyList<Int>(), MakeState().stops)
    }

    @Test fun `Make waits for a frame count and a price`() {
        assertTrue(ready.canMake)
        assertFalse(ready.copy(frames = null).canMake)
        assertFalse(ready.copy(price = null).canMake)
    }

    @Test fun `Make needs enough credits at the price`() {
        assertFalse(ready.copy(price = 6).canMake)
        assertTrue(ready.copy(price = 5).canMake)
    }

    @Test fun `Ultra Thinking is off by default`() {
        assertFalse(MakeState().ultra)
    }
}
