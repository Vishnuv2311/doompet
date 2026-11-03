package dev.vishnuv.realitycheck.ui.onboarding

import dev.vishnuv.realitycheck.ui.theme.contrast
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemWarningTest {
    @Test
    fun textReadsOnTheDrawing() = listOf("light" to LightSysDialog, "dark" to DarkSysDialog).forEach { (name, d) ->
        assertTrue("title, $name", contrast(d.title, d.surface) >= 4.5)
        assertTrue("body, $name", contrast(d.body, d.surface) >= 4.5)
        assertTrue("accent, $name", contrast(d.accent, d.surface) >= 4.5)
    }
}
