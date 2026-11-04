package dev.vishnuv.realitycheck.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class HiddenCreatorsTest {
    @Test fun `the row counts creators`() {
        assertEquals("1 creator hidden", hiddenSummary(1))
        assertEquals("2 creators hidden", hiddenSummary(2))
        assertEquals("12 creators hidden", hiddenSummary(12))
    }
}
