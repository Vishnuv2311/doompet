package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.cloud.SubmissionState
import kotlinx.coroutines.CancellationException

// What putting a scene in the market says and decides: the line on the scene page, who made it, what a submit may
// replace, what deleting a listed scene does, and the words for a failed submit or a new notice. Pure, so it is
// tested on the JVM.

const val MAX_NAME_LENGTH = 40
const val MAX_IDEA_LENGTH = 500

// Same words as the market screen's line for an unreachable market
private val OFFLINE_COPY: String get() = str(R.string.submit_copy_can_t_reach_the_market)
val HANDLE_RULE: String get() = str(R.string.submit_copy_use_3_to_20_letters)

// The line on the scene page for a submission. Null for none to show: withdrawn, an unknown status, or no submission.
fun submitStatusText(state: SubmissionState?): String? = when (state?.status) {
    "checking" -> "Checking"
    "waiting", "approved" -> str(R.string.submit_copy_waiting_for_review)
    "live" -> str(R.string.submit_copy_in_the_market)
    "refused" -> refusedText(state.reason)
    "removed" -> str(R.string.submit_copy_taken_out)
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

private fun refusedText(reason: String?): String = REFUSAL_WHY[reason]?.let { str(R.string.submit_copy_not_accepted, it) } ?: str(R.string.submit_copy_not_accepted_2)

// The notes the server writes itself (functions/src/market.ts), each shown as this app's own words. Matched exactly,
// so nothing the server didn't write as one of these is shown as one.
private val SERVER_NOTES = mapOf(
    str(R.string.submit_copy_the_upload_changed) to str(R.string.submit_copy_the_upload_changed),
    str(R.string.submit_copy_the_upload_is_missing) to str(R.string.submit_copy_the_upload_is_missing),
    str(R.string.submit_copy_the_check_didn_t_finish) to str(R.string.submit_copy_the_check_didn_t_finish),
    str(R.string.submit_copy_a_file_in_the_scene) to str(R.string.submit_copy_a_file_in_the_scene),
    str(R.string.submit_copy_a_picture_can_t_be) to str(R.string.submit_copy_a_picture_in_the_scene),
    str(R.string.submit_copy_most_of_the_pictures_are) to str(R.string.submit_copy_most_of_the_pictures_are_2),
    str(R.string.submit_copy_a_newer_version_of_this) to str(R.string.submit_copy_a_newer_version_of_this),
    str(R.string.submit_copy_the_scene_it_replaces_isn) to str(R.string.submit_copy_the_scene_it_replaces_isn),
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
    MarketError.Refused -> serverMessage?.takeIf { it.isNotBlank() } ?: str(R.string.submit_copy_couldn_t_send_it_try)
    MarketError.Broken -> str(R.string.submit_copy_this_scene_can_t_be)
    MarketError.SignedOut -> str(R.string.submit_copy_sign_in_to_share_a)
    MarketError.Gone -> str(R.string.submit_copy_couldn_t_send_it_try)
}

// The line under a take-out that didn't go (anything but no network)
val WITHDRAW_FAILED_COPY: String get() = str(R.string.submit_copy_couldn_t_take_it_out)

// What the delete confirm adds for a scene that is in the market
val LISTED_DELETE_COPY: String get() = str(R.string.submit_copy_it_s_in_the_market)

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
    "live" -> str(R.string.submit_copy_your_scene_is_in_the)
    "refused" -> str(R.string.submit_copy_your_scene_wasn_t_accepted)
    "removed" -> str(R.string.submit_copy_your_scene_was_taken_out)
    else -> null
}
