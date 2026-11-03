package dev.vishnuv.realitycheck.ui.limits

import dev.vishnuv.realitycheck.blockscreen.Background
import dev.vishnuv.realitycheck.blockscreen.BlockDesign
import dev.vishnuv.realitycheck.blockscreen.BlockScreens
import dev.vishnuv.realitycheck.blockscreen.Owner
import dev.vishnuv.realitycheck.blockscreen.Shown
import dev.vishnuv.realitycheck.data.AppLimit
import dev.vishnuv.realitycheck.data.AppLimitDao
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// The limit sheet's design choices, which LimitsViewModel runs: removing a limit and "Use the pet"
@OptIn(ExperimentalCoroutinesApi::class)
class LimitsViewModelTest {
    private val pkg = "com.instagram.android"
    private val other = "com.google.android.youtube"
    private lateinit var root: File
    private lateinit var store: BlockScreens
    private val limits = FakeLimits()

    @Before fun setUp() {
        root = Files.createTempDirectory("limit-designs").toFile()
        store = BlockScreens(File(root, "block_screens").apply { mkdirs() })
    }

    @After fun tearDown() {
        root.deleteRecursively()
    }

    private fun designs(scope: TestScope) =
        LimitDesigns(store, limits, StandardTestDispatcher(scope.testScheduler))

    private fun design(argb: Int) = BlockDesign(aspect = 0.45f, background = Background.Colour(argb), layers = emptyList())

    @Test fun removeLimitDeletesDesign() = runTest {
        limits.set(AppLimit(pkg, 45))
        store.save(Owner.App(pkg), design(1), null)
        store.save(Owner.Shared, design(2), null)
        store.save(Owner.App(other), design(3), null)

        designs(this).removeLimit(pkg)

        assertTrue(limits.saved.none { it.packageName == pkg })
        assertNull(store.load(Owner.App(pkg)))
        // Only this app's own design goes: the shared one and other apps' stay
        assertNotNull(store.load(Owner.Shared))
        assertNotNull(store.load(Owner.App(other)))
    }

    @Test fun useThePetOnSharedRemovesShared() = runTest {
        store.save(Owner.Shared, design(2), null)
        store.save(Owner.App(other), design(3), null)
        assertEquals(Shown.SHARED, store.shown(pkg))

        designs(this).useThePet(pkg)

        assertNull(store.load(Owner.Shared))
        assertEquals(Shown.PET, store.shown(pkg))
        // An app with its own design keeps it
        assertEquals(Shown.OWN, store.shown(other))
    }

    @Test fun useThePetOnOwnKeepsShared() = runTest {
        store.save(Owner.App(pkg), design(1), null)
        store.save(Owner.Shared, design(2), null)

        // "Use the shared design": the own design goes, the shared one shows
        designs(this).useThePet(pkg)

        assertNull(store.load(Owner.App(pkg)))
        assertEquals(Shown.SHARED, store.shown(pkg))
    }

    @Test fun useThePetOnOwnBringsThePet() = runTest {
        store.save(Owner.App(pkg), design(1), null)

        designs(this).useThePet(pkg)

        assertEquals(Shown.PET, store.shown(pkg))
    }

    private class FakeLimits : AppLimitDao {
        val saved = mutableListOf<AppLimit>()
        override fun all(): Flow<List<AppLimit>> = MutableStateFlow(saved.toList())
        override suspend fun set(limit: AppLimit) {
            saved.removeAll { it.packageName == limit.packageName }
            saved += limit
        }
        override suspend fun remove(packageName: String) {
            saved.removeAll { it.packageName == packageName }
        }
    }
}
