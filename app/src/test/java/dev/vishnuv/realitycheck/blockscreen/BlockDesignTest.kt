package dev.vishnuv.realitycheck.blockscreen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BlockDesignTest {
    private fun layer(id: String, text: String = "Hi", font: DesignFont = DesignFont.BOLD, pill: Pill = Pill.NONE, align: Align = Align.CENTER) =
        TextLayer(id, text, 0xFFFFEA00.toInt(), font, pill, align, 0.5f, 0.25f, 1.5f, -4f)

    private fun threeLayers() = listOf(
        layer("a", "Put it down.", DesignFont.IMPACT, Pill.SOLID, Align.START),
        layer("b", "You said 45 minutes.", DesignFont.SERIF_BOLD, Pill.TRANSLUCENT, Align.END),
        layer("c", "Past you, 9 am", DesignFont.TYPEWRITER, Pill.NONE, Align.CENTER),
    )

    @Test fun roundTripKeepsEveryField() {
        val colour = BlockDesign(aspect = 0.45f, background = Background.Colour(0xFF243640.toInt()), layers = threeLayers())
        val photo = BlockDesign(aspect = 0.5f, background = Background.Photo(), layers = threeLayers())
        assertEquals(colour, parseDesign(colour.toJson()))
        assertEquals(photo, parseDesign(photo.toJson()))
    }

    @Test fun everyEnumValueSurvivesTheRoundTrip() {
        val layers = DesignFont.entries.mapIndexed { i, f ->
            layer("f$i", "x", f, Pill.entries[i % 3], Align.entries[i % 3])
        }
        val design = BlockDesign(aspect = 0.45f, background = Background.Colour(PALETTE[0]), layers = layers)
        assertEquals(design, parseDesign(design.toJson()))
    }

    @Test fun jsonNamesTheBackgroundAndVersion() {
        val json = BlockDesign(aspect = 0.45f, background = Background.Photo(), layers = emptyList()).toJson()
        assertTrue(json, json.contains("\"type\":\"photo\""))
        assertTrue(json, json.contains("\"version\":1"))
    }

    @Test fun unknownVersionIsNone() {
        val json = BlockDesign(version = 2, aspect = 0.45f, background = Background.Colour(PALETTE[0]), layers = emptyList()).toJson()
        assertNull(parseDesign(json))
    }

    @Test fun garbageIsNone() {
        assertNull(parseDesign("{"))
        assertNull(parseDesign(""))
        assertNull(parseDesign("[]"))
        assertNull(parseDesign("""{"version":1,"aspect":"wide"}"""))
    }

    @Test fun badAspectIsNone() {
        fun json(aspect: String) = """{"version":1,"aspect":$aspect,"background":{"type":"colour","argb":-1},"layers":[]}"""
        for (bad in listOf("0", "-1", "NaN", "Infinity", "9", "0.19", "5.1")) assertNull(bad, parseDesign(json(bad)))
        for (ok in listOf("0.2", "0.45", "5")) assertNotNull(ok, parseDesign(json(ok)))
    }

    @Test fun clampsOutOfRange() {
        val wild = layer("a", "x".repeat(400)).copy(scale = 50f, cx = 9f, cy = -9f)
        val tiny = layer("b").copy(scale = 0.01f)
        val design = BlockDesign(aspect = 0.45f, background = Background.Colour(PALETTE[0]), layers = listOf(wild, tiny))
        val read = parseDesign(design.toJson())!!
        assertEquals(6f, read.layers[0].scale, 0f)
        assertEquals(1.5f, read.layers[0].cx, 0f)
        assertEquals(-0.5f, read.layers[0].cy, 0f)
        assertEquals(300, read.layers[0].text.length)
        assertEquals(0.3f, read.layers[1].scale, 0f)
    }

    @Test fun dropsBlankAndExtraLayers() {
        val many = (1..31).map { layer("l$it", "t$it") }
        val design = BlockDesign(aspect = 0.45f, background = Background.Colour(PALETTE[0]), layers = many)
        val read = parseDesign(design.toJson())!!
        assertEquals(30, read.layers.size)
        assertEquals("l30", read.layers.last().id)

        val blank = design.copy(layers = listOf(layer("a", "  "), layer("b", "kept")))
        assertEquals(listOf("b"), parseDesign(blank.toJson())!!.layers.map { it.id })
    }

    @Test fun unknownKeysAreIgnored() {
        val json = """{"version":1,"aspect":0.45,"future":true,"background":{"type":"colour","argb":-1},"layers":[]}"""
        assertNotNull(parseDesign(json))
    }

    @Test fun newDesignUsesPalette() {
        val design = newDesign(0.45f, Random(1))
        val background = design.background as Background.Colour
        assertTrue(background.argb in PALETTE)
        assertTrue(design.layers.isEmpty())
        assertEquals(0.45f, design.aspect, 0f)
    }

    // A very wide or tall window (freeform, split screen) still makes a design that reads back
    @Test fun newDesignAspectIsClampedToWhatReadsBack() {
        assertEquals(MIN_ASPECT, newDesign(0.05f, Random(1)).aspect, 0f)
        assertEquals(MAX_ASPECT, newDesign(9f, Random(1)).aspect, 0f)
        assertNotNull(parseDesign(newDesign(0.05f, Random(1)).toJson()))
    }

    @Test fun paletteHas17() {
        assertEquals(17, PALETTE.size)
        assertEquals(17, PALETTE.toSet().size)
        assertEquals(0xFF8BA446.toInt(), PALETTE.first())
        assertEquals(0xFFFFFFFF.toInt(), PALETTE.last())
    }
}
