package dev.vishnuv.realitycheck.scene

import org.junit.Assert.assertEquals
import org.junit.Test

class VictimSizeTest {
    @Test fun `a phone that never set a size gets 100 percent, 68 dp`() {
        assertEquals(VictimSize.DEFAULT, VictimSize.decode(null, null, false))
        assertEquals(100, VictimSize.DEFAULT)
        assertEquals(68f, VictimSize.dp(VictimSize.DEFAULT), 0.001f)
    }
    @Test fun `an old install with the big victim keeps its size`() {
        assertEquals(VICTIM_BIG_DP.toFloat(), VictimSize.dp(VictimSize.decode(null, null, true)), 0.5f)
    }
    @Test fun `a size saved as a percent of 80 dp keeps its size`() {
        // 140% of 80 dp was 112 dp; 85% was 68 dp; 60% and 160% were the old ends
        assertEquals(165, VictimSize.decode(null, 140, false))
        assertEquals(100, VictimSize.decode(null, 85, true))
        for (old in 60..160 step 5) {
            assertEquals(80f * old / 100f, VictimSize.dp(VictimSize.fromOld(old)), 2f)
        }
    }
    @Test fun `new size takes precedence over the old settings`() {
        assertEquals(75, VictimSize.decode(75, 140, true))
        assertEquals(150, VictimSize.decode(150, null, false))
    }
    @Test fun `out of range settings cannot build an oversized or zero overlay`() {
        assertEquals(47.6f, VictimSize.dp(-1), 0.001f)
        assertEquals(129.2f, VictimSize.dp(Int.MAX_VALUE), 0.001f)
    }
    @Test fun `double tap grows small sizes and restores enlarged sizes`() {
        assertEquals(VictimSize.LARGE, VictimSize.toggled(VictimSize.MIN))
        assertEquals(VictimSize.LARGE, VictimSize.toggled(VictimSize.DEFAULT))
        assertEquals(VictimSize.DEFAULT, VictimSize.toggled(VictimSize.MAX))
    }
    @Test fun `double tap on an old big victim goes back to the default size`() {
        assertEquals(VictimSize.DEFAULT, VictimSize.toggled(VictimSize.decode(null, null, true)))
        assertEquals(VictimSize.LARGE, VictimSize.toggled(VictimSize.decode(null, null, false)))
    }
    @Test fun `presets sit inside the range on the slider's steps`() {
        for (p in listOf(VictimSize.MIN, VictimSize.SMALL, VictimSize.DEFAULT, VictimSize.LARGE, VictimSize.MAX)) {
            assertEquals(p, VictimSize.clamp(p))
            assertEquals(0, (p - VictimSize.MIN) % VictimSize.STEP)
        }
    }
}
