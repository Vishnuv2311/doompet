package dev.vishnuv.realitycheck.ui.record

import dev.vishnuv.realitycheck.overlay.StillKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DayFacesTest {
    @Test
    fun headCropOnlyForDeadPets() {
        assertEquals(DEAD_PET_CROP, faceCrop(StillKind.PET, true))
        assertEquals(ALIVE_CROP, faceCrop(StillKind.CAR, true))
        assertEquals(ALIVE_CROP, faceCrop(StillKind.FRAMES, true))
        assertEquals(ALIVE_CROP, faceCrop(StillKind.PET, false))
    }

    @Test
    fun oneSizeFitsTheNarrowestCrop() {
        assertTrue(faceSizePx(47) * (DEAD_PET_CROP.right - DEAD_PET_CROP.left) >= 47f)
        assertTrue(faceSizePx(47) <= 101)
    }
}
