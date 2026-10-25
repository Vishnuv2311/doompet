package dev.vishnuv.realitycheck.onboarding

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import dev.vishnuv.realitycheck.doomscroll.Animal
import dev.vishnuv.realitycheck.doomscroll.data.DoomScrollSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var store: DataStore<Preferences>
    private lateinit var settings: DoomScrollSettingsRepository
    private lateinit var onboarding: OnboardingRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        store = PreferenceDataStoreFactory.create { tmp.newFile("s.preferences_pb").also { it.delete() } }
        settings = DoomScrollSettingsRepository(store)
        onboarding = OnboardingRepository(store)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    // Waits for the initial settings read so it can't resume after the test has torn down Main
    private fun vm(handle: SavedStateHandle = SavedStateHandle()) =
        OnboardingViewModel(settings, onboarding, InstalledApps { it == "com.instagram.android" }, handle)
            .also { runBlocking { it.loaded.join() } }

    @Test
    fun `starts on welcome and walks forward`() = runTest {
        val vm = vm()
        assertEquals(OnboardingStep.WELCOME, vm.uiState.value.step)
        vm.next().join()
        assertEquals(OnboardingStep.APPS, vm.uiState.value.step)
    }

    @Test
    fun `back on welcome returns false`() = runTest { assertFalse(vm().back()) }

    @Test
    fun `back from apps returns to welcome`() = runTest {
        val vm = vm()
        vm.next().join()
        assertTrue(vm.back())
        assertEquals(OnboardingStep.WELCOME, vm.uiState.value.step)
    }

    @Test
    fun `installed apps are filtered`() = runTest {
        assertEquals(listOf("com.instagram.android"), vm().uiState.value.installedApps)
    }

    @Test
    fun `toggleApp persists to settings`() = runTest {
        val vm = vm()
        vm.toggleApp("com.instagram.android").join()
        assertFalse("com.instagram.android" in settings.settings.first().enabledApps)
    }

    @Test
    fun `apps step blocks continue when installed app unticked`() = runTest {
        val vm = vm()
        vm.next().join()
        vm.toggleApp("com.instagram.android").join()
        assertFalse(vm.uiState.value.canContinue)
    }

    @Test
    fun `pickLimit and pickAnimal persist`() = runTest {
        val vm = vm()
        vm.pickLimit(50).join()
        vm.pickAnimal(Animal.PANDA).join()
        settings.settings.first().let {
            assertEquals(50, it.dailyLimit)
            assertEquals(Animal.PANDA, it.animal)
        }
    }

    @Test
    fun `permissions step continue follows required grants`() = runTest {
        val vm = vm()
        repeat(3) { vm.next().join() }
        assertEquals(OnboardingStep.PERMISSIONS, vm.uiState.value.step)
        assertFalse(vm.uiState.value.canContinue)
        vm.refreshPermissions(OnboardingPermission.entries.associateWith { it.required })
        assertTrue(vm.uiState.value.canContinue)
    }

    @Test
    fun `allowNotifications returns OpenSettings after one denial`() = runTest {
        val vm = vm()
        assertEquals(NotificationAction.Request, vm.allowNotifications())
        vm.onNotificationResult(false)
        assertEquals(NotificationAction.OpenSettings, vm.allowNotifications())
    }

    @Test
    fun `leaving welcome marks onboarding started`() = runTest {
        val vm = vm()
        assertFalse(onboarding.started.first())
        vm.next().join()
        assertTrue(onboarding.started.first())
    }

    // Re-selecting Custom must re-apply the number still shown in the field
    @Test
    fun `pickCustom applies a valid number and rejects an invalid one`() = runTest {
        val vm = vm()
        vm.pickLimit(15).join()
        vm.pickCustom("40")?.join()
        assertEquals(40, settings.settings.first().dailyLimit)
        assertEquals(null, vm.pickCustom("4"))
        assertEquals(40, vm.uiState.value.limit)
    }

    @Test
    fun `finish marks onboarding completed`() = runTest {
        vm().finish().join()
        assertTrue(onboarding.completed.first())
    }

    @Test
    fun `step survives saved state`() = runTest {
        val handle = SavedStateHandle()
        vm(handle).next().join()
        assertEquals(OnboardingStep.APPS, vm(handle).uiState.value.step)
    }
}
