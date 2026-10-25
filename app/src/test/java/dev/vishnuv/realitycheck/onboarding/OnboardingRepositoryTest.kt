package dev.vishnuv.realitycheck.onboarding

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OnboardingRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun repo() = OnboardingRepository(PreferenceDataStoreFactory.create { tmp.newFile("o.preferences_pb").also { it.delete() } })

    @Test
    fun `completed defaults to false`() = runTest { assertFalse(repo().completed.first()) }

    @Test
    fun `markCompleted persists`() = runTest {
        val r = repo()
        r.markCompleted()
        assertTrue(r.completed.first())
    }

    @Test
    fun `markStarted persists`() = runTest {
        val r = repo()
        assertFalse(r.started.first())
        r.markStarted()
        assertTrue(r.started.first())
    }

    @Test
    fun `new user sees onboarding`() = assertTrue(shouldShowOnboarding(false, false, false, false))

    @Test
    fun `existing user with core permissions skips`() = assertFalse(shouldShowOnboarding(false, false, true, true))

    @Test
    fun `only one core permission still shows`() = assertTrue(shouldShowOnboarding(false, false, true, false))

    @Test
    fun `completed never shows`() = assertFalse(shouldShowOnboarding(true, true, false, false))

    // Granting Usage + Overlay inside onboarding must not make a half-finished user look like an upgrader
    @Test
    fun `started user with core permissions still sees onboarding`() = assertTrue(shouldShowOnboarding(false, true, true, true))
}
