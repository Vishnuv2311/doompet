package dev.vishnuv.realitycheck.ui.builder

import androidx.compose.ui.graphics.ImageBitmap
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.market.Listing
import dev.vishnuv.realitycheck.market.RemixSource
import dev.vishnuv.realitycheck.market.asSource
import dev.vishnuv.realitycheck.pack.CutProblem
import dev.vishnuv.realitycheck.pack.SET_PICTURES
import dev.vishnuv.realitycheck.pack.SceneSize
import dev.vishnuv.realitycheck.util.str
import java.io.File

// Your AI in three pages: say what gets hit and send it to your AI; add what it made; check the frames and save
enum class YourAiPage { DESCRIBE, ADD, CHECK }

// One cut frame, in play order. id stays with the picture when the user swaps two.
data class DraftFrame(val id: Int, val thumb: ImageBitmap?)

data class YourAiState(
    val description: String = "",
    val look: YourAiLook = YourAiLook.NONE,
    val size: SceneSize = SceneSize.NORMAL,
    val delivery: Delivery = Delivery.SHEET,
    val page: YourAiPage = YourAiPage.DESCRIBE,
    // What the user added (pictures, or the pictures out of a zip), in the order they came
    val images: List<File> = emptyList(),
    val thumbs: Map<File, ImageBitmap> = emptyMap(),
    // A scene plan that came in a zip
    val plan: String? = null,
    val cutting: Boolean = false,
    // Why what was added can't be made into a scene
    val problem: AddProblem? = null,
    val frames: List<DraftFrame> = emptyList(),
    // The frames follow the zip's plan, not DoomPet's own
    val custom: Boolean = false,
    // The frame tapped first, waiting for a second tap to swap with
    val selected: Int? = null,
    val saving: Boolean = false,
    // Nothing added would open (Add page), or the scene won't play or save (Check page)
    val error: ProblemCopy? = null,
    // The market listing this copy started from, credited on its scene page
    val source: RemixSource? = null,
    // The idea as the listing gave it, to tell whether the user changed it
    val listingIdea: String? = null,
) {
    val canSend: Boolean get() = enoughWords(description)
    val canSave: Boolean get() = !saving && !cutting && frames.isNotEmpty()
}

fun YourAiState.describe(
    description: String? = null,
    look: YourAiLook? = null,
    size: SceneSize? = null,
    delivery: Delivery? = null,
): YourAiState = copy(
    description = description ?: this.description,
    look = look ?: this.look,
    size = size ?: this.size,
    delivery = delivery ?: this.delivery,
)

// The Make screen hands over what the user already typed. Added pictures stay. The words are the user's own now, so a
// listing's credit goes.
fun YourAiState.prefilled(description: String, style: KitStyle): YourAiState =
    describe(description, style.look()).copy(source = null, listingIdea = null)

// Make it mine with Your AI: the listing's idea and style, editable (it is the user's own chat), and who to credit.
// The same listing again (back from another screen) keeps what the user changed.
fun YourAiState.filledFrom(listing: Listing): YourAiState {
    if (source?.listingId == listing.id) return this
    return describe(listing.idea, listing.style.look()).copy(source = listing.asSource(), listingIdea = listing.idea)
}

// A Make that isn't from a listing: the listing's credit goes, and so does its idea if the user left it as it was
fun YourAiState.leftListing(): YourAiState {
    if (source == null) return this
    val words = if (description == listingIdea) "" else description
    return describe(description = words).copy(source = null, listingIdea = null)
}

// One page back; the first page stays
fun YourAiState.back(): YourAiState = when (page) {
    // A Check page problem (won't play, won't save) isn't the Add page's
    YourAiPage.CHECK -> copy(page = YourAiPage.ADD, selected = null, error = null)
    YourAiPage.ADD -> copy(page = YourAiPage.DESCRIBE)
    YourAiPage.DESCRIBE -> this
}

// First tap selects, a tap on another swaps the two, a tap on the same one lets go
fun YourAiState.tapFrame(id: Int): YourAiState {
    val first = selected ?: return copy(selected = id)
    if (first == id) return copy(selected = null)
    val a = frames.indexOfFirst { it.id == first }
    val b = frames.indexOfFirst { it.id == id }
    if (a < 0 || b < 0) return copy(selected = null)
    return copy(selected = null, frames = frames.toMutableList().apply { this[a] = frames[b]; this[b] = frames[a] })
}

