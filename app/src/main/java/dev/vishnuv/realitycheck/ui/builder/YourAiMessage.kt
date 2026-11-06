package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.pack.Cell
import dev.vishnuv.realitycheck.pack.SET_PICTURES
import dev.vishnuv.realitycheck.pack.SceneSize

// How the user asks their AI to hand the pictures back
enum class Delivery { SHEET, ZIP }

// The one message sent to the user's own chat AI. It asks only for pictures, in the order plainScene expects, on one
// flat colour the phone takes out itself, so no AI has to manage transparency or write JSON. English: read by an AI.
object YourAiMessage {
    fun build(words: String, look: YourAiLook, size: SceneSize, delivery: Delivery): String {
        val key = keyFor(words)
        val lines = mutableListOf(
            "Make pictures for a DoomPet scene. DoomPet shows a small sticker on my phone, and something hits it every time I scroll a reel, until it's defeated.",
            "",
            "The thing that gets hit: ${words.trim()}",
        )
        look.words?.let { lines += "Style: $it." }
        lines += ""
        when (delivery) {
            Delivery.SHEET -> {
                val images = if (size.sets == 1) "ONE square image" else "${size.sets} square images, one after the other"
                lines += "Draw $images with your image tool. Split each image into an even grid of 3 rows and 3 columns: 9 equal cells, read left to right, top to bottom, with no lines between them."
            }
            Delivery.ZIP -> {
                lines += "Draw ${size.frames} separate square pictures with your image tool, in this order. Then put all ${size.frames} in one zip file named doompet.zip, named 01.png, 02.png and so on, and give me the download link."
                lines += "Never redraw them with code, and never send descriptions in place of pictures. If you can't put your image tool's pictures in a zip, say so plainly."
            }
        }
        lines += ""
        lines += "Rules for every picture:"
        lines += "- The background is one flat plain ${key.words}, edge to edge. No shadow, ground, scenery, text, numbers or frame."
        lines += "- The thing is exactly the same in every picture: same camera, angle, size and spot, centred, with space around it so it never touches the edge."
        lines += "- Cartoon damage only: no blood or gore. The end looks hurt and sad, never asleep or calm."
        lines += ""
        val noun = if (delivery == Delivery.SHEET) "Cell" else "Picture"
        repeat(size.sets) { s ->
            if (size.sets > 1) lines += if (delivery == Delivery.SHEET) "Image ${s + 1}:" else "Pictures ${s * SET_PICTURES + 1} to ${s * SET_PICTURES + SET_PICTURES}:"
            Cell.entries.forEachIndexed { i, cell ->
                val n = if (delivery == Delivery.SHEET) i + 1 else s * SET_PICTURES + i + 1
                lines += "$noun $n: ${what(cell, second = s == 1, delivery)}"
            }
        }
        return lines.joinToString("\n")
    }

    private fun what(cell: Cell, second: Boolean, delivery: Delivery): String {
        val base = when (cell) {
            Cell.CALM -> "it at its best: whole, clean and fine."
            Cell.HIT_0 -> "the same, just hit: flinching or rocking from the blow."
            Cell.DENTED -> "a little damaged: a few small marks or cracks."
            Cell.HIT_1 -> "like the one before, just hit again."
            Cell.BROKEN -> "badly damaged."
            Cell.HIT_2 -> "like the one before, just hit again."
            Cell.WRECKED -> "nearly finished: wrecked, but still standing."
            Cell.END -> "the end: completely defeated, a sad heap, still clearly the same thing."
            Cell.THROWN -> "only the thing that is thrown at it, alone and centred, not the thing that gets hit."
        }
        if (!second) return base
        val first = if (delivery == Delivery.SHEET) "image 1" else "the first 9"
        return when (cell) {
            Cell.HIT_0, Cell.HIT_1, Cell.HIT_2 -> "$base Hit harder than in $first."
            Cell.THROWN -> "$base Turned a quarter turn."
            else -> "$base Moved a tiny bit from $first, like breathing or twitching."
        }
    }

    // The background to ask for: green, unless green may be in the picture
    enum class Key(val words: String) { GREEN("bright green (#00FF00)"), MAGENTA("bright magenta (#FF00FF)") }

    fun keyFor(words: String): Key {
        val w = words.lowercase()
        return if (GREENISH.any { it in w }) Key.MAGENTA else Key.GREEN
    }

    private val GREENISH = listOf(
        "green", "frog", "leaf", "leaves", "grass", "plant", "tree", "cactus", "lime", "turtle", "tortoise", "lizard",
        "dinosaur", "alien", "broccoli", "peas", "cucumber", "parrot", "snake", "hulk",
    )
}
