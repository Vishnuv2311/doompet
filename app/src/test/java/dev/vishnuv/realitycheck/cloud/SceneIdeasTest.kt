package dev.vishnuv.realitycheck.cloud

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneIdeasTest {
    private fun idea(n: Int) = SceneIdea("Victim $n · things", "Victim $n. Things hit it.")
    private fun ideas(count: Int) = List(count) { idea(it) }

    @Test
    fun `good ideas are read in order`() {
        val data = mapOf("ideas" to ideas(2).map { mapOf("label" to it.label, "words" to it.words) })
        assertEquals(ideas(2), parseSceneIdeas(data))
    }

    @Test
    fun `bad entries are dropped and the rest kept`() {
        val good = mapOf("label" to "A kettle · marbles", "words" to "A kettle. Marbles rain on it.")
        val data = mapOf(
            "ideas" to listOf(
                good,
                good,
                "not a map",
                null,
                mapOf("label" to 3, "words" to "Some words here"),
                mapOf("label" to "", "words" to "Some words here"),
                mapOf("label" to "x".repeat(61), "words" to "Some words here"),
                mapOf("label" to "A pot · peas", "words" to "w".repeat(501)),
                mapOf("label" to "A pan · peas", "words" to "1 2 3"),
            ),
        )
        assertEquals(listOf(SceneIdea("A kettle · marbles", "A kettle. Marbles rain on it.")), parseSceneIdeas(data))
    }

    @Test
    fun `a document of the wrong shape is no ideas`() {
        assertEquals(emptyList<SceneIdea>(), parseSceneIdeas(null))
        assertEquals(emptyList<SceneIdea>(), parseSceneIdeas(emptyMap()))
        assertEquals(emptyList<SceneIdea>(), parseSceneIdeas(mapOf("ideas" to "x")))
    }

    @Test
    fun `every idea is dealt before any repeats`() {
        val deck = IdeaDeck(ideas(12), Random(1))
        val dealt = List(3) { deck.next(4) }.flatten()
        assertEquals(ideas(12).toSet(), dealt.toSet())
    }

    @Test
    fun `starting over never shows one idea twice in a hand`() {
        for (seed in 0..50) {
            val deck = IdeaDeck(ideas(6), Random(seed))
            repeat(20) {
                val hand = deck.next(4)
                assertEquals(4, hand.size)
                assertEquals(4, hand.toSet().size)
            }
        }
    }

    @Test
    fun `a small pool deals what it has`() {
        val hand = IdeaDeck(ideas(2), Random(1)).next(4)
        assertEquals(ideas(2).toSet(), hand.toSet())
        assertEquals(2, hand.size)
    }

    @Test
    fun `an empty pool deals nothing`() {
        assertTrue(IdeaDeck(emptyList()).next(4).isEmpty())
    }
}
