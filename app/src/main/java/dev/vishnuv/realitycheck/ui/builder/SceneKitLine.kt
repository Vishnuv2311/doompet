package dev.vishnuv.realitycheck.ui.builder

// The Scene Kit: one plugin for Claude Code or Codex that makes a whole scene on a computer. The phone hands over
// one line that installs it and asks for the scene, so nobody follows steps in a terminal. Pure, so it's tested on
// the JVM.

// Where the kit is published. Not public yet: this screen can't ship until it is.
const val SCENE_KIT_REPO = "Vishnuv2311/doompet-scene-kit"

// The most of the user's words the line carries
const val MAX_KIT_WORDS = 300

enum class KitTool(val label: String, val command: String) {
    CLAUDE("Claude Code", "claude"),
    CODEX("Codex", "codex"),
}

// A computer makes richer scenes than a chat AI, so the kit gets more frames than Your AI's own sizes
fun kitFrames(size: dev.vishnuv.realitycheck.pack.SceneSize): Int = if (size == dev.vishnuv.realitycheck.pack.SceneSize.MORE) 30 else 20

// The request, as the user's words in a double-quoted shell argument. Only letters (any script), digits, spaces and
// , . ' - are kept: every shell's quoting differs (PowerShell also ends a string at curly quotes, cmd expands %), so
// nothing else may reach the line. The words can come from someone else's listing; they show on the screen, and
// are capped, before the user sends the line anywhere.
fun kitAsk(words: String, look: YourAiLook, frames: Int): String {
    val clean = words
        .replace(Regex("[^\\p{L}\\p{M}\\p{N}\\s,.'-]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(MAX_KIT_WORDS)
        .trim()
        .trimEnd('.', ' ')
    val idea = if (enoughWords(clean)) "make a DoomPet scene: $clean" else "make a DoomPet scene"
    // None leaves the look to the kit
    val style = if (look == YourAiLook.NONE) "" else " ${look.label} look,"
    return "$idea.$style $frames frames"
}

// short: for someone who has the kit already, only the request
fun kitLine(tool: KitTool, ask: String, short: Boolean): String {
    val t = tool.command
    if (short) return "$t \"$ask\""
    val install = when (tool) {
        KitTool.CLAUDE -> "claude plugin install"
        KitTool.CODEX -> "codex plugin add"
    }
    return "$t plugin marketplace add $SCENE_KIT_REPO && $install doompet@doompet-scene-kit && $t \"$ask\""
}

// What the share sheet sends to the user's own email, chat or drive
fun kitMessage(tool: KitTool, line: String): String =
    "Make a DoomPet scene\n\nPaste this line into a terminal on your computer:\n\n$line\n\n" +
        "It needs ${tool.label} and Python. When it finishes, put the .doompet file on your phone, then open DoomPet: Scenes, Import a scene."
