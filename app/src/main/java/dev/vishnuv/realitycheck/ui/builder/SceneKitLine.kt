package dev.vishnuv.realitycheck.ui.builder

// The Scene Kit: one plugin for Claude Code or Codex that makes a whole scene on a computer. The phone hands over
// one line that installs it and asks for the scene, so nobody follows steps in a terminal. Pure, so it's tested on
// the JVM.

// Where the kit is published. Not public yet: this screen can't ship until it is.
const val SCENE_KIT_REPO = "Vishnuv2311/doompet-scene-kit"

enum class KitTool(val label: String, val command: String) {
    CLAUDE("Claude Code", "claude"),
    CODEX("Codex", "codex"),
}

// The style as the kit's skill reads it; "Like the photo" has no photo on a computer
private fun kitLook(style: KitStyle): String = when (style) {
    KitStyle.CARTOON -> "Cartoon"
    KitStyle.CLAY -> "3D clay"
    KitStyle.PIXEL -> "Pixel art"
    KitStyle.PHOTO -> "Realistic"
}

// The request, as the user's words in a double-quoted shell argument: anything a shell would act on there goes
// (quotes, backticks, $, backslashes, and ! for history in bash and zsh), and line breaks become spaces
fun kitAsk(words: String, style: KitStyle, frames: Int): String {
    val clean = words
        .replace(Regex("[\"`$\\\\!]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
        .trimEnd('.', ' ')
    val idea = if (clean.isEmpty()) "make a DoomPet scene" else "make a DoomPet scene: $clean"
    return "$idea. ${kitLook(style)} look, $frames frames"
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
