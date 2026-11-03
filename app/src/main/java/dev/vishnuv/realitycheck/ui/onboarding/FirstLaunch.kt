package dev.vishnuv.realitycheck.ui.onboarding

/** Where the first screen of a launch is. [ACCESSIBILITY] is the Accessibility screen pushed over Home, for returning users. */
enum class FirstScreen { HOME, WELCOME, ACCESSIBILITY }

/**
 * What the launch can see.
 * [done]: `onboarding_done` is set. [checked]: the one-time check for returning users has run.
 * [legacyDone]: the first release's `onboarding_completed` was true.
 * [touched]: the `settings` store holds any key other than onboarding's own four.
 */
data class LaunchFacts(
    val done: Boolean,
    val checked: Boolean,
    val serviceOn: Boolean,
    val legacyDone: Boolean,
    val touched: Boolean,
)

/** [finish] sets `onboarding_done`, [importLegacy] reads the first release's settings, [markChecked] records that the check ran. */
data class StartDecision(
    val screen: FirstScreen,
    val finish: Boolean,
    val importLegacy: Boolean,
    val markChecked: Boolean,
)

/** The first match wins. */
fun decideStart(f: LaunchFacts): StartDecision = when {
    // Onboarding ended: nothing to decide, nothing to write.
    f.done -> StartDecision(FirstScreen.HOME, finish = false, importLegacy = false, markChecked = false)
    // A grant made by hand means the user is set up.
    f.serviceOn -> StartDecision(FirstScreen.HOME, finish = true, importLegacy = false, markChecked = true)
    // The check ran before and the user is still not done: a new user who left onboarding midway starts again at Welcome.
    f.checked -> StartDecision(FirstScreen.WELCOME, finish = false, importLegacy = false, markChecked = false)
    // A first-release grant points at a service that no longer exists, so that user needs Accessibility again but not Welcome.
    f.legacyDone -> StartDecision(FirstScreen.ACCESSIBILITY, finish = true, importLegacy = true, markChecked = true)
    // Testers of the rebuild already know the app.
    f.touched -> StartDecision(FirstScreen.HOME, finish = true, importLegacy = false, markChecked = true)
    // A fresh install.
    else -> StartDecision(FirstScreen.WELCOME, finish = false, importLegacy = false, markChecked = true)
}
