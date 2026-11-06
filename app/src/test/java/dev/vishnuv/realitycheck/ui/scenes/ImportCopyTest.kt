package dev.vishnuv.realitycheck.ui.scenes

import dev.vishnuv.realitycheck.pack.PackProblem
import dev.vishnuv.realitycheck.util.english
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportCopyTest {
    private fun shown(problem: PackProblem) = importCopy(problem).let {
        listOf(english(it.head), english(it.text), english(it.primary), it.secondary?.let(::english))
    }

    @Test fun damaged() {
        assertEquals(
            listOf("This scene won't open", "It may be damaged. Ask whoever sent it for a new copy.", "Pick another", "OK"),
            shown(PackProblem.DAMAGED),
        )
        assertEquals(ImportStep.PICK_ANOTHER, importCopy(PackProblem.DAMAGED).primaryStep)
        assertFalse(importCopy(PackProblem.DAMAGED).picture)
    }

    @Test fun picture() {
        assertEquals(
            listOf("This scene won't open", "One of its pictures is damaged. Ask whoever sent it for a new copy.", "Pick another", "OK"),
            shown(PackProblem.PICTURE),
        )
        assertTrue(importCopy(PackProblem.PICTURE).picture)
    }

    @Test fun tooBig() {
        assertEquals(
            listOf("This scene is too big", "DoomPet plays scenes up to 300 pictures and 32 MB.", "Pick another", "OK"),
            shown(PackProblem.TOO_BIG),
        )
    }

    @Test fun pictureTooBig() {
        assertEquals(
            listOf("This scene is too big", "Its pictures are too large to play. Ask whoever sent it for a smaller copy.", "Pick another", "OK"),
            shown(PackProblem.PICTURE_TOO_BIG),
        )
    }

    @Test fun newerOffersTheUpdate() {
        val copy = importCopy(PackProblem.NEWER)
        assertEquals(listOf("Update to open this scene", "It was made with a newer DoomPet.", "Update", "Not now"), shown(PackProblem.NEWER))
        assertEquals(ImportStep.UPDATE, copy.primaryStep)
        assertEquals(ImportStep.CLOSE, copy.secondaryStep)
    }

    @Test fun olderOnlyCloses() {
        val copy = importCopy(PackProblem.OLDER)
        assertEquals(listOf("This scene is too old", "It was made for an early DoomPet and can't play any more.", "OK", null), shown(PackProblem.OLDER))
        assertEquals(ImportStep.CLOSE, copy.primaryStep)
        assertNull(copy.secondaryStep)
    }

    // No reader's reason, file name or format word ever reaches the sheet
    @Test fun noTechnicalWords() {
        val words = PackProblem.entries.flatMap { shown(it).filterNotNull() }.joinToString(" ").lowercase()
        listOf("pack", "manifest", "schema", "hash", "upload", "server", ".webp", "json").forEach {
            assertFalse("\"$it\" in the import copy", it in words)
        }
    }
}
