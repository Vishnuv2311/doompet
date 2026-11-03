package dev.vishnuv.realitycheck.ui.home

import dev.vishnuv.realitycheck.ui.theme.DarkRcColors
import dev.vishnuv.realitycheck.ui.theme.LightRcColors
import dev.vishnuv.realitycheck.ui.theme.RcColors
import dev.vishnuv.realitycheck.ui.theme.contrast
import org.junit.Assert.assertTrue
import org.junit.Test

// Grey text near the stage must read on the light behind it. All sizes in dp; the light is centred
// spotDrop below the pet's middle, and in the worst case the pet's box touches its slot's top and bottom.
class StageSpotTest {
    // A tall phone with the full pet, and a small one with the pet shrunk
    private val layouts = listOf(411f to PET_MAX_DP.toFloat(), 360f to PET_MIN_SLOT_DP.toFloat())

    // The watching pill's text: its 48 dp box ends where the slot starts, the glyphs about 16 dp above that
    private fun pillDistance(pet: Float) = pet / 2 + spotDrop(pet, dead = false) + 16f

    // Under the slot: the 80 sp count, the limit pill (its edit icon about 16 dp down it) and the health label
    // (bar and spacers, then the label's glyphs)
    private fun editIconDistance(pet: Float) = pet / 2 - spotDrop(pet, dead = false) + 82f + 16f
    private fun healthDistance(pet: Float) = pet / 2 - spotDrop(pet, dead = false) + 82f + 48f + 24f

    private fun behind(c: RcColors, width: Float, pet: Float, distance: Float) =
        spotColorAt(spotlight(c.stagePool, c.stageEdge, c.isDark), distance / spotRadius(pet, width, c.isDark))

    private fun check(c: RcColors, what: String, distance: (Float) -> Float, need: Double) {
        for ((width, pet) in layouts) {
            val ratio = contrast(c.textSecondary, behind(c, width, pet, distance(pet)))
            assertTrue("$what, ${if (c.isDark) "dark" else "light"}, $pet dp pet: $ratio", ratio >= need)
        }
    }

    @Test fun watchingPillReads() {
        check(LightRcColors, "pill", ::pillDistance, 4.5)
        check(DarkRcColors, "pill", ::pillDistance, 4.5)
    }

    @Test fun healthLabelReads() {
        check(LightRcColors, "health", ::healthDistance, 4.5)
        check(DarkRcColors, "health", ::healthDistance, 4.5)
    }

    // An icon needs 3:1
    @Test fun editIconReads() {
        check(LightRcColors, "edit icon", ::editIconDistance, 3.0)
        check(DarkRcColors, "edit icon", ::editIconDistance, 3.0)
    }
}
