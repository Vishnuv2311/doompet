package dev.vishnuv.realitycheck.ui.builder

import dev.vishnuv.realitycheck.cloud.YOUR_AI_DEFAULT_FRAMES
import dev.vishnuv.realitycheck.cloud.YOUR_AI_FRAME_STOPS
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.asSource
import dev.vishnuv.realitycheck.pack.SceneText

// Your AI as five steps. Pure, so the order in which they open is tested on the JVM.
enum class StepMark { DONE, NOW, LATER }

data class YourAiStep(val number: Int, val title: String, val summary: String?, val mark: StepMark)

// Changing the words, style or count changes the prompt, so a copy made before no longer matches
fun YourAiState.describe(description: String? = null, style: KitStyle? = null, frames: Int? = null): YourAiState {
    val changed = (description != null && description != this.description) ||
        (style != null && style != this.style) ||
        (frames != null && frames != this.frames)
    if (!changed) return this
    return copy(
        description = description ?: this.description,
        style = style ?: this.style,
        frames = frames ?: this.frames,
        copied = false,
    )
}

// The Make screen hands over what the user already typed. Pictures and pasted text stay. The words are the user's
// own now, so a listing's credit goes.
fun YourAiState.prefilled(description: String, style: KitStyle, frames: Int?): YourAiState =
    describe(description, style, frames?.takeIf { it in YOUR_AI_FRAME_STOPS } ?: YOUR_AI_DEFAULT_FRAMES).copy(source = null, listingIdea = null)

// Make it mine with Your AI: the listing's idea, style and nearest frame count, all editable (it is the user's own
// chat), and who to credit. The same listing again (back from another screen) keeps what the user changed.
fun YourAiState.filledFrom(listing: Listing): YourAiState {
    if (source?.listingId == listing.id) return this
    val frames = nearestStop(YOUR_AI_FRAME_STOPS, listing.frames) ?: YOUR_AI_DEFAULT_FRAMES
    return describe(listing.idea, listing.style, frames).copy(source = listing.asSource(), listingIdea = listing.idea)
}

// A Make that isn't from a listing: the listing's credit goes, and so does its idea if the user left it as it was.
// Pictures and pasted text stay.
fun YourAiState.leftListing(): YourAiState {
    if (source == null) return this
    val words = if (description == listingIdea) "" else description
    return describe(description = words).copy(source = null, listingIdea = null)
}

fun yourAiSteps(s: YourAiState): List<YourAiStep> {
    val described = s.description.isNotBlank()
    val read = s.text as? SceneText.Ok
    val wanted = read?.scene?.frames?.size
    val done = listOf(described, s.copied, read != null, wanted != null && s.images.size == wanted, false)
    val summaries = listOf(
        "“${s.description.trim()}” · ${s.style.label} · ${s.frames} frames",
        "Copied. Paste it into ChatGPT, Gemini or any AI that draws.",
        read?.let { "Read it: ${it.scene.frames.size} frames, ${it.scene.stages.size} stages." },
        wanted?.let { pictureCount(s.images.size, it).first },
        null,
    )
    val titles = listOf(
        "Describe it",
        "Copy the prompt, open your AI",
        "Paste what it wrote",
        "Add its pictures",
        "Check the order",
    )
    val now = done.indexOf(false)
    return titles.indices.map { i ->
        val mark = when {
            done[i] -> StepMark.DONE
            i == now -> StepMark.NOW
            else -> StepMark.LATER
        }
        YourAiStep(i + 1, titles[i], summaries[i].takeIf { mark == StepMark.DONE }, mark)
    }
}

// "14 of 20 pictures" and what's left to do about it
fun pictureCount(have: Int, wanted: Int?): Pair<String, String?> = when {
    wanted == null -> "$have ${if (have == 1) "picture" else "pictures"}" to null
    have < wanted -> "$have of $wanted pictures" to "${wanted - have} to go"
    have == wanted -> "$have of $wanted pictures" to "All there"
    else -> "$have of $wanted pictures" to "${have - wanted} too many. Tap one, then Remove."
}
