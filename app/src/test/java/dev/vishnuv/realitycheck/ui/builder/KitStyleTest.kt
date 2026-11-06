package dev.vishnuv.realitycheck.ui.builder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class KitStyleTest {
    // functions/src/test/prompts.test.ts holds the server's list; this holds the app's names to it, in order, so a style
    // the app offers is one the server takes
    @Test fun sameStylesAsTheServer() {
        val source = File("../functions/src/prompts.ts").readText()
        val list = Regex("""export const STYLES = \[(.*?)] as const""", RegexOption.DOT_MATCHES_ALL).find(source)!!.groupValues[1]
        val server = Regex(""""([A-Z_0-9]+)"""").findAll(list).map { it.groupValues[1] }.toList()
        assertEquals(server, KitStyle.entries.map { it.name })
    }

    @Test fun oldNamesStay() {
        // Jobs, listings and older builds use these names
        listOf("CARTOON", "CLAY", "PIXEL", "PHOTO").forEach { name -> assertTrue(name, KitStyle.entries.any { it.name == name }) }
    }

    @Test fun eachStyleHasItsOwnNameAndSample() {
        assertEquals(28, KitStyle.entries.size)
        assertEquals(KitStyle.entries.size, KitStyle.entries.map { it.label }.toSet().size)
        assertEquals(KitStyle.entries.size, KitStyle.entries.map { it.sample }.toSet().size)
        KitStyle.entries.forEach { assertTrue(it.name, it.words.isNotBlank()) }
    }

    @Test fun yourAiHasNoneOnTopOfTheStyles() {
        assertEquals(listOf(YourAiLook.NONE) + KitStyle.entries.map { it.look() }, YourAiLook.entries)
        assertEquals(KitStyle.entries.map { it.look() }, looks(withNone = false))
    }

    @Test fun ourAiRowHasNoNone() {
        val row = lookRow(KitStyle.CARTOON.look(), withNone = false)
        assertEquals(LOOK_ROW, row.size)
        assertFalse(YourAiLook.NONE in row)
        assertEquals(KitStyle.CARTOON.look(), row.first())
        // A style further down comes in after the first
        val far = lookRow(KitStyle.ORIGAMI.look(), withNone = false)
        assertEquals(listOf(KitStyle.CARTOON.look(), KitStyle.ORIGAMI.look()), far.take(2))
        assertFalse(YourAiLook.NONE in far)
    }
}
