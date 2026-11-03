package dev.vishnuv.realitycheck.ui.onboarding

import dev.vishnuv.realitycheck.ui.Route.Accessibility
import dev.vishnuv.realitycheck.ui.Route.Home
import dev.vishnuv.realitycheck.ui.Route.Make
import dev.vishnuv.realitycheck.ui.Route.Pick
import dev.vishnuv.realitycheck.ui.Route.Settings
import dev.vishnuv.realitycheck.ui.Route.Welcome
import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingRoutesTest {
    @Test fun doneStripsOnboarding() {
        assertEquals(listOf(Home), guardStack(listOf(Welcome, Pick, Accessibility(true)), done = true))
    }

    @Test fun doneKeepsPushedAccessibility() {
        val stack = listOf(Home, Accessibility(false))
        assertEquals(stack, guardStack(stack, true))
    }

    @Test fun notDoneLeavesOnboarding() {
        assertEquals(listOf(Welcome, Pick), guardStack(listOf(Welcome, Pick), false))
        assertEquals(listOf(Welcome), guardStack(emptyList(), false))
    }

    @Test fun requestDuringOnboardingStacksOnTop() {
        assertEquals(listOf(Welcome, Pick, Make(yourAi = true)), withRequested(listOf(Welcome, Pick), Make(yourAi = true), done = false))
        assertEquals(listOf(Home, Make(yourAi = true)), withRequested(listOf(Welcome, Pick), Make(yourAi = true), done = true))
    }

    @Test fun requestForTheTopChangesNothing() {
        val stack = listOf(Home, Settings, Make(yourAi = true))
        assertEquals(stack, withRequested(stack, Make(yourAi = true), done = true))
        assertEquals(listOf(Welcome, Make()), withRequested(listOf(Welcome, Make()), Make(), done = false))
    }

    @Test fun notNowNeverLocksOut() {
        assertEquals(listOf(Home), exitAccessibility(listOf(Welcome, Pick, Accessibility(true)), true))
        assertEquals(listOf(Home), exitAccessibility(listOf(Home, Accessibility(false)), false))
    }

    @Test fun grantedOnResumeLeaves() {
        assertEquals(listOf(Home, Settings), exitAccessibility(listOf(Home, Settings, Accessibility(false)), false))
    }

    @Test fun exitingALoneRouteGoesHome() {
        assertEquals(listOf(Home), exitAccessibility(listOf(Accessibility(false)), false))
    }

    @Test fun legacyStartsOverHome() {
        assertEquals(listOf(Home, Accessibility(false)), startStack(FirstScreen.ACCESSIBILITY))
        assertEquals(listOf(Home), startStack(FirstScreen.HOME))
        assertEquals(listOf(Welcome), startStack(FirstScreen.WELCOME))
    }
}
