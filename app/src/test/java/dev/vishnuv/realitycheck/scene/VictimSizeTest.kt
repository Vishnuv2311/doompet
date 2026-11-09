package dev.vishnuv.realitycheck.scene

import org.junit.Assert.assertEquals
import org.junit.Test

class VictimSizeTest {
    @Test fun `an old install with the big victim keeps its size`() {
        assertEquals(VICTIM_BIG_DP.toFloat(), VictimSize.dp(VictimSize.decode(null, true)), 0.001f)
    }
    @Test fun `new size takes precedence over old double tap preference`() {
        assertEquals(75, VictimSize.decode(75, true))
        assertEquals(150, VictimSize.decode(150, false))
    }
    @Test fun `out of range settings cannot build an oversized or zero overlay`() {
        assertEquals(48f, VictimSize.dp(-1), 0.001f)
        assertEquals(128f, VictimSize.dp(Int.MAX_VALUE), 0.001f)
    }
    @Test fun `double tap grows small sizes and restores enlarged sizes`() {
        assertEquals(VictimSize.LARGE, VictimSize.toggled(60))
        assertEquals(VictimSize.LARGE, VictimSize.toggled(VictimSize.DEFAULT))
        assertEquals(VictimSize.DEFAULT, VictimSize.toggled(160))
    }
    @Test fun `double tap on an old big victim goes back to the default size`() {
        assertEquals(VictimSize.DEFAULT, VictimSize.toggled(VictimSize.decode(null, true)))
        assertEquals(VictimSize.LARGE, VictimSize.toggled(VictimSize.decode(null, false)))
    }
    @Test fun `presets sit inside the range on the slider's 5 percent steps`() {
        for (p in listOf(VictimSize.MIN, VictimSize.SMALL, VictimSize.DEFAULT, VictimSize.LARGE, VictimSize.MAX)) {
            assertEquals(p, VictimSize.clamp(p))
            assertEquals(0, (p - VictimSize.MIN) % 5)
        }
    }
    @Test fun `a phone that never set a size starts a little under the old 80 dp`() {
        assertEquals(68f, VictimSize.dp(VictimSize.decode(null, false)), 0.001f)
    }
}
