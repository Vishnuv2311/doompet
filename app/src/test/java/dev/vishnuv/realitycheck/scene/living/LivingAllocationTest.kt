package dev.vishnuv.realitycheck.scene.living

import java.io.File
import java.lang.management.ManagementFactory
import org.junit.Assert.assertTrue
import org.junit.Test

// A frame allocates nothing: LivingSim.step runs up to 24 times a second for hours over the reel apps
class LivingAllocationTest {
    private val geo = Geometry(400f, 900f, 20f, 460f, 160f, 2f)
    private val info = LivingInfo(hasWoken = true, hasHurt = true, hasFinal = true, staysArtHeight = 1f)
    private val threads = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

    private fun lab(id: String) = livingJson.decodeFromString(Recipe.serializer(), File("src/labScenes/assets/living/$id/recipe.json").readText())

    // Bytes allocated by frames from..to (1 ms apart), after the same span once to warm up
    private fun LivingSim.bytes(from: Long, to: Long): Long {
        for (t in from until to) step(t)
        val id = Thread.currentThread().id
        val before = threads.getThreadAllocatedBytes(id)
        for (t in to until to + (to - from)) step(t)
        return threads.getThreadAllocatedBytes(id) - before
    }

    @Test fun `a frame of a volley in flight allocates nothing`() {
        // The pigeon bobs while the hand winds up and the pebble flies
        val s = LivingSim(lab("pigeon"), squareBody(), info, geo, seed = 3)
        s.start(0, 10, 0)
        s.hit(1, 10, 0, animate = true)
        s.hit(2, 10, 1, animate = true)
        val bytes = s.bytes(400, 500)
        assertTrue("allocated $bytes bytes", bytes < 512)
    }

    @Test fun `a frame of a dead scene twitching allocates nothing`() {
        val s = LivingSim(lab("pigeon").copy(dead = DeadMove.TWITCH), squareBody(), info, geo, seed = 3)
        s.alwaysOn = true
        s.start(10, 10, 0)
        val bytes = s.bytes(0, 3000)
        assertTrue("allocated $bytes bytes", bytes < 512)
    }

    @Test fun `a frame of a hurt scene moving allocates nothing`() {
        val s = LivingSim(lab("dog"), squareBody(), info, geo, seed = 3)
        s.alwaysOn = true
        s.start(6, 10, 0)
        val bytes = s.bytes(0, 2000)
        assertTrue("allocated $bytes bytes", bytes < 512)
    }
}
