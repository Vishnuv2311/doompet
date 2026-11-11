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

    // The market's Use it installs a pack and picks it without the screens' list hearing of it
    @Test fun aPickedPackTheListDoesNotHoldIsMissing() {
        assertTrue(pickedPackMissing(SceneRef.Installed("cccccccc"), listOf(a, b)))
        assertTrue(pickedPackMissing(SceneRef.Installed("aaaaaaaa"), emptyList()))
    }

    @Test fun aListedPackOrAnyOtherSceneIsNotMissing() {
        assertFalse(pickedPackMissing(SceneRef.Installed("bbbbbbbb"), listOf(a, b)))
        assertFalse(pickedPackMissing(SceneRef.BuiltIn("CAT"), emptyList()))
        assertFalse(pickedPackMissing(SceneRef.Lab("pixel"), emptyList()))
    }

    // Only the centred card opens; a card to the side comes to the centre, and neither changes the scene in use
    @Test fun aTapOpensTheCentredCardAndSlidesAnyOther() {
        assertEquals(CardTap.OPEN, cardTap(page = 2, centred = 2))
        assertEquals(CardTap.SLIDE, cardTap(page = 3, centred = 2))
        assertEquals(CardTap.SLIDE, cardTap(page = 1, centred = 2))
    }

    // Back from a scene's page the row stays on the scene just looked at, used or not
    @Test fun theRowReturnsToTheSceneLookedAt() {
        val cards = sceneCards(SceneRef.BuiltIn("DUCKLING"), listOf(a, b), ranges, emptyList(), emptyMap())
        assertEquals(1, startPage(cards, focus = SceneRef.Installed("bbbbbbbb")))
        assertEquals(4, startPage(cards, focus = null))
        // A scene deleted on its page has no card: the row opens on the scene in use
        assertEquals(4, startPage(cards, focus = SceneRef.Installed("gone0000")))
    }

    @Test fun everySceneHasAPageItsStagesMarked() {
        assertEquals(listOf(0f, 0.25f, 0.5f, 0.75f, 1f), evenStages(5))
        assertEquals(listOf(0f), evenStages(1))
        assertEquals(0, stageIndex(listOf(0f, 0.5f, 1f), count = 14, limit = 30))
        assertEquals(1, stageIndex(listOf(0f, 0.5f, 1f), count = 15, limit = 30))
        assertEquals(2, stageIndex(listOf(0f, 0.5f, 1f), count = 30, limit = 30))
        // No stages known yet, and a limit below 1
        assertEquals(0, stageIndex(emptyList(), count = 3, limit = 30))
        assertEquals(1, stageIndex(listOf(0f, 1f), count = 1, limit = 0))
    }

    // Their labels don't wrap, so on a narrow phone or at a large font the two buttons go one above the other
    @Test fun theButtonsStackWhenTheirLabelsWouldNotFitSideBySide() {
        assertFalse(stackSceneButtons(widthDp = 412f, fontScale = 1f))
        assertTrue(stackSceneButtons(widthDp = 360f, fontScale = 1f))
        assertTrue(stackSceneButtons(widthDp = 412f, fontScale = 1.3f))
    }

    // Undo is offered only for a real change, and takes back to the scene before it
    @Test fun undoIsOfferedOnlyForARealChange() {
        val cat = SceneRef.BuiltIn("CAT")
        val dog = SceneRef.BuiltIn("DOG")
        assertEquals(PickUndo(previous = cat, picked = dog), pickUndo(before = cat, picked = dog))
        assertNull(pickUndo(before = dog, picked = dog))
        assertNull(pickUndo(before = null, picked = dog))
    }

    @Test fun cardsInOrder() {
        val cards = sceneCards(SceneRef.Installed("bbbbbbbb"), listOf(a, b), ranges, listOf(lab), emptyMap())
        assertEquals(
            listOf(SceneRef.Installed("aaaaaaaa"), SceneRef.Installed("bbbbbbbb"), SceneRef.Lab("pixel")) + listOf(
                "BABY", "WET_CAT", "DUCKLING", "STUNG_DOG", "BRAIN",
            ).map { SceneRef.BuiltIn(it) },
            cards.map { it.ref },
        )
        assertEquals(listOf("Spanners in the Works", "Second", "Pixel lab", "Baby", "Kitten", "Duckling", "Puppy", "Brain"),
            cards.map { it.name },
        )
        assertEquals(List(3) { SceneGroup.YOURS } + List(5) { SceneGroup.BUILT_IN }, cards.map { it.group })
        assertEquals(listOf(SceneRef.Installed("bbbbbbbb")), cards.filter { it.inUse }.map { it.ref })
    }

    // The app lists five; the old arrow pets and the car stay only for whoever is on one (owner's decision, 2026-11-10)
    @Test fun theOldPetsAndTheCarAreNotListed() {
        val refs = sceneCards(SceneRef.DEFAULT, emptyList(), emptyMap(), emptyList(), emptyMap()).map { it.ref }
        listOf("CAT", "DOG", "BUNNY", "PANDA", "CAR").forEach { assertFalse(it, SceneRef.BuiltIn(it) in refs) }
    }

    // Someone still on one keeps it, in its old place, and it stays while they look around after picking another
    @Test fun aHiddenSceneInUseIsListedInItsOldPlace() {
        val cat = SceneRef.BuiltIn("CAT")
        val inUse = sceneCards(cat, emptyList(), emptyMap(), emptyList(), emptyMap())
        assertEquals(listOf("BABY", "CAT", "WET_CAT"), inUse.take(3).map { (it.ref as SceneRef.BuiltIn).name })
        assertEquals(listOf(cat), inUse.filter { it.inUse }.map { it.ref })
        val car = SceneRef.BuiltIn("CAR")
        assertEquals(car, sceneCards(car, emptyList(), emptyMap(), emptyList(), emptyMap())[1].ref)

        val after = sceneCards(SceneRef.BuiltIn("WET_CAT"), emptyList(), emptyMap(), emptyList(), emptyMap(), keep = cat)
        assertEquals(inUse.map { it.ref }, after.map { it.ref })
        assertEquals(listOf(SceneRef.BuiltIn("WET_CAT")), after.filter { it.inUse }.map { it.ref })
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
        assertEquals(4, startPage(sceneCards(SceneRef.BuiltIn("DUCKLING"), packs, ranges, emptyList(), emptyMap())))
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

        assertNull(sceneFacts("aaaaaaaa", job(style = "FINGER_PAINT"), linked = true, remakeRunning = false, nowMillis = now).style)
        assertTrue(sceneFacts("aaaaaaaa", null, linked = true, remakeRunning = true, nowMillis = now).run { ourAi && remakeRunning && !canFix })
    }
}
