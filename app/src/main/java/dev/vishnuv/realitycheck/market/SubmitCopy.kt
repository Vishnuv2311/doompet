package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.cloud.SubmissionState
import kotlinx.coroutines.CancellationException

// What putting a scene in the market says and decides: the line on the scene page, who made it, what a submit may
// replace, what deleting a listed scene does, and the words for a failed submit or a new notice. Pure, so it is
// tested on the JVM.

const val MAX_NAME_LENGTH = 40
const val MAX_IDEA_LENGTH = 500

// Same words as the market screen's line for an unreachable market
private const val OFFLINE_COPY = "Can't reach the market."
const val HANDLE_RULE = "Use 3 to 20 letters, numbers, dots or underscores."

// The line on the scene page for a submission. Null for none to show: withdrawn, an unknown status, or no submission.
fun submitStatusText(state: SubmissionState?): String? = when (state?.status) {
    "checking" -> "Checking"
    "waiting", "approved" -> "Waiting for review"
    "live" -> "In the market"
    "refused" -> refusedText(state.reason)
    "removed" -> "Taken out"
    else -> null
}

// The refusal reasons the server writes on a submission, in the words a creator reads after "Not accepted: "
private val REFUSAL_WHY = mapOf(
    "copied" to "copied from someone else",
    "real_person_no_consent" to "shows a real person without their consent",
    "sexual" to "sexual content",
    "violent" to "far too violent or gory",
    "hate" to "hate or bullying",
    "broken" to "the scene is broken",
    "other" to "something else",
)

private fun refusedText(reason: String?): String = REFUSAL_WHY[reason]?.let { "Not accepted: $it" } ?: "Not accepted"

// The notes the server writes itself (functions/src/market.ts), each shown as this app's own words. Matched exactly,
// so nothing the server didn't write as one of these is shown as one.
private val SERVER_NOTES = mapOf(
    "The upload changed" to "The upload changed",
    "The upload is missing" to "The upload is missing",
    "The check didn't finish" to "The check didn't finish",
    "A file in the scene couldn't be read." to "A file in the scene couldn't be read.",
    "A picture can't be decoded" to "A picture in the scene couldn't be read.",
    "Most of the pictures are already in the market" to "Most of the pictures are already in the market.",
    "A newer version of this scene was published." to "A newer version of this scene was published.",
    "The scene it replaces isn't in the market any more." to "The scene it replaces isn't in the market any more.",
)

// A reviewer's note is shown as they wrote it, up to this many characters
const val MAX_NOTE_LENGTH = 300

// The line under a refusal: the server's own note in fixed words, or a reviewer's note as written (cut to 300
// characters). Null when the submission isn't refused or has no note.
fun refusalNoteText(state: SubmissionState?): String? {
    if (state?.status != "refused") return null
    val note = state.note?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    SERVER_NOTES[note]?.let { return it }
    if (note.length <= MAX_NOTE_LENGTH) return note
    // Never half a character: a cut that would split a surrogate pair stops before it
    val end = if (note[MAX_NOTE_LENGTH - 1].isHighSurrogate()) MAX_NOTE_LENGTH - 1 else MAX_NOTE_LENGTH
    return note.substring(0, end).trimEnd()
}

// A scene that came from the market is someone else's and can't be put in the market again from here
fun canSubmit(localId: String, links: MarketLinks): Boolean = links.listingFor(localId) == null

// How the server is told a scene was made: Our AI when the scene has its job, Your AI when it was made here by
// Your AI, otherwise other (an import from a file or a share).
enum class MadeWith(val wire: String) { OUR_AI("our_ai"), YOUR_AI("your_ai"), OTHER("other") }

fun madeWithFor(hasJob: Boolean, madeHere: Boolean): MadeWith = when {
    hasJob -> MadeWith.OUR_AI
    madeHere -> MadeWith.YOUR_AI
    else -> MadeWith.OTHER
}

// A new revision replaces the scene's live listing, whatever the latest submission says
fun replacesFor(liveListing: String?): String? = liveListing?.takeIf { it.isNotBlank() }

// Taking out is offered while the scene has a live listing, even when a newer revision is being checked or refused
fun showTakeOut(liveListing: String?): Boolean = replacesFor(liveListing) != null

// The scene's live listing after a submission's status was read: a live one with a listing is the live listing; a
// withdrawn or removed one ends it when it is for the same listing; anything else (checking, refused, unknown) leaves
// it as it was.
fun liveListingAfter(current: String?, state: SubmissionState?): String? = when {
    state == null -> current
    state.status == "live" && !state.listingId.isNullOrBlank() -> state.listingId
    (state.status == "withdrawn" || state.status == "removed") && state.listingId == current -> null
    else -> current
}

private val IN_PROGRESS_STATUSES = setOf("checking", "waiting", "approved")

// Send is offered once the status has been read (or there is no submission), nothing is in progress, and nothing is
// being sent
fun canSend(statusLoaded: Boolean, status: String?, sending: Boolean): Boolean =
    statusLoaded && !sending && status !in IN_PROGRESS_STATUSES

// The fields the server accepts: a name of 1 to 40 characters once trimmed, an idea of up to 500 (it may be empty)
fun submitFieldsOk(name: String, idea: String): Boolean =
    name.trim().length in 1..MAX_NAME_LENGTH && idea.trim().length <= MAX_IDEA_LENGTH

// The hint under a handle being typed: shown only while what is typed can't be a handle
fun handleHint(input: String): String? = if (input.isEmpty() || Handles.normalize(input) != null) null else HANDLE_RULE

// The line under a submit that didn't go. A refusal shows the server's own words when it has some.
fun submitProblemText(error: MarketError, serverMessage: String?): String = when (error) {
    MarketError.Offline -> OFFLINE_COPY
    MarketError.Refused -> serverMessage?.takeIf { it.isNotBlank() } ?: "Couldn't send it. Try again."
    MarketError.Broken -> "This scene can't be shared."
    MarketError.SignedOut -> "Sign in to share a scene."
    MarketError.Gone -> "Couldn't send it. Try again."
}

// The line under a take-out that didn't go (anything but no network)
const val WITHDRAW_FAILED_COPY = "Couldn't take it out. Try again."

// What the delete confirm adds for a scene that is in the market
const val LISTED_DELETE_COPY = "It's in the market. Deleting it here also takes it out of the market."

// Whether a delete may go on after taking the scene's listing out: null when it may (it was taken out, or the
// market says it is gone already), else the market's line, and the scene stays.
fun deleteBlockedBy(withdrawError: MarketError?): String? = when (withdrawError) {
    null, MarketError.Gone -> null
    MarketError.Offline -> OFFLINE_COPY
    else -> WITHDRAW_FAILED_COPY
}

// Deletes a scene, taking its live listing out of the market first, so no listing is left that its creator can no
// longer reach. Returns the line that stopped the delete, or null once delete has run. errorOf reads a failure.
suspend fun deleteTakingOut(
    liveListing: String?,
    withdraw: suspend (String) -> Unit,
    errorOf: (Exception) -> MarketError,
    delete: suspend () -> Unit,
): String? {
    if (liveListing != null) {
        val failed = try {
            withdraw(liveListing)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorOf(e)
        }
        deleteBlockedBy(failed)?.let { return it }
    }
    delete()
    return null
}

// The notice's title for a final status (the push); null for any other status
fun marketNoticeTitle(status: String): String? = when (status) {
    "live" -> "Your scene is in the market"
    "refused" -> "Your scene wasn't accepted"
    "removed" -> "Your scene was taken out"
    else -> null
}
