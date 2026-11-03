package dev.vishnuv.realitycheck.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceListTest {
    private val ours = "dev.vishnuv.realitycheck/dev.vishnuv.realitycheck.service.ReelService"

    @Test
    fun `our service among others is listed`() {
        assertTrue(serviceListed("a/.X:dev.vishnuv.realitycheck/dev.vishnuv.realitycheck.service.ReelService", ours))
    }

    @Test
    fun `nothing enabled is not listed`() {
        assertFalse(serviceListed(null, ours))
        assertFalse(serviceListed("", ours))
    }

    @Test
    fun `the first release's grant does not count`() {
        assertFalse(serviceListed("dev.vishnuv.realitycheck/.doomscroll.service.ReelCounterService", ours))
    }

    @Test
    fun `case is ignored and the short form counts`() {
        assertTrue(serviceListed("DEV.vishnuv.realitycheck/dev.vishnuv.realitycheck.service.reelservice", ours))
        assertTrue(serviceListed("x/.Y:dev.vishnuv.realitycheck/.service.ReelService", ours))
    }

    @Test
    fun `another app's service of the same name is not ours`() {
        assertFalse(serviceListed("other.app/other.app.service.ReelService", ours))
    }
}
