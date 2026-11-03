package dev.vishnuv.realitycheck.blockscreen

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BlockScreensTest {
    private val root: File = Files.createTempDirectory("block_screens").toFile()
    private val store = BlockScreens(root)
    private val app = Owner.App("com.example.reels")

    private fun colour(argb: Int, text: String = "Hi") = BlockDesign(
        aspect = 0.5f,
        background = Background.Colour(argb),
        layers = listOf(TextLayer("a", text, -1, DesignFont.BOLD, Pill.NONE, Align.CENTER, 0.5f, 0.5f, 1f, 0f)),
    )

    private fun photoDesign(file: String = PHOTO_FILE) = colour(0).copy(background = Background.Photo(file))

    private fun jpeg(bytes: String = "jpeg-bytes") = File.createTempFile("draft", ".jpg", root.parentFile).apply {
        writeText(bytes)
        deleteOnExit()
    }

    @Test fun saveThenLoad() {
        val design = colour(0xFF123456.toInt())
        store.save(app, design, null)
        assertEquals(Loaded(design, null), store.load(app))
        assertNull(store.load(Owner.Shared))
    }

    @Test fun savedPhotoLoadsFromTheOwnersDir() {
        store.save(app, photoDesign(), jpeg("one"))
        val loaded = store.load(app)!!
        assertEquals(Background.Photo(PHOTO_FILE), loaded.design.background)
        assertEquals("one", loaded.photo!!.readText())
        assertEquals(File(root, "com.example.reels"), loaded.photo.parentFile)
    }

    @Test fun savingAgainFromTheLoadedPhotoKeepsIt() {
        store.save(app, photoDesign(), jpeg("one"))
        val loaded = store.load(app)!!
        store.save(app, loaded.design.copy(layers = emptyList()), loaded.photo)
        assertEquals("one", store.load(app)!!.photo!!.readText())
    }

    @Test fun ownBeatsSharedBeatsPet() {
        assertEquals(Shown.PET, store.shown("com.example.reels"))
        store.save(Owner.Shared, colour(1), null)
        assertEquals(Shown.SHARED, store.shown("com.example.reels"))
        store.save(app, colour(2), null)
        assertEquals(Shown.OWN, store.shown("com.example.reels"))
        assertEquals(Shown.SHARED, store.shown("com.example.other"))
        store.remove(app)
        assertEquals(Shown.SHARED, store.shown("com.example.reels"))
        store.remove(Owner.Shared)
        assertEquals(Shown.PET, store.shown("com.example.reels"))
    }

    @Test fun badPackageNameRefused() {
        listOf("../x", "a", "shared/x", "shared", "a..b", "a.b/", "", "a.b\n", "a.b c").forEach { name ->
            for (call in listOf<() -> Unit>(
                { store.load(Owner.App(name)) },
                { store.save(Owner.App(name), colour(1), null) },
                { store.remove(Owner.App(name)) },
                { store.shown(name) },
                { store.saveShared(name, colour(1), null) },
            )) {
                try {
                    call()
                    fail("accepted '$name'")
                } catch (_: IllegalArgumentException) {
                }
            }
        }
        assertTrue(root.listFiles().orEmpty().isEmpty())
    }

    @Test fun crashMidSaveKeepsOld() {
        store.save(app, colour(1), null)
        val tmp = File(root, "com.example.reels-tmp").apply { mkdirs() }
        File(tmp, "design.json").writeText("{ half a design")
        assertEquals(colour(1), store.load(app)!!.design)
        store.save(app, colour(2), null)
        assertEquals(colour(2), store.load(app)!!.design)
        assertFalse(tmp.exists())
    }

    @Test fun crashBetweenRenamesRestoresOld() {
        store.save(app, colour(1), null)
        assertTrue(File(root, "com.example.reels").renameTo(File(root, "com.example.reels-old")))
        File(root, "com.example.reels-tmp").mkdirs()
        assertEquals(Shown.OWN, store.shown("com.example.reels"))
        assertEquals(colour(1), store.load(app)!!.design)
        assertFalse(File(root, "com.example.reels-old").exists())
    }

    @Test fun staleOldIsClearedBySave() {
        store.save(app, colour(1), null)
        File(root, "com.example.reels-old").apply { mkdirs() }.resolve("design.json").writeText("stale")
        store.save(app, colour(2), null)
        assertEquals(colour(2), store.load(app)!!.design)
        assertFalse(File(root, "com.example.reels-old").exists())
    }

    @Test fun ownerWhosePackageEndsInTmpIsNotAnotherOwnersTmp() {
        val other = Owner.App("com.example.reels.tmp")
        store.save(other, colour(7), null)
        store.save(app, colour(1), null)
        store.save(app, colour(2), null)
        assertEquals(colour(7), store.load(other)!!.design)
    }

    @Test fun badJsonIsPet() {
        File(root, "com.example.reels").apply { mkdirs() }.resolve("design.json").writeText("not json")
        assertNull(store.load(app))
        assertEquals(Shown.PET, store.shown("com.example.reels"))
        File(root, "com.example.reels").resolve("design.json").writeText(colour(1).toJson().replace("\"version\":1", "\"version\":2"))
        assertEquals(Shown.PET, store.shown("com.example.reels"))
    }

    @Test fun badOwnDesignFallsThroughToShared() {
        store.save(Owner.Shared, colour(1), null)
        File(root, "com.example.reels").apply { mkdirs() }.resolve("design.json").writeText("")
        assertEquals(Shown.SHARED, store.shown("com.example.reels"))
    }

    @Test fun missingPhotoFallsBackToColour() {
        store.save(app, photoDesign(), jpeg())
        File(root, "com.example.reels/$PHOTO_FILE").delete()
        val loaded = store.load(app)!!
        assertEquals(Background.Colour(PALETTE[0]), loaded.design.background)
        assertNull(loaded.photo)
        assertEquals(Shown.OWN, store.shown("com.example.reels"))
    }

    @Test fun photoDesignSavedWithoutAPhotoFallsBackToColour() {
        store.save(app, photoDesign(), null)
        assertEquals(Background.Colour(PALETTE[0]), store.load(app)!!.design.background)
    }

    @Test fun photoNameInJsonIgnored() {
        store.save(app, photoDesign(), jpeg("mine"))
        val outside = File(root, "x").apply { writeText("outside") }
        val dir = File(root, "com.example.reels")
        File(dir, "design.json").writeText(photoDesign("../x").toJson())
        val loaded = store.load(app)!!
        assertEquals(File(dir, PHOTO_FILE), loaded.photo)
        assertEquals("mine", loaded.photo!!.readText())
        assertEquals(Background.Photo(PHOTO_FILE), loaded.design.background)
        // and a save with such a name writes the photo inside the dir, leaving the file outside alone
        store.save(app, photoDesign("../../x"), jpeg("new"))
        assertEquals("outside", outside.readText())
        assertEquals("new", store.load(app)!!.photo!!.readText())
        assertEquals(PHOTO_FILE, (store.load(app)!!.design.background as Background.Photo).file)
        assertEquals(setOf("design.json", PHOTO_FILE), dir.list()!!.toSet())
    }

    @Test fun colourSaveDropsAnOldPhoto() {
        store.save(app, photoDesign(), jpeg())
        store.save(app, colour(1), jpeg())
        assertFalse(File(root, "com.example.reels/$PHOTO_FILE").exists())
    }

    @Test fun removeDeletesFiles() {
        store.save(app, photoDesign(), jpeg())
        store.save(Owner.Shared, colour(1), null)
        store.remove(app)
        assertFalse(File(root, "com.example.reels").exists())
        assertNull(store.load(app))
        assertNotNull(store.load(Owner.Shared))
        store.remove(app)
        store.remove(Owner.Shared)
        assertTrue(root.listFiles().orEmpty().isEmpty())
    }

    @Test fun saveSharedClearsOwn() {
        store.save(app, photoDesign(), jpeg())
        store.save(Owner.App("com.example.other"), colour(9), null)
        store.saveShared("com.example.reels", colour(3), null)
        assertEquals(colour(3), store.load(Owner.Shared)!!.design)
        assertNull(store.load(app))
        assertFalse(File(root, "com.example.reels").exists())
        assertNotNull(store.load(Owner.App("com.example.other")))
    }

    @Test fun changesBumps() {
        val start = store.changes.value
        store.save(app, colour(1), null)
        assertEquals(start + 1, store.changes.value)
        store.remove(app)
        assertEquals(start + 2, store.changes.value)
        store.saveShared("com.example.reels", colour(1), null)
        assertTrue(store.changes.value > start + 2)
        store.load(app)
        store.shown("com.example.reels")
        val settled = store.changes.value
        store.load(app)
        assertEquals(settled, store.changes.value)
    }

    @Test fun resolveIsOwnThenSharedThenNone() {
        assertNull(store.resolve("com.example.reels"))
        store.save(Owner.Shared, colour(1), null)
        assertEquals(colour(1), store.resolve("com.example.reels")!!.design)
        store.save(app, colour(2), null)
        assertEquals(colour(2), store.resolve("com.example.reels")!!.design)
        assertEquals(colour(1), store.resolve("com.example.other")!!.design)
        // A broken own design falls through to the shared one, as shown() does
        File(root, "com.example.reels/design.json").writeText("{")
        assertEquals(colour(1), store.resolve("com.example.reels")!!.design)
        val settled = store.changes.value
        store.resolve("com.example.reels")
        assertEquals(settled, store.changes.value)
    }
}
