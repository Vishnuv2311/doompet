package dev.vishnuv.realitycheck.ui.limits

import dev.vishnuv.realitycheck.limits.Access
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LimitsCopyTest {
    @Test fun durations() {
        assertEquals("0m", formatDuration(59_000)); assertEquals("27m", formatDuration(27 * 60_000L))
        assertEquals("1h", formatDuration(60 * 60_000L)); assertEquals("1h 12m", formatDuration(72 * 60_000L))
        assertEquals("2h", formatMinutes(120)); assertEquals("45m", formatMinutes(45))
    }

    @Test fun cardLines() {
        assertEquals("27m of 45m", cardLine(27 * 60_000L, 45))
        assertEquals("1h 12m of 1h 30m", cardLine(72 * 60_000L, 90))
        assertEquals("Closed till midnight", cardLine(45 * 60_000L, 45))
        assertEquals("Limit 45m", cardLine(null, 45))
    }

    @Test fun rowLines() {
        assertEquals("1h 4m today", rowLine(64 * 60_000L)); assertEquals("Under 1m today", rowLine(20_000))
        assertEquals("Not opened today", rowLine(0)); assertNull(rowLine(null))
    }

    @Test fun helperWhenAlreadyOver() {
        assertEquals(
            "At 45m Instagram closes until midnight.",
            limitHelper("Instagram", 45, 20 * 60_000L),
        )
        assertEquals(
            "Instagram has had 52m today, so it closes the next time it opens.",
            limitHelper("Instagram", 15, 52 * 60_000L),
        )
    }

    @Test fun helperWithoutUsageIsTheUsualLine() =
        assertEquals(
            "At 45m Instagram closes until midnight.",
            limitHelper("Instagram", 45, null),
        )

    @Test fun blockCopy() {
        assertEquals("45m of 45m. It opens again at midnight.", blockLine(45 * 60_000L + 30_000, 45))
    }

    @Test fun paused() {
        assertEquals(
            "Limits are paused. DoomPet can't see app time without usage access.",
            pausedLine(Access.USAGE),
        )
        assertEquals(
            "Limits are paused. They need Accessibility.",
            pausedLine(Access.ACCESSIBILITY),
        )
    }

    private val chrome = AppRow("com.android.chrome", "Chrome", 64 * 60_000L, null)
    private val gmail = AppRow("com.google.android.gm", "Gmail", 12 * 60_000L, 30)
    private val maps = AppRow("com.google.android.apps.maps", "Maps", 9 * 60_000L, null)

    @Test fun arrangeSplitsFiltersAndSorts() {
        val rows = listOf(maps, gmail, chrome)
        val all = arrange(rows, "", Sort.TIME)
        assertEquals(listOf(gmail), all.limited)
        assertEquals(listOf(chrome, maps), all.others)
        assertEquals(listOf(maps), arrange(rows, "MAP", Sort.TIME).others)
        assertEquals(listOf(maps), arrange(rows, "  apps.maps ", Sort.TIME).others)
        assertEquals(listOf(chrome, maps), arrange(rows, "", Sort.NAME).others)
    }

    @Test fun timeSortBreaksTiesByLabel() {
        val a = AppRow("p.b", "Beta", 5 * 60_000L, null)
        val b = AppRow("p.a", "alpha", 5 * 60_000L, null)
        assertEquals(listOf(b, a), arrange(listOf(a, b), "", Sort.TIME).others)
    }

    @Test fun withoutUsageTimeSortFallsBackToName() {
        val rows = listOf(maps, chrome).map { it.copy(usedMs = null) }
        assertEquals(listOf("Chrome", "Maps"), arrange(rows, "", Sort.TIME).others.map { it.label })
        assertEquals("By name", sortLabel(Sort.TIME, false))
        assertEquals("By time today", sortLabel(Sort.TIME, true))
        assertEquals("By name", sortLabel(Sort.NAME, true))
    }

    @Test fun openLabelCounts() {
        assertEquals("Open in 5s", openLabel(5))
        assertEquals("Open in 1s", openLabel(1))
    }

    @Test fun openLabelAtZero() {
        assertEquals("Open for 15 minutes", openLabel(0))
        assertEquals("Open for 15 minutes", openLabel(-1))
    }

    @Test fun openLabelLast() {
        assertEquals("Open for 15 minutes, last one today", openLabel(0, last = true))
        assertEquals("Open in 3s", openLabel(3, last = true))
    }

    // Make your own and Edit both carry the stepper's change into the editor, which saves it with the design
    @Test fun editorTakesANewOrChangedLimit() {
        assertEquals(45, limitToSave(current = null, value = 45))
        assertEquals(30, limitToSave(current = 45, value = 30))
        assertNull(limitToSave(current = 45, value = 45))
    }
}
