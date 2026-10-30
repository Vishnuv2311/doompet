package dev.vishnuv.realitycheck.scene.frames

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertTrue
import org.junit.Test

class FramePlansTest {
    // A plan is a scene.json whose frames are prompts, each with its weight; with the prompts swapped for
    // file names (as make.mjs writes it) it must have no problems, so a plan is checked for free before any
    // picture is paid for
    @Test fun `every frame plan is a valid scene with a weight for every frame`() {
        val plans = File("../tools/frames/plans").listFiles { f -> f.extension == "json" }.orEmpty()
        assertTrue("no plans", plans.size >= 2)
        for (f in plans) {
            val o = Json.parseToJsonElement(f.readText()).jsonObject
            val frames = o.getValue("frames").jsonArray.map { it.jsonObject }
            frames.forEachIndexed { i, fr -> assertTrue("${f.name}: frame $i has no weight", "weight" in fr) }
            val asScene = JsonObject(
                o - "style" +
                    ("frames" to JsonArray(frames.indices.map { JsonPrimitive("f%03d.webp".format(it)) })) +
                    ("weights" to JsonArray(frames.map { JsonPrimitive(it.getValue("weight").jsonPrimitive.int) })),
            )
            val parsed = parseScene(asScene.toString())
            assertTrue("${f.name}: $parsed", parsed is ParsedScene.Ok)
        }
    }
}
