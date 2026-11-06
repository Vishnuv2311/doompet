package dev.vishnuv.realitycheck.ui.builder

// The art styles Our AI and the market know. The server checks and prices these (functions/src/prompts.ts), so a new
// one needs a server deploy, and older builds drop a listing with a style they don't know. Your AI has its own,
// longer list (YourAiLook).
enum class KitStyle(val label: String, val words: String) {
    CARTOON("Cartoon", "Bold flat cartoon sticker"),
    CLAY("3D clay", "Cute 3D clay figure"),
    PIXEL("Pixel art", "Chunky pixel art"),
    PHOTO("Like the photo", "Realistic, close to the photo"),
}
