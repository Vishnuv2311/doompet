package dev.vishnuv.realitycheck.scene.frames

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertTrue
import org.junit.Test

class FramePlansTest {
    // A plan is a scene.json whose frames are prompts; with the prompts swapped for file names it must have
    // no problems, so a plan is checked for free before any picture is paid for
    @Test fun `every frame plan is a valid scene`() {
        val plans = File("../tools/frames/plans").listFiles { f -> f.extension == "json" }.orEmpty()
        assertTrue("no plans", plans.size >= 2)
        for (f in plans) {
            val o = Json.parseToJsonElement(f.readText()).jsonObject
            val n = o.getValue("frames").jsonArray.size
            val asScene = JsonObject(o - "style" + ("frames" to JsonArray((0 until n).map { JsonPrimitive("f%03d.webp".format(it)) })))
            val parsed = parseScene(asScene.toString())
            assertTrue("${f.name}: $parsed", parsed is ParsedScene.Ok)
        }
    }
}
