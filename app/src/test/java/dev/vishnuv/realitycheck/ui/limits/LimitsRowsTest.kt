package dev.vishnuv.realitycheck.ui.limits

import dev.vishnuv.realitycheck.data.AppLimit
import dev.vishnuv.realitycheck.limits.InstalledApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LimitsRowsTest {
    private val chrome = InstalledApp("com.android.chrome", "Chrome")
    private val settings = InstalledApp("com.android.settings", "Settings")
    private val launcher = InstalledApp("com.google.android.apps.nexuslauncher", "Pixel Launcher")
    private val maps = InstalledApp("com.google.android.apps.maps", "Maps")

    @Test fun exemptAppsAreNotListed() {
        val rows = rowsOf(
            installed = listOf(chrome, settings, launcher),
            used = mapOf(settings.packageName to 5 * 60_000L),
            limits = listOf(AppLimit(settings.packageName, 10)),
            exempt = setOf(settings.packageName, launcher.packageName),
        )
        assertEquals(listOf("com.android.chrome"), rows.map { it.packageName })
        assertTrue(rows.none { it.limitMinutes != null })
    }

    @Test fun limitsAndTimeAttach() {
        val rows = rowsOf(
            installed = listOf(chrome, maps),
            used = mapOf(chrome.packageName to 64 * 60_000L),
            limits = listOf(AppLimit(chrome.packageName, 45)),
            exempt = emptySet(),
        )
        assertEquals(AppRow("com.android.chrome", "Chrome", 64 * 60_000L, 45), rows[0])
        assertEquals(AppRow("com.google.android.apps.maps", "Maps", 0L, null), rows[1])
    }

    @Test fun noAccessLeavesTimeUnknown() {
        val rows = rowsOf(listOf(chrome, maps), null, listOf(AppLimit(chrome.packageName, 45)), emptySet())
        assertEquals(listOf(null, null), rows.map { it.usedMs })
        assertEquals(45, rows[0].limitMinutes)
    }

    @Test fun uninstalledLimitedAppHasNoRow() {
        val rows = rowsOf(listOf(maps), emptyMap(), listOf(AppLimit("com.gone.app", 30)), emptySet())
        assertEquals(listOf("com.google.android.apps.maps"), rows.map { it.packageName })
    }
}
