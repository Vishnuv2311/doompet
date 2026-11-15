package dev.vishnuv.realitycheck.pack

import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetCutterTest {
    private val green = 0xFF00FF00.toInt()
    private val red = 0xFFD03020.toInt()

    // A picture of plain background with filled rectangles on it
    private fun picture(w: Int, h: Int, bg: Int = green, vararg boxes: IntArray): Argb {
        val img = Argb(w, h)
        img.px.fill(bg)
        for (b in boxes) for (y in b[1] until b[3]) for (x in b[0] until b[2]) img.px[y * w + x] = red
        return img
    }

    // 3 by 3 cells of 100 px, each with a box. Body boxes sit on a shared baseline; the thrown one is small.
    private fun sheet(offsets: (Int) -> Int = { 0 }, skip: Int? = null): Argb {
        val boxes = (0 until 9).filter { it != skip }.map { i ->
            val x0 = (i % 3) * 100
            val y0 = (i / 3) * 100
            val dx = offsets(i)
            if (i == Cell.THROWN.ordinal) intArrayOf(x0 + 45, y0 + 45, x0 + 55, y0 + 55)
            else intArrayOf(x0 + 30 + dx, y0 + 30, x0 + 70 + dx, y0 + 80)
        }
        return picture(300, 300, green, *boxes.toTypedArray())
    }

    private fun alpha(c: Int) = c ushr 24

    private fun ok(cut: Cut) = (cut as Cut.Ok).frames

    // A 1 px picture shared into the builder threw from the cutter, and the builder then crashed at every open,
    // because what's shared in is kept on disk
    @Test fun `a picture too small to cut is a problem, not a crash`() {
        for (side in 1..2) {
            assertEquals(Cut.Bad(CutProblem.Empty(1, 1)), SheetCutter.fromSheets(listOf(picture(side, side))))
            assertTrue(SheetCutter.fromPictures(listOf(picture(side, side))) is Cut.Bad)
        }
        assertEquals(Cut.Bad(CutProblem.Empty(2, 1)), SheetCutter.fromSheets(listOf(sheet(), picture(1, 1))))
        assertTrue(SheetCutter.fromSheets(listOf(picture(3, 3))) is Cut.Bad)
    }

    @Test fun `a sheet becomes 9 frames with the background gone`() {
        val frames = ok(SheetCutter.fromSheets(listOf(sheet())))
        assertEquals(9, frames.size)
        val first = frames[0]
        assertEquals(0, alpha(first[0, 0]))
        assertEquals(255, alpha(first[first.w / 2, first.h / 2]))
        assertEquals(red, first[first.w / 2, first.h / 2])
    }

    @Test fun `body frames share one size, the thrown thing has its own`() {
        val frames = ok(SheetCutter.fromSheets(listOf(sheet())))
        val bodies = frames.filterIndexed { i, _ -> i != Cell.THROWN.ordinal }
        assertEquals(1, bodies.map { it.w to it.h }.toSet().size)
        assertTrue(frames[Cell.THROWN.ordinal].w < bodies[0].w)
    }

    // A cell drawn off to one side still comes out centred, so frames don't jump when they swap
    @Test fun `a thing drawn off centre is lined up by its bottom centre`() {
        val frames = ok(SheetCutter.fromSheets(listOf(sheet(offsets = { if (it == 1) 15 else 0 }))))
        fun centreX(f: Argb): Float {
            val xs = (0 until f.w).filter { x -> (0 until f.h).any { y -> alpha(f[x, y]) > 0 } }
            return (xs.first() + xs.last()) / 2f
        }
        assertEquals(centreX(frames[0]), centreX(frames[1]), 1f)
    }

    @Test fun `two sheets make 18 frames in order`() {
        assertEquals(18, ok(SheetCutter.fromSheets(listOf(sheet(), sheet()))).size)
    }

    @Test fun `an empty cell is named`() {
        val bad = SheetCutter.fromSheets(listOf(sheet(skip = 4))) as Cut.Bad
        assertEquals(CutProblem.Empty(1, 5), bad.problem)
    }

    @Test fun `a sheet far from square is refused`() {
        val bad = SheetCutter.fromSheets(listOf(picture(600, 200))) as Cut.Bad
        assertEquals(CutProblem.NotSquare(1), bad.problem)
    }

    // What Gemini draws when asked for transparency: a painted checkerboard
    @Test fun `a checkerboard background is refused, not cut`() {
        val img = Argb(300, 300)
        for (y in 0 until 300) for (x in 0 until 300) img.px[y * 300 + x] = if ((x / 10 + y / 10) % 2 == 0) 0xFFFFFFFF.toInt() else 0xFFBBBBBB.toInt()
        val bad = SheetCutter.fromSheets(listOf(img)) as Cut.Bad
        assertEquals(CutProblem.NotPlain(1), bad.problem)
    }

    @Test fun `separate pictures are each one frame`() {
        val pictures = (0 until 9).map { picture(100, 100, green, intArrayOf(30, 30, 70, 80)) }
        assertEquals(9, ok(SheetCutter.fromPictures(pictures)).size)
        val bad = SheetCutter.fromPictures(pictures.take(2) + picture(100, 100)) as Cut.Bad
        assertEquals(CutProblem.Empty(3, null), bad.problem)
    }

    // A picture that already has a see-through background is used as it is
    @Test fun `transparent pictures are kept`() {
        val img = Argb(100, 100)
        for (y in 30 until 80) for (x in 30 until 70) img.px[y * 100 + x] = red
        assertTrue(SheetCutter.keyOut(img) === img)
    }

    @Test fun `a magenta background works the same`() {
        val frames = ok(SheetCutter.fromPictures(listOf(picture(100, 100, 0xFFFF00FF.toInt(), intArrayOf(30, 30, 70, 80)))))
        assertEquals(0, alpha(frames[0][0, 0]))
    }

    @Test fun `green spill is taken off the thing's edges`() {
        val img = picture(100, 100, green, intArrayOf(30, 30, 70, 80))
        // An edge pixel half green
        img.px[30 * 100 + 29] = 0xFF68A010.toInt()
        val keyed = SheetCutter.keyOut(img)!!
        val c = keyed[29, 30]
        if (alpha(c) > 0) assertTrue((c shr 8 and 0xFF) <= maxOf(c shr 16 and 0xFF, c and 0xFF) + 12)
    }

    // A real sheet drawn by an image model (Codex, 6 Nov), saved as JPEG
    @Test fun `a real sheet from an AI cuts into 9 frames`() {
        val read = ImageIO.read(File("src/test/resources/sheets/auto_rickshaw.jpg"))
        val px = IntArray(read.width * read.height)
        read.getRGB(0, 0, read.width, read.height, px, 0, read.width)
        val frames = ok(SheetCutter.fromSheets(listOf(Argb(read.width, read.height, px))))
        assertEquals(9, frames.size)
        frames.forEach { f ->
            assertEquals(0, alpha(f[0, 0]))
            val solid = f.px.count { alpha(it) == 255 }
            assertTrue("each frame is mostly drawn, not empty: $solid", solid > f.px.size / 20)
            // Almost no bright green is left on the thing
            val greenLeft = f.px.count { alpha(it) > 128 && (it shr 8 and 0xFF) > 200 && (it shr 16 and 0xFF) < 80 && (it and 0xFF) < 80 }
            assertTrue("green left: $greenLeft", greenLeft < f.px.size / 200)
        }
    }
}
