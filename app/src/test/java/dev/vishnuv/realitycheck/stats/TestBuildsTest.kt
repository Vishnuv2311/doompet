package dev.vishnuv.realitycheck.stats

import dev.vishnuv.realitycheck.BuildConfig
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Builds made for testing must not count as installs or users: everything that reports follows one switch. */
class TestBuildsTest {
    private val manifest = File("src/main/AndroidManifest.xml").readText()

    private fun valueOf(name: String): String? =
        Regex("""android:name="${Regex.escape(name)}"\s+android:value="([^"]*)"""").find(manifest)?.groupValues?.get(1)

    @Test
    fun everySwitchThatReportsFollowsStatsOn() {
        val switches = listOf(
            "firebase_analytics_collection_enabled",
            "firebase_crashlytics_collection_enabled",
            // Meta's own install, app open and advertising id
            "com.facebook.sdk.AutoLogAppEventsEnabled",
            "com.facebook.sdk.AdvertiserIDCollectionEnabled",
        )
        for (name in switches) assertEquals(name, "\${statsOn}", valueOf(name))
    }

    // The unit tests run against the debug build
    @Test
    fun aDebugBuildReportsNothing() = assertFalse(BuildConfig.STATS_ON)

    // Only builds for remote testers (-PtesterBuild) show their version over reel apps; Play's builds never do
    @Test
    fun theReleaseWorkflowNeverMakesATesterBuild() =
        assertFalse("testerBuild" in File("../.github/workflows/release.yml").readText())
}
