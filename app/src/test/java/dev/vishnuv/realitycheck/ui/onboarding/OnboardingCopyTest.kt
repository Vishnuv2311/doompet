package dev.vishnuv.realitycheck.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingCopyTest {
    @Test
    fun welcomeLineNamesTheLimit() {
        assertEquals("Each reel you scroll throws one of these. It survives 30 a day.", welcomeLine(30))
    }

    @Test
    fun pickLineNamesTheLimitAndTheWayBack() {
        assertEquals("It survives 45 a day. You can swap it later in Scenes.", pickLine(45))
    }

    @Test
    fun pickOffersFiveVictimsInOrder() {
        assertEquals(listOf("Cat", "Dog", "Bunny", "Panda", "Car"), PICK_CHOICES.map { it.label })
    }
}
