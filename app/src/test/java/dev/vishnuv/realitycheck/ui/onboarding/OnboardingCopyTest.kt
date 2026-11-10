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
    fun theBabyIsBittenAndGetsSickNeverThrownAtOrDead() {
        val baby = welcomeCopy(SceneChoice.BABY.ref, 30)
        assertEquals(
            WelcomeCopy("Meet your baby.", "Each reel you scroll sends a mosquito. By 30 bites, it's very sick.", "Send a mosquito", "Next", bites = true),
            baby,
        )
    }

    @Test
    fun theOtherScenesKeepTheirWords() {
        for (choice in listOf(SceneChoice.CAT, SceneChoice.CAR)) {
            assertEquals(
                WelcomeCopy("Meet your pet.", welcomeLine(30), "Tap to throw", "Pick your pet", bites = false),
                welcomeCopy(choice.ref, 30),
            )
        }
    }

    @Test
    fun pickOffersSixVictimsBabyFirst() {
        assertEquals(listOf("Baby", "Kitten", "Puppy", "Snow bunny", "Messy panda", "Car"), PICK_CHOICES.map { it.label })
    }
}
