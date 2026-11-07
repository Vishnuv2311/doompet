package dev.vishnuv.realitycheck.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppConfigTest {
    @Test fun `no document sets no floor`() {
        assertEquals(AppConfig(), AppConfig.parse(null))
        assertFalse(AppConfig.parse(null).mustUpdate(1))
    }

    @Test fun `versions below the floor must update, the floor itself carries on`() {
        val c = AppConfig.parse(mapOf("minVersion" to 7L, "nudgeVersion" to 9L))
        assertTrue(c.mustUpdate(6))
        assertFalse(c.mustUpdate(7))
        assertTrue(c.shouldNudge(8))
        assertFalse(c.shouldNudge(9))
    }

    @Test fun `bad values count as no floor`() {
        assertEquals(AppConfig(), AppConfig.parse(mapOf("minVersion" to "7", "nudgeVersion" to -3L)))
        assertEquals(AppConfig(), AppConfig.parse(mapOf("minVersion" to 7.5, "nudgeVersion" to 9_000_000_000L)))
        assertEquals(7, AppConfig.parse(mapOf("minVersion" to 7.0)).minVersion)
    }

    @Test fun `the cache round-trips firestore values`() {
        val doc = mapOf("minVersion" to 7L, "instagram" to mapOf("reelBy" to listOf("Reel by ", "Reel de ")), "on" to true, "x" to null)
        assertEquals(doc, fromJson(toJson(doc)))
    }

    @Test fun `repoUrl takes a github address`() {
        val url = "https://github.com/a/doompet"
        assertEquals(url, AppConfig.parse(mapOf("repoUrl" to url)).repoUrl)
    }

    @Test fun `repoUrl keeps the built-in otherwise`() {
        val bad = listOf<Any?>(null, 5L, "http://github.com/a", "https://evil.com/x", "https://github.com.evil.com/x", "https://github.com", "https://github.com/")
        for (v in bad) {
            assertEquals("$v", AppConfig.DEFAULT_REPO_URL, AppConfig.parse(mapOf("repoUrl" to v)).repoUrl)
        }
        assertEquals(AppConfig.DEFAULT_REPO_URL, AppConfig.parse(null).repoUrl)
        assertEquals("https://github.com/Vishnuv2311/RealityCheck", AppConfig.DEFAULT_REPO_URL)
    }
}
