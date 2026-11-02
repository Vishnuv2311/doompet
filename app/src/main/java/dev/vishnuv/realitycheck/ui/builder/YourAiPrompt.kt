package dev.vishnuv.realitycheck.ui.builder

enum class KitStyle(val label: String, val words: String) {
    CARTOON("Cartoon", "Bold flat cartoon sticker"),
    CLAY("3D clay", "Cute 3D clay figure"),
    PIXEL("Pixel art", "Chunky pixel art"),
    PHOTO("Like the photo", "Realistic, close to the photo"),
}

// "Your AI": one prompt the user sends to their own chat AI. It's built on the format's reference
// (assets/scene-format.md, a copy of docs/scene-format/README.md), so a scene it writes is a scene the app can read.
object YourAiPrompt {
    fun prompt(reference: String, description: String, style: KitStyle, frames: Int): String = listOf(
        "Make a DoomPet scene. DoomPet shows a small sticker on my phone. Every time I scroll a reel, something hits it, and it gets more damaged until it's defeated at my daily limit.",
        "",
        "The scene: ${description.trim()}",
        "Style: ${style.words}.",
        "Use $frames frames in all.",
        "",
        "First reply: only the scene.json, in one code block, following the reference below.",
        "After that, make the pictures in the order of its frames list. One image per reply, and start each reply with the frame's number. Wait until I say \"next\" before the next one.",
        "",
        "Rules for every picture:",
        "- Square, with a transparent background (PNG). Nothing else in the picture: no ground, shadow, text or frame.",
        "- One picture in one image, never several.",
        "- Frames of the victim use exactly the same camera, angle, size and position, so they line up when swapped.",
        "",
        "The reference for scene.json:",
        "",
        reference,
    ).joinToString("\n")
}
