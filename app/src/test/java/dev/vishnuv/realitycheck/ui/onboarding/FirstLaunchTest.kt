package dev.vishnuv.realitycheck.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

class FirstLaunchTest {
    @Test fun doneGoesHome() = assertEquals(StartDecision(FirstScreen.HOME, false, false, false), decideStart(LaunchFacts(done = true, checked = true, serviceOn = false, legacyDone = true, touched = true)))
    @Test fun serviceOnGoesHomeAndFinishes() = assertEquals(StartDecision(FirstScreen.HOME, true, false, true), decideStart(LaunchFacts(false, true, true, false, false)))
    @Test fun newUserMidOnboardingRestartsAtWelcome() = assertEquals(StartDecision(FirstScreen.WELCOME, false, false, false), decideStart(LaunchFacts(false, true, false, true, true)))
    @Test fun legacyUserSeesAccessibilityOverHome() = assertEquals(StartDecision(FirstScreen.ACCESSIBILITY, true, true, true), decideStart(LaunchFacts(false, false, false, true, false)))
    @Test fun rebuildTesterGoesHome() = assertEquals(StartDecision(FirstScreen.HOME, true, false, true), decideStart(LaunchFacts(false, false, false, false, true)))
    @Test fun freshInstallSeesWelcome() = assertEquals(StartDecision(FirstScreen.WELCOME, false, false, true), decideStart(LaunchFacts(false, false, false, false, false)))
}
