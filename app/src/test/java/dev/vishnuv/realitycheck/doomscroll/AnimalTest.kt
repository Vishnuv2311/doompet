package dev.vishnuv.realitycheck.doomscroll

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AnimalTest {

    private val rawDir = File("src/main/res/raw")

    @Test
    fun `every animal has a lottie resource`() {
        assertTrue(Animal.entries.all { it.lottieRes != 0 })
    }

    @Test
    fun `idle marker names`() {
        assertEquals("idle_3", AnimalMarkers.idle(3))
    }

    @Test
    fun `every animal file has the full marker contract`() {
        val expected = (0 until AnimalHealth.ALIVE_STAGES).map(AnimalMarkers::idle) +
            listOf(AnimalMarkers.HIT, AnimalMarkers.DEATH, AnimalMarkers.DEAD, AnimalMarkers.AFRAID)
        for (animal in Animal.entries) {
            val json = JSONObject(File(rawDir, "animal_${animal.name.lowercase()}.json").readText())
            val markers = json.getJSONArray("markers")
            val names = (0 until markers.length()).map { markers.getJSONObject(it).getString("cm") }
            assertEquals("markers of $animal", expected, names)
        }
    }
}