// How what the user added will be read. DoomPet works it out: the user never says which kind they added.
sealed interface Added {
    data object Nothing : Added
    // 1 or 2 pictures of 9 frames each
    data class Sets(val pictures: Int) : Added
    // 9 or 18 pictures of one frame each
    data class Singles(val pictures: Int) : Added
    // As many pictures as the zip's plan has frames
    data class Planned(val pictures: Int) : Added
    data class Wrong(val pictures: Int, val planFrames: Int?) : Added
}

fun readAdded(pictures: Int, planFrames: Int?): Added = when {
    pictures == 0 -> Added.Nothing
    planFrames != null -> if (pictures == planFrames) Added.Planned(pictures) else Added.Wrong(pictures, planFrames)
    pictures in 1..SceneSize.MORE.sets -> Added.Sets(pictures)
    SceneSize.entries.any { it.frames == pictures } -> Added.Singles(pictures)
    else -> Added.Wrong(pictures, null)
}

// The scene size the added pictures make, for DoomPet's own plan
fun Added.size(): SceneSize = when (this) {
    is Added.Sets -> if (pictures == 1) SceneSize.NORMAL else SceneSize.MORE
    is Added.Singles -> if (pictures == SET_PICTURES) SceneSize.NORMAL else SceneSize.MORE
    else -> SceneSize.NORMAL
}

/**
 * Why what was added can't be cut into frames. [picture] (from 1) is the one to remove, when one is to blame.
 * [wrongCount] shakes the row of pictures.
 */
data class AddProblem(
    val head: String?,
    val text: String,
    val action: ProblemAction,
    val picture: Int? = null,
    val wrongCount: Boolean = false,
)

// planBroken: a zip brought a plan DoomPet can't read, so its count can't be trusted either. [size]: the size picked
// on Describe, the only one the count line names.
fun addedProblem(added: Added, planBroken: Boolean, size: SceneSize = SceneSize.NORMAL): AddProblem? = when {
    added !is Added.Wrong -> null
    planBroken -> AddProblem(null, str(R.string.your_ai_plan_broken), ProblemAction.REMOVE_ALL)
    added.planFrames != null -> AddProblem(null, str(R.string.your_ai_plan_count, added.planFrames, added.pictures), ProblemAction.REMOVE_ALL)
    else -> AddProblem(
        str(R.string.your_ai_wrong_count_head),
        when (size) {
            SceneSize.NORMAL -> str(R.string.your_ai_wrong_count, size.sets, SET_PICTURES)
            SceneSize.MORE -> str(R.string.your_ai_wrong_count_more, size.sets, SET_PICTURES, size.frames)
        },
        ProblemAction.REMOVE_ALL,
        wrongCount = true,
    )
}

fun cutProblem(p: CutProblem): AddProblem = when (p) {
    is CutProblem.NotPlain -> AddProblem(null, str(R.string.your_ai_not_plain, p.picture), ProblemAction.REMOVE, p.picture)
    is CutProblem.NotSquare -> AddProblem(null, str(R.string.your_ai_not_square, p.picture), ProblemAction.REMOVE, p.picture)
    is CutProblem.Empty -> AddProblem(
        null,
        if (p.cell != null) str(R.string.your_ai_empty_cell, p.cell, p.picture) else str(R.string.your_ai_empty_picture, p.picture),
        ProblemAction.REMOVE,
        p.picture,
    )
}

// picture: from 1
fun wontOpenProblem(picture: Int): AddProblem = AddProblem(null, str(R.string.your_ai_wont_open, picture), ProblemAction.REMOVE, picture)

// Nothing of what came in would open as a picture
fun notPicturesProblem(): ProblemCopy = ProblemCopy(null, str(R.string.your_ai_not_images), ProblemAction.ADD_AGAIN)

/**
 * The frames won't make a scene that plays. [needed]: the frames the scene's plan has, when it could be read. A count
 * that's off says both numbers; anything else asks for the scene again. Never the reader's own words.
 */
fun draftProblem(needed: Int?, added: Int): ProblemCopy = when {
    needed != null && needed != added ->
        ProblemCopy(null, str(R.string.your_ai_needs_pictures, needed, added), if (added < needed) ProblemAction.ADD_MORE else ProblemAction.REMOVE_ALL)
    else -> ProblemCopy(null, str(R.string.your_ai_wont_play), ProblemAction.START_OVER)
}
