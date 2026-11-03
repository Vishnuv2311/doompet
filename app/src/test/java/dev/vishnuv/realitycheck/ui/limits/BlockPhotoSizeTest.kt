package dev.vishnuv.realitycheck.ui.limits

import org.junit.Assert.assertEquals
import org.junit.Test

class BlockPhotoSizeTest {
    @Test fun smallerThanTheScreenIsWhole() {
        assertEquals(1, photoSampleSize(1200, 1600, 2400))
        assertEquals(1, photoSampleSize(0, 0, 2400))
    }

    @Test fun halvesWhileBothSidesStillCoverTheScreen() {
        // A 1600 px photo on a 640 px screen: 800 covers it, 400 wouldn't
        assertEquals(2, photoSampleSize(1600, 1600, 640))
        assertEquals(4, photoSampleSize(6000, 4000, 900))
        // The short side decides: 1600 x 900 at 2 would leave 450, under 640
        assertEquals(1, photoSampleSize(1600, 900, 640))
    }
}
