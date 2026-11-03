package dev.vishnuv.realitycheck.ui.limits

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LimitsPermissionsTest {
    @Test fun usageAccessRowLabels() {
        assertEquals("Usage access, off. For app limits. Turn on", usageAccessRow(false) {}.label)
        assertEquals("Usage access, on. For app limits", usageAccessRow(true) {}.label)
    }

    @Test fun usageAccessRowOpens() {
        var opened = false
        val row = usageAccessRow(true) { opened = true }
        row.onOpen()
        assertTrue(opened)
    }
}
