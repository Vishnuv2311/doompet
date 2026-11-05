package dev.vishnuv.realitycheck.ui.onboarding

import dev.vishnuv.realitycheck.overlay.SceneChoice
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
    fun theBabyIsBittenAndGetsSickNeverThrownAtOrDead() {
        val baby = welcomeCopy(SceneChoice.BABY.ref, 30)
        assertEquals(
            WelcomeCopy("Meet your baby.", "Each reel you scroll sends a mosquito. By 30 bites, it's very sick.", "Send a mosquito", "Next", bites = true),
            baby,
        )
        assertEquals("30 bites a day makes it very sick. You can swap it later in Scenes.", pickLine(30, SceneChoice.BABY))
    }

    @Test
    fun theOtherScenesKeepTheirWords() {
        for (choice in listOf(SceneChoice.CAT, SceneChoice.CAR)) {
            assertEquals(
                WelcomeCopy("Meet your pet.", welcomeLine(30), "Tap to throw", "Pick your pet", bites = false),
                welcomeCopy(choice.ref, 30),
            )
            assertEquals(pickLine(30), pickLine(30, choice))
        }
    }

    @Test
    fun pickOffersSixVictimsBabyFirst() {
        assertEquals(listOf("Baby", "Cat", "Dog", "Bunny", "Panda", "Car"), PICK_CHOICES.map { it.label })
    }
}
