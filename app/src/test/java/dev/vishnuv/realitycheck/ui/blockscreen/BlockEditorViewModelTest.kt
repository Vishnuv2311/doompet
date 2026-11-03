package dev.vishnuv.realitycheck.ui.blockscreen

import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import dev.vishnuv.realitycheck.blockscreen.Align
import dev.vishnuv.realitycheck.blockscreen.Background
import dev.vishnuv.realitycheck.blockscreen.BlockDesign
import dev.vishnuv.realitycheck.blockscreen.BlockScreens
import dev.vishnuv.realitycheck.blockscreen.DesignFont
import dev.vishnuv.realitycheck.blockscreen.Owner
import dev.vishnuv.realitycheck.blockscreen.PALETTE
import dev.vishnuv.realitycheck.blockscreen.Pill
import dev.vishnuv.realitycheck.blockscreen.TextLayer
import dev.vishnuv.realitycheck.data.AppLimit
import dev.vishnuv.realitycheck.data.AppLimitDao
import java.io.File
import java.nio.file.Files
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BlockEditorViewModelTest {
    private val pkg = "com.instagram.android"
    private val dispatcher = StandardTestDispatcher()
    private lateinit var root: File
    private lateinit var store: BlockScreens
    private val limits = FakeLimits()

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        root = Files.createTempDirectory("block-editor").toFile()
        store = BlockScreens(File(root, "block_screens").apply { mkdirs() })
    }

    @After fun tearDown() {
        Dispatchers.resetMain()
        root.deleteRecursively()
    }

    private fun model(handle: SavedStateHandle = SavedStateHandle(), random: Random = Random(7)) =
        BlockEditorViewModel(handle, store, limits, FakeIo(File(root, "cache")), dispatcher, random)

    private fun TestScope.opened(
        handle: SavedStateHandle = SavedStateHandle(),
        limitToSave: Int? = null,
        shared: Boolean = false,
    ): BlockEditorViewModel {
        val vm = model(handle)
        vm.open(pkg, limitToSave, shared, aspect = 0.45f)
        advanceUntilIdle()
        return vm
    }

    private fun BlockEditorViewModel.type(text: String, cx: Float = 0.5f, cy: Float = 0.5f): String {
        addText(cx, cy)
        val id = state.value.editingId!!
        commitText(id, text, DesignFont.IMPACT, 0xFFFFEA00.toInt(), Pill.SOLID, Align.START)
        return id
    }

    private fun design(vararg texts: String) = BlockDesign(
        aspect = 0.45f,
        background = Background.Colour(PALETTE[2]),
        layers = texts.mapIndexed { i, t -> TextLayer("l$i", t, -1, DesignFont.BOLD, Pill.NONE, Align.CENTER, 0.5f, 0.2f + i * 0.1f, 1f, 0f) },
    )

    @Test fun newDraftIsRandomPaletteColour() = runTest(dispatcher) {
        val vm = opened()
        val d = vm.state.value.design!!
        assertTrue(d.layers.isEmpty())
        val bg = d.background as Background.Colour
        assertTrue(bg.argb in PALETTE)
        assertEquals(0.45f, d.aspect)
        assertFalse(vm.state.value.canUndo)
        assertFalse(vm.state.value.shared)
        assertEquals("Instagram", vm.state.value.app)
    }

    @Test fun addCommitAndUndo() = runTest(dispatcher) {
        val vm = opened()
        vm.addText(0.3f, 0.6f)
        val editing = vm.state.value.editing!!
        assertEquals(vm.state.value.editingId, editing.id)
        // Not on the canvas until Done
        assertTrue(vm.state.value.design!!.layers.isEmpty())
        vm.commitText(editing.id, "Put it down.", DesignFont.IMPACT, 0xFFFFEA00.toInt(), Pill.SOLID, Align.START)
        val layer = vm.state.value.design!!.layers.single()
        assertEquals("Put it down.", layer.text)
        assertEquals(DesignFont.IMPACT, layer.font)
        assertEquals(Pill.SOLID, layer.pill)
        assertEquals(Align.START, layer.align)
        assertEquals(0.3f, layer.cx)
        assertEquals(0.6f, layer.cy)
        assertNull(vm.state.value.editingId)
        assertTrue(vm.state.value.canUndo)

        // A move is one undo step, however many events it had
        vm.transform(layer.id, 0.4f, 0.6f, 1.2f, 10f)
        vm.transform(layer.id, 0.45f, 0.65f, 1.5f, 20f)
        vm.endGesture()
        assertEquals(0.45f, vm.state.value.design!!.layers.single().cx)
        vm.undo()
        assertEquals(0.3f, vm.state.value.design!!.layers.single().cx)
        vm.undo()
        assertTrue(vm.state.value.design!!.layers.isEmpty())
        assertFalse(vm.state.value.canUndo)
    }

    @Test fun newTextTakesTheLastOnesLook() = runTest(dispatcher) {
        val vm = opened()
        vm.type("One")
        vm.addText(0.5f, 0.5f)
        val next = vm.state.value.editing!!
        assertEquals(DesignFont.IMPACT, next.font)
        assertEquals(Pill.SOLID, next.pill)
        assertEquals(0xFFFFEA00.toInt(), next.argb)
        assertEquals(Align.CENTER, next.align)
    }

    @Test fun emptyTextDeletesLayer() = runTest(dispatcher) {
        val vm = opened()
        // A new text left empty adds nothing and no undo step
        vm.addText(0.5f, 0.5f)
        vm.commitText(vm.state.value.editingId!!, "   ", DesignFont.BOLD, -1, Pill.NONE, Align.CENTER)
        assertTrue(vm.state.value.design!!.layers.isEmpty())
        assertFalse(vm.state.value.canUndo)

        val id = vm.type("Hello")
        vm.edit(id)
        assertEquals(id, vm.state.value.editingId)
        vm.commitText(id, "", DesignFont.BOLD, -1, Pill.NONE, Align.CENTER)
        assertTrue(vm.state.value.design!!.layers.isEmpty())
        vm.undo()
        assertEquals("Hello", vm.state.value.design!!.layers.single().text)
    }

    @Test fun deleteThenUndoRestores() = runTest(dispatcher) {
        val vm = opened()
        val id = vm.type("Bin me", cx = 0.5f, cy = 0.3f)
        vm.select(id)
        // Dragged to the bin: undo brings it back where the drag began
        vm.transform(id, 0.5f, 0.9f, 1f, 0f)
        vm.delete(id)
        assertTrue(vm.state.value.design!!.layers.isEmpty())
        assertNull(vm.state.value.selectedId)
        vm.undo()
        val back = vm.state.value.design!!.layers.single()
        assertEquals(id, back.id)
        assertEquals(0.3f, back.cy)
    }

    @Test fun dirtyOnlyAfterChange() = runTest(dispatcher) {
        val vm = opened()
        assertFalse(vm.dirty)
        vm.select(null)
        vm.addText(0.5f, 0.5f)
        assertFalse(vm.dirty)
        vm.commitText(vm.state.value.editingId!!, "", DesignFont.BOLD, -1, Pill.NONE, Align.CENTER)
        assertFalse(vm.dirty)
        // The switch alone is a change
        vm.setShared(true)
        assertTrue(vm.dirty)
        vm.setShared(false)
        assertFalse(vm.dirty)
        vm.type("Hi")
        assertTrue(vm.dirty)
        vm.undo()
        assertFalse(vm.dirty)
        vm.setColour(PALETTE[16])
        assertTrue(vm.dirty)
    }

    @Test fun saveWritesOwnAndLimit() = runTest(dispatcher) {
        val vm = opened(limitToSave = 30)
        vm.type("Mine")
        var done = false
        vm.save { done = true }
        assertTrue(vm.state.value.saving)
        advanceUntilIdle()
        assertTrue(done)
        assertEquals(listOf(AppLimit(pkg, 30)), limits.saved)
        assertEquals("Mine", store.load(Owner.App(pkg))!!.design.layers.single().text)
        assertNull(store.load(Owner.Shared))
    }

    @Test fun saveWithoutLimitLeavesItAlone() = runTest(dispatcher) {
        val vm = opened(limitToSave = null)
        vm.type("Mine")
        vm.save {}
        advanceUntilIdle()
        assertTrue(limits.saved.isEmpty())
        assertNotNull(store.load(Owner.App(pkg)))
    }

    @Test fun saveSharedClearsOwn() = runTest(dispatcher) {
        store.save(Owner.App(pkg), design("Own"), null)
        val vm = opened()
        assertEquals("Own", vm.state.value.design!!.layers.single().text)
        vm.setShared(true)
        vm.save {}
        advanceUntilIdle()
        assertNull(store.load(Owner.App(pkg)))
        assertEquals("Own", store.load(Owner.Shared)!!.design.layers.single().text)
    }

    @Test fun makeOneStartsFromTheShared() = runTest(dispatcher) {
        store.save(Owner.Shared, design("Shared"), null)
        val vm = opened(shared = false)
        assertEquals("Shared", vm.state.value.design!!.layers.single().text)
        assertFalse(vm.state.value.shared)
        assertFalse(vm.dirty)
        vm.save {}
        advanceUntilIdle()
        assertEquals("Shared", store.load(Owner.App(pkg))!!.design.layers.single().text)
        assertNotNull(store.load(Owner.Shared))
    }

    @Test fun duplicateIdsAreMadeUnique() = runTest(dispatcher) {
        val twice = design("A", "B").let { d -> d.copy(layers = d.layers.map { it.copy(id = "same") }) }
        store.save(Owner.App(pkg), twice, null)
        val vm = opened()
        val ids = vm.state.value.design!!.layers.map { it.id }
        assertEquals(2, ids.toSet().size)
        assertEquals(listOf("A", "B"), vm.state.value.design!!.layers.map { it.text })
    }

    @Test fun draftSurvivesRecreation() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val first = opened(handle)
        first.type("Kept")
        first.setShared(true)
        val layers = first.state.value.design!!.layers

        // The process died: a new model on the same saved state, before the screen asks again
        val again = model(handle)
        assertEquals(layers, again.state.value.design!!.layers)
        again.open(pkg, null, false, aspect = 0.45f)
        advanceUntilIdle()
        assertEquals(layers, again.state.value.design!!.layers)
        assertTrue(again.state.value.shared)
        assertTrue(again.dirty)
    }

    @Test fun finishForgetsTheDraft() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val vm = opened(handle)
        vm.type("Gone")
        vm.finish()
        vm.open(pkg, null, false, aspect = 0.45f)
        advanceUntilIdle()
        assertTrue(vm.state.value.design!!.layers.isEmpty())
        assertFalse(vm.dirty)
    }

    @Test fun freshOpenIgnoresOldDraftFiles() = runTest(dispatcher) {
        // An abandoned draft's files, with nothing in saved state
        val dir = File(root, "cache/block_draft/$pkg").apply { mkdirs() }
        File(dir, "photo.jpg").writeText("old")
        File(dir, "photo-3.jpg").writeText("old")
        val vm = opened()
        assertTrue(vm.state.value.design!!.layers.isEmpty())
        assertFalse(vm.dirty)
        assertFalse(File(dir, "photo.jpg").exists())
        assertFalse(File(dir, "photo-3.jpg").exists())
    }

    private class FakeLimits : AppLimitDao {
        val saved = mutableListOf<AppLimit>()
        override fun all(): Flow<List<AppLimit>> = MutableStateFlow(saved.toList())
        override suspend fun set(limit: AppLimit) { saved += limit }
        override suspend fun remove(packageName: String) { saved.removeAll { it.packageName == packageName } }
    }

    private class FakeIo(private val cache: File) : EditorIo {
        override fun draftDir(packageName: String) = File(cache, "block_draft/$packageName")
        override fun importPhoto(uri: Uri, out: File) = error("Not used")
        override fun decode(file: File): ImageBitmap? = null
        override fun appLabel(packageName: String) = "Instagram"
    }
}
