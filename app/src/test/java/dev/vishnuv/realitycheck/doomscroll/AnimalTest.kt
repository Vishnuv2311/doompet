package dev.vishnuv.realitycheck.doomscroll

import dev.vishnuv.realitycheck.doomscroll.service.IDLE_FRAME_STRIDE
import dev.vishnuv.realitycheck.doomscroll.service.markerFrames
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
    fun `an upright pet panics at an incoming shot`() {
        for (stage in 0..AnimalMarkers.LAST_UPRIGHT_STAGE) {
            assertEquals(AnimalMarkers.AFRAID, AnimalMarkers.pose(AnimalState(stage, dead = false), incoming = true))
        }
    }

    @Test
    fun `a pet already lying hurt stays down instead of springing up to panic`() {
        for (stage in AnimalMarkers.LAST_UPRIGHT_STAGE + 1 until AnimalHealth.ALIVE_STAGES) {
            assertEquals(AnimalMarkers.idle(stage), AnimalMarkers.pose(AnimalState(stage, dead = false), incoming = true))
        }
    }

    @Test
    fun `pose follows health and death`() {
        assertEquals("idle_2", AnimalMarkers.pose(AnimalState(2, dead = false), incoming = false))
        assertEquals(AnimalMarkers.DEAD, AnimalMarkers.pose(AnimalState(4, dead = true), incoming = true))
    }

    @Test
    fun `the last living stage looks weaker than the one before`() {
        for (animal in Animal.entries) {
            val json = JSONObject(File(rawDir, "animal_${animal.name.lowercase()}.json").readText())
            val stage = AnimalHealth.ALIVE_STAGES - 1
            assertTrue(
                "$animal idle_$stage reuses idle_${stage - 1}'s pose",
                visiblePose(json, AnimalMarkers.idle(stage)) != visiblePose(json, AnimalMarkers.idle(stage - 1)),
            )
        }
    }

    @Test
    fun `death carries on from the last living pose instead of perking up first`() {
        for (animal in Animal.entries) {
            val json = JSONObject(File(rawDir, "animal_${animal.name.lowercase()}.json").readText())
            assertEquals(
                "$animal death opens on a different pose than idle_4",
                visiblePose(json, AnimalMarkers.idle(AnimalHealth.ALIVE_STAGES - 1)),
                visiblePose(json, AnimalMarkers.DEATH),
            )
        }
    }

    @Test
    fun `afraid art is only shown while the pet is in an upright pose`() {
        for (animal in Animal.entries) {
            val json = JSONObject(File(rawDir, "animal_${animal.name.lowercase()}.json").readText())
            for (stage in 0..AnimalMarkers.LAST_UPRIGHT_STAGE) {
                assertTrue(visiblePose(json, AnimalMarkers.idle(stage)) in UPRIGHT_POSES)
            }
            for (stage in AnimalMarkers.LAST_UPRIGHT_STAGE + 1 until AnimalHealth.ALIVE_STAGES) {
                assertTrue(visiblePose(json, AnimalMarkers.idle(stage)) !in UPRIGHT_POSES)
            }
        }
    }

    @Test
    fun `every frame a marker plays shows that marker's own pose`() {
        val poses = mapOf(
            AnimalMarkers.idle(0) to setOf("healthy", "blink"),
            AnimalMarkers.idle(1) to setOf("worried"),
            AnimalMarkers.idle(2) to setOf("worried"),
            AnimalMarkers.idle(3) to setOf("hurt"),
            AnimalMarkers.idle(4) to setOf("flinch"),
            AnimalMarkers.AFRAID to setOf("afraid"),
            AnimalMarkers.DEAD to setOf("dead"),
        )
        for (animal in Animal.entries) {
            val json = JSONObject(File(rawDir, "animal_${animal.name.lowercase()}.json").readText())
            for ((marker, allowed) in poses) {
                val m = marker(json, marker)
                for (frame in markerFrames(m.getDouble("tm").toFloat(), m.getDouble("dr").toFloat())) {
                    val pose = visiblePoseAt(json, frame.toDouble())
                    assertTrue("$animal $marker shows $pose at frame $frame", pose in allowed)
                }
            }
        }
    }

    @Test
    fun `idle loops stepped at a lower rate still show every pose, blinks included`() {
        for (animal in Animal.entries) {
            val json = JSONObject(File(rawDir, "animal_${animal.name.lowercase()}.json").readText())
            for (stage in 0 until AnimalHealth.ALIVE_STAGES) {
                val m = marker(json, AnimalMarkers.idle(stage))
                fun poses(stride: Int) = markerFrames(m.getDouble("tm").toFloat(), m.getDouble("dr").toFloat(), stride)
                    .map { visiblePoseAt(json, it.toDouble()) }.toSet()
                assertEquals("$animal idle_$stage", poses(1), poses(IDLE_FRAME_STRIDE))
            }
        }
    }

    private fun marker(json: JSONObject, name: String): JSONObject {
        val markers = json.getJSONArray("markers")
        return (0 until markers.length()).map(markers::getJSONObject).first { it.getString("cm") == name }
    }

    // Name of the pose layer shown at the marker's first frame
    private fun visiblePose(json: JSONObject, marker: String): String = visiblePoseAt(json, marker(json, marker).getDouble("tm"))

    // Name of the pose layer whose hold-keyed opacity is 100 at this frame
    private fun visiblePoseAt(json: JSONObject, frame: Double): String {
        val layers = json.getJSONArray("layers")
        val visible = (0 until layers.length()).map(layers::getJSONObject).filter { layer ->
            val opacity = layer.getJSONObject("ks").getJSONObject("o")
            if (opacity.getInt("a") == 0) return@filter false
            val keys = opacity.getJSONArray("k")
            val last = (0 until keys.length()).map(keys::getJSONObject).last { it.getDouble("t") <= frame }
            last.getJSONArray("s").getDouble(0) > 0
        }
        return visible.single().getString("nm")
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

    private companion object {
        // Atlas poses sitting up like the afraid art; the rest lie down
        val UPRIGHT_POSES = setOf("healthy", "blink", "worried")
    }
}
