package dev.vishnuv.realitycheck.ui.onboarding.guide

import android.os.Build
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.ui.theme.DoomPetTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// The steps for the phone the test runs on, each that opens a page with its Open button, in the real resources
@RunWith(AndroidJUnit4::class)
class KeepRunningScreenTest {
    @get:Rule val rule = createComposeRule()
    private val res = InstrumentationRegistry.getInstrumentation().targetContext.resources

    @Test fun showsThisPhonesStepsWithAButtonForEachPage() {
        rule.setContent { DoomPetTheme { KeepRunningScreen(onBack = {}) } }
        val steps = keepRunningSteps(brandOf(Build.MANUFACTURER))
        rule.onNodeWithText(res.getString(R.string.keep_title)).assertExists()
        steps.forEach { rule.onNodeWithText(res.getString(it.title)).assertExists() }
        rule.onAllNodesWithContentDescription(res.getString(R.string.keep_open)).assertCountEquals(steps.count { it.target != KeepTarget.NONE })
    }
}
