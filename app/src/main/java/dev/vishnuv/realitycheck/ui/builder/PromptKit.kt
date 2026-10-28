package dev.vishnuv.realitycheck.ui.builder

// "Your AI": one prompt the user sends to their own ChatGPT or Gemini together with their photo. The AI
// makes one image per reply and waits for "next", so the user pastes once. The prompt never asks for
// coordinates or config: the builder sets those itself.
// takesText: the app types in the prompt shared with the photo; otherwise the user pastes it
enum class KitAi(val label: String, val packageName: String, val takesText: Boolean, val sendBack: String) {
    CHATGPT(
        "ChatGPT",
        "com.openai.chatgpt",
        true,
        "Send each image back with Share, then DoomPet, or save them all and tap Add saved images.",
    ),
    // Gemini's Share makes a public link, not a file, so its images come back through the gallery
    GEMINI(
        "Gemini",
        "com.google.android.apps.bard",
        false,
        "Paste the prompt first (DoomPet copied it). Download each image (the arrow on it), then tap Add saved images and pick them all.",
    ),
}

enum class KitStyle(val label: String, val words: String) {
    CARTOON("Cartoon", "Bold flat cartoon sticker"),
    CLAY("3D clay", "Cute 3D clay figure"),
    PIXEL("Pixel art", "Chunky pixel art"),
    PHOTO("Like the photo", "Realistic, close to the photo"),
}

data class KitInput(
    val ai: KitAi = KitAi.CHATGPT,
    // What's in the photo, in the user's words: "my red car", "my cat Milo"
    val subject: String = "",
    // What gets thrown at it: "stones", "water balloons"
    val thrown: String = "",
    val style: KitStyle = KitStyle.CARTOON,
    // 0..3 images between Start and Final
    val middles: Int = 2,
    // Ask for a blink frame for every stage that moves (not Final)
    val blinks: Boolean = false,
    val life: LifeChoice = LifeChoice.OBJECT,
    // The thrown thing flies nose first, so it must be drawn pointing up (ArtDirection.UP)
    val alongPath: Boolean = false,
) {
    val ready: Boolean get() = subject.isNotBlank() && thrown.isNotBlank()
}

object PromptKit {
    private val MIDDLE_SLOTS = listOf(Slot.MIDDLE_1, Slot.MIDDLE_2, Slot.MIDDLE_3)

    // How hurt each in-between image is, for 1, 2 or 3 of them
    private val DAMAGE = listOf(
        listOf("about half wrecked"),
        listOf("hit a few times, a little damaged", "badly damaged, barely holding up"),
        listOf("hit a few times, a little damaged", "clearly damaged", "badly damaged, barely holding up"),
    )

    // The slots the AI fills, in the order it makes them
    fun slots(input: KitInput): List<Slot> {
        val blinks = input.blinks && input.life != LifeChoice.STILL
        val stages = listOf(Slot.START) + MIDDLE_SLOTS.take(input.middles.coerceIn(0, 3))
        return stages.flatMap { stage -> listOfNotNull(stage, Slot.altOf(stage)?.takeIf { blinks }) } +
            listOf(Slot.END, Slot.PROJECTILE, Slot.MARK)
    }

    fun prompt(input: KitInput): String {
        val subject = input.subject.trim()
        val thrown = input.thrown.trim()
        val middles = input.middles.coerceIn(0, 3)
        val blinkChange = if (input.life == LifeChoice.CREATURE) "with its eyes closed"
        else "with one small detail changed, like a light switched on or a flag flipped"
        val lines = slots(input).mapIndexed { i, slot ->
            val what = when (slot) {
                Slot.START -> "Start: $subject, untouched, whole and centered, filling about 80% of the image."
                Slot.END -> "Final: $subject at the end, defeated by $thrown: completely wrecked if it's a thing, " +
                    "knocked out flat with X eyes if it's a creature."
                Slot.PROJECTILE -> "Thrown: a single one of the $thrown on its own, centered, filling most of the image" +
                    if (input.alongPath) ", pointing straight up." else "."
                Slot.MARK -> "Mark: the small mark one of the $thrown leaves where it hits (a crack, dent, splat or " +
                    "bruise), on its own, centered."
                else -> slot.parent?.let { stage -> "${name(stage)}, blink: exactly the previous image, $blinkChange." }
                    ?: "${name(slot)}: $subject ${DAMAGE[middles - 1][MIDDLE_SLOTS.indexOf(slot)]} by $thrown."
            }
            "${i + 1}. $what"
        }
        return listOf(
            "Make the images for a DoomPet scene from my photo. DoomPet shows a small sticker of $subject on my " +
                "phone. Every time I scroll a reel, $thrown get thrown at it, and it gets more damaged until it's defeated.",
            "",
            "Rules for every image:",
            "- ${input.style.words} style, based on my photo, so it's clearly my ${subject.removePrefix("my ")}.",
            "- One image per reply. Never put several pictures in one image.",
            "- Transparent background (PNG). Nothing else in the picture: no ground, shadow, text or frame.",
            "- Square. Every Start, in-between, blink and Final image uses exactly the same camera, angle, size and " +
                "position as image 1, so they line up when swapped.",
            "- Damage fits what it is: a thing gets dents, cracks and scuffs; a creature gets bruises, bandages and a " +
                "tired look. Cartoonish, no blood or gore.",
            "- Start each reply with the image's number and name.",
            "",
            "The images, in order. Make image 1 now. After each image, wait until I say \"next\".",
        ).plus(lines).joinToString("\n")
    }

    // How the builder and the prompt call a slot
    fun name(slot: Slot) = when (slot) {
        Slot.START -> "Start"
        Slot.START_ALT -> "Start, blink"
        Slot.MIDDLE_1 -> "In between 1"
        Slot.MIDDLE_1_ALT -> "In between 1, blink"
        Slot.MIDDLE_2 -> "In between 2"
        Slot.MIDDLE_2_ALT -> "In between 2, blink"
        Slot.MIDDLE_3 -> "In between 3"
        Slot.MIDDLE_3_ALT -> "In between 3, blink"
        Slot.END -> "Final"
        Slot.PROJECTILE -> "Thrown"
        Slot.MARK -> "Mark"
    }
}
