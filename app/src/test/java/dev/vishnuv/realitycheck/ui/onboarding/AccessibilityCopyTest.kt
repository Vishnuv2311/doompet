package dev.vishnuv.realitycheck.ui.onboarding

import dev.vishnuv.realitycheck.ui.home.spotDrop
import dev.vishnuv.realitycheck.ui.home.spotRadius
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Play reviews this screen: the words are held to the letter
class AccessibilityCopyTest {
    @Test
    fun titleNamesThePet() {
        assertEquals("To see reels, Cat needs Accessibility", accessibilityTitle("Cat"))
    }

    @Test
    fun readsSaysWhatTheServiceDoes() {
        assertEquals(
            listOf(
                "Reads what's on screen in Instagram, Facebook, YouTube and Snapchat, only to spot reels and count them.",
                "Never reads what you type. In other apps it only notices which app is open, for app limits.",
                "Counts stay on this phone. Nothing gets blocked unless you set an app limit.",
            ),
            READS.map { it.bold + it.rest },
        )
    }

    @Test
    fun boldPartsAreTheClaims() {
        assertEquals(
            listOf("Reads what's on screen in Instagram, Facebook, YouTube and Snapchat", "Never reads what you type.", "Counts stay on this phone."),
            READS.map { it.bold },
        )
    }

    // The light is drawn inside the stage's box, so the box must hold the whole pool in both themes: a box
    // that cuts it leaves a hard edge on the page
    @Test
    fun theLightFitsItsBox() {
        val pet = HEAD_PET_DP.toFloat()
        val w = HEAD_STAGE_W_DP.toFloat()
        val h = HEAD_STAGE_H_DP.toFloat()
        val cx = w / 2
        val cy = HEAD_PET_Y_DP + spotDrop(pet, dead = false)
        for (dark in listOf(false, true)) {
            val r = spotRadius(pet, w, dark)
            assertTrue("left, dark=$dark", cx - r >= 0f)
            assertTrue("right, dark=$dark", cx + r <= w)
            assertTrue("top, dark=$dark", cy - r >= 0f)
            assertTrue("bottom, dark=$dark", cy + r <= h)
            // The mockup's pool is about 150 dp across
            assertTrue("pool, dark=$dark", r * 2 >= 140f)
            // Above the slot: the stage's top is where the pet's middle lands on the slot's middle, and the
            // page leaves headTopRoomDp there (one value for both themes), so the scroll viewport never cuts the pool
            val stageTopAboveSlot = HEAD_PET_Y_DP - HEAD_SLOT_DP / 2f
            val poolTopAboveSlot = stageTopAboveSlot - (cy - r)
            assertTrue("room, dark=$dark: $poolTopAboveSlot > ${headTopRoomDp()}", poolTopAboveSlot <= headTopRoomDp() + 0.01f)
        }
    }
}
