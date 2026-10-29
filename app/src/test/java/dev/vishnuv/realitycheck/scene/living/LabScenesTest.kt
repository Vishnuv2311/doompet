package dev.vishnuv.realitycheck.scene.living

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The Motion Lab's 18 test scenes, as tools/motion-lab/to_app.py writes them for debug and profile builds
class LabScenesTest {
    private val dirs = File("src/labScenes/assets/living").listFiles()!!.filter { it.isDirectory }.sortedBy { it.name }

    private fun recipe(d: File) = livingJson.decodeFromString(Recipe.serializer(), File(d, "recipe.json").readText())

    @Test fun `all 18 test scenes decode and need no logic fixes`() {
        assertEquals(18, dirs.size)
        for (d in dirs) {
            val r = recipe(d)
            assertEquals(d.name, r, r.clamped())
            assertEquals(d.name, emptyList<Fix>(), checkLogic(r, "", null).fixes)
            assertTrue(d.name, File(d, "victim.webp").exists() && File(d, "final.webp").exists() && File(d, "thrown.webp").exists())
            assertTrue(d.name, File(d, "label.txt").readText().isNotBlank())
        }
    }

    @Test fun `a scene's optional images match its recipe`() {
        for (d in dirs) {
            val r = recipe(d)
            assertEquals(d.name, r.sleep.start == Start.ASLEEP, File(d, "woken.webp").exists())
            assertEquals(d.name, r.thrower != null, File(d, "thrower.webp").exists())
            assertEquals(d.name, r.stays.mode != StaysMode.NONE, File(d, "stays.webp").exists())
        }
    }
}
