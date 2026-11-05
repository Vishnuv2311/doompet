package dev.vishnuv.realitycheck.ui.scenes

import dev.vishnuv.realitycheck.cloud.RedoState
import dev.vishnuv.realitycheck.cloud.SceneJob
import dev.vishnuv.realitycheck.overlay.FrameRange
import dev.vishnuv.realitycheck.overlay.LabScene
import dev.vishnuv.realitycheck.pack.InstalledPack
import dev.vishnuv.realitycheck.pack.PackManifest
import dev.vishnuv.realitycheck.scene.SceneRef
import dev.vishnuv.realitycheck.ui.builder.KitStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneCardsTest {
    private val now = 1_000_000_000L
    private fun pack(id: String, name: String) = InstalledPack(id, PackManifest(id = "m-$id", name = name))
    private val a = pack("aaaaaaaa", "Spanners in the Works")
    private val b = pack("bbbbbbbb", "Second")
    private val lab = LabScene("pixel", "Pixel lab", FrameRange(24, 6))
    private val ranges = mapOf("aaaaaaaa" to FrameRange(30, 8), "bbbbbbbb" to FrameRange(12, 4))

    private fun job(status: String = "done", style: String = "PIXEL", price: Int? = 3, redo: RedoState? = null, createdAt: Long = now) =
        SceneJob("j", status, "words", style, 30, false, 30, 30, 1, "p", null, false, createdAt, redo, price = price)

    private fun facts(ourAi: Boolean = true, style: KitStyle? = KitStyle.PIXEL, paid: Int? = 3, remake: Boolean = false) =
        SceneFacts("aaaaaaaa", ourAi, style, paid, canFix = ourAi, remakeRunning = remake)

    @Test fun cardsInOrder() {
        val cards = sceneCards(SceneRef.Installed("bbbbbbbb"), listOf(a, b), ranges, listOf(lab), emptyMap())
        assertEquals(
            listOf(SceneRef.Installed("aaaaaaaa"), SceneRef.Installed("bbbbbbbb"), SceneRef.Lab("pixel")) + listOf("BABY", "CAT", "DOG", "BUNNY", "PANDA", "CAR").map { SceneRef.BuiltIn(it) },
            cards.map { it.ref },
        )
        assertEquals(listOf("Spanners in the Works", "Second", "Pixel lab", "Baby", "Cat", "Dog", "Bunny", "Panda", "Car"), cards.map { it.name })
        assertEquals(List(3) { SceneGroup.YOURS } + List(6) { SceneGroup.BUILT_IN }, cards.map { it.group })
        assertEquals(listOf(SceneRef.Installed("bbbbbbbb")), cards.filter { it.inUse }.map { it.ref })
        assertEquals(List(3) { true } + List(6) { false }, cards.map { it.hasOptions })
    }

    @Test fun kinds() {
        val cards = sceneCards(SceneRef.DEFAULT, listOf(a, b, pack("cccccccc", "No range")), ranges, listOf(lab), mapOf("aaaaaaaa" to facts()))
        assertEquals("Pixel art · 30 frames", cards[0].kind)
        assertEquals("12 frames", cards[1].kind)
        assertEquals("Your scene", cards[2].kind)
        assertEquals("Test scene · 24 frames", cards[3].kind)
        assertEquals("Built in", cards[4].kind)
        assertEquals("Pixel art · 30 frames · made with Our AI", detailKind(cards[0], facts()))
        assertEquals("12 frames", detailKind(cards[1], null))
    }

    @Test fun startPage() {
        val packs = listOf(a, b)
        assertEquals(1, startPage(sceneCards(SceneRef.Installed("bbbbbbbb"), packs, ranges, emptyList(), emptyMap())))
        assertEquals(6, startPage(sceneCards(SceneRef.BuiltIn("PANDA"), packs, ranges, emptyList(), emptyMap())))
        assertEquals(2, startPage(sceneCards(SceneRef.DEFAULT, packs, ranges, emptyList(), emptyMap())))
        assertEquals(0, startPage(sceneCards(SceneRef.Installed("gone0000"), packs, ranges, emptyList(), emptyMap())))
        assertEquals(0, startPage(emptyList()))
    }

    @Test fun deleteCopy() {
        val name = "Spanners in the Works"
        assertEquals(
            DeleteCopy("Delete Spanners in the Works?", "This can't be undone, and the 3 credits it cost don't come back."),
            deleteCopy(name, facts(paid = 3)),
        )
        assertEquals("This can't be undone, and the 1 credit it cost doesn't come back.", deleteCopy(name, facts(paid = 1)).text)
        assertEquals("This can't be undone, and the credits it cost don't come back.", deleteCopy(name, facts(paid = null)).text)
        assertEquals("This can't be undone.", deleteCopy(name, facts(ourAi = false, style = null, paid = null)).text)
        assertEquals("This can't be undone.", deleteCopy(name, null).text)
    }

    @Test fun deleteNamesTheRemake() {
        assertEquals(
            "This can't be undone, and the 3 credits it cost don't come back. The remake still being made for it won't arrive, and its credits don't come back either.",
            deleteCopy("X", facts(remake = true)).text,
        )
        assertEquals(
            "This can't be undone. The remake still being made for it won't arrive, and its credits don't come back either.",
            deleteCopy("X", facts(ourAi = false, remake = true)).text,
        )
    }

    @Test fun deleteSaysAListedSceneLeavesTheMarket() {
        assertEquals(
            "This can't be undone. It's in the market. Deleting it here also takes it out of the market.",
            deleteCopy("X", null, listed = true).text,
        )
        assertEquals(
            "This can't be undone, and the 3 credits it cost don't come back. It's in the market. Deleting it here also takes it out of the market.",
            deleteCopy("X", facts(paid = 3), listed = true).text,
        )
        assertEquals("This can't be undone.", deleteCopy("X", null, listed = false).text)
    }

    @Test fun factsFromJob() {
        val f = sceneFacts("aaaaaaaa", job(), linked = true, remakeRunning = false, nowMillis = now)
        assertTrue(f.ourAi)
        assertEquals(KitStyle.PIXEL, f.style)
        assertEquals(3, f.paid)
        assertTrue(f.canFix)

        val imported = sceneFacts("aaaaaaaa", job(), linked = false, remakeRunning = false, nowMillis = now)
        assertFalse(imported.ourAi)
        assertFalse(imported.canFix)
        assertNull(imported.paid)

        assertNull(sceneFacts("aaaaaaaa", job(style = "WATERCOLOUR"), linked = true, remakeRunning = false, nowMillis = now).style)
        assertTrue(sceneFacts("aaaaaaaa", null, linked = true, remakeRunning = true, nowMillis = now).run { ourAi && remakeRunning && !canFix })
    }
}
