package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.pack.SceneSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YourAiMessageTest {
    private fun msg(words: String = "a little yellow auto-rickshaw, stones", look: YourAiLook = KitStyle.CARTOON.look(), size: SceneSize = SceneSize.NORMAL, delivery: Delivery = Delivery.SHEET) =
        YourAiMessage.build(words, look, size, delivery)

    @Test fun `it carries the words and the style`() {
        val m = msg()
        assertTrue(m.contains("The thing that gets hit: a little yellow auto-rickshaw, stones"))
        assertTrue(m.contains("Style: Bold flat cartoon sticker."))
    }

    @Test fun `None has no style line`() {
        assertFalse(msg(look = YourAiLook.NONE).contains("Style:"))
    }

    @Test fun `a sheet asks for one picture of 9 cells, one line per cell`() {
        val m = msg()
        assertTrue(m.contains("Draw ONE square image"))
        assertTrue(m.contains("3 rows and 3 columns"))
        (1..9).forEach { assertTrue("cell $it", m.contains("Cell $it: ")) }
        assertFalse(m.contains("Cell 10"))
        assertFalse(m.contains("zip"))
    }

    @Test fun `more asks for two pictures of 9`() {
        val m = msg(size = SceneSize.MORE)
        assertTrue(m.contains("Draw 2 square images"))
        assertTrue(m.contains("Image 1:") && m.contains("Image 2:"))
        assertEquals(18, Regex("Cell \\d: ").findAll(m).count())
    }

    @Test fun `a zip asks for numbered pictures in one zip, drawn with the image tool`() {
        val m = msg(delivery = Delivery.ZIP, size = SceneSize.MORE)
        assertTrue(m.contains("Draw 18 separate square pictures"))
        assertTrue(m.contains("doompet.zip"))
        assertTrue(m.contains("Never redraw them with code"))
        (1..18).forEach { assertTrue("picture $it", m.contains("Picture $it: ")) }
    }

    @Test fun `it never asks for JSON or transparency`() {
        listOf(Delivery.SHEET, Delivery.ZIP).forEach { d ->
            val m = msg(delivery = d).lowercase()
            assertFalse(m.contains("json"))
            assertFalse(m.contains("transparent"))
        }
    }

    @Test fun `the background is green unless the thing may be green`() {
        assertTrue(msg().contains("bright green (#00FF00)"))
        assertTrue(msg(words = "a frog on a lily pad").contains("bright magenta (#FF00FF)"))
        assertEquals(YourAiMessage.Key.MAGENTA, YourAiMessage.keyFor("A GREEN balloon"))
    }

    @Test fun `the end must look hurt, never asleep`() {
        assertTrue(msg().contains("never asleep or calm"))
    }
}
