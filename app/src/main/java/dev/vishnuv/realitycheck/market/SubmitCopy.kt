package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.Txt
import dev.vishnuv.realitycheck.util.plural
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.util.txt
import dev.vishnuv.realitycheck.cloud.SubmissionState
import kotlinx.coroutines.CancellationException

// What putting a scene in the market says and decides: the line on the scene page, who made it, what a submit may
// replace, what deleting a listed scene does, and the words for a failed submit or a new notice. Pure, so it is
// tested on the JVM.

const val MAX_NAME_LENGTH = 40
const val MAX_IDEA_LENGTH = 500

// The market's line for no network, under its head (OFFLINE_HEAD: "You're offline")
val OFFLINE_COPY: String get() = str(R.string.market_offline_line)
val OFFLINE_HEAD: String get() = str(R.string.market_offline_head)
val HANDLE_RULE: String get() = str(R.string.submit_copy_use_3_to_20_letters)

// The line on the scene page for a submission. Null for none to show: withdrawn, an unknown status, or no submission.
fun submitStatusText(state: SubmissionState?): String? = when (state?.status) {
    "checking" -> str(R.string.submit_copy_checking)
    "waiting", "approved" -> str(R.string.submit_copy_waiting_for_review)
    "live" -> str(R.string.submit_copy_in_the_market)
    "refused" -> refusedText(state.reason)
    "removed" -> str(R.string.submit_copy_taken_out)
    else -> null
}

// The refusal reasons the server writes on a submission, in the words a creator reads after "Not accepted: "
private val REFUSAL_WHY = mapOf(
    "copied" to R.string.submit_why_copied,
    "real_person_no_consent" to R.string.submit_why_real_person,
    "sexual" to R.string.submit_why_sexual,
    "violent" to R.string.submit_why_violent,
    "hate" to R.string.submit_why_hate,
    "broken" to R.string.submit_why_broken,
    "other" to R.string.submit_why_other,
)

private fun refusedText(reason: String?): String =
    REFUSAL_WHY[reason]?.let { str(R.string.submit_copy_not_accepted, str(it)) } ?: str(R.string.submit_copy_not_accepted_2)

// The notes the server writes itself (functions/src/market.ts, word for word), each shown as this app's own words.
// Matched exactly, so nothing the server didn't write as one of these is shown as one. resend: sending it again fixes
// it (the upload went missing, or the check didn't finish).
private class ServerNote(val text: Int, val resend: Boolean = false)

private val SERVER_NOTES = mapOf(
    "The upload changed" to ServerNote(R.string.submit_note_didnt_arrive, resend = true),
    "The upload is missing" to ServerNote(R.string.submit_note_didnt_arrive, resend = true),
    "The check didn't finish" to ServerNote(R.string.submit_note_check, resend = true),
    "A file in the scene couldn't be read." to ServerNote(R.string.submit_note_part_damaged),
    "A picture can't be decoded" to ServerNote(R.string.submit_note_picture_damaged),
    "Most of the pictures are already in the market" to ServerNote(R.string.submit_copy_most_of_the_pictures_are_2),
    "A newer version of this scene was published." to ServerNote(R.string.submit_copy_a_newer_version_of_this),
    "The scene it replaces isn't in the market any more." to ServerNote(R.string.submit_copy_the_scene_it_replaces_isn),
)

// A reviewer's note is shown as they wrote it, up to this many characters
const val MAX_NOTE_LENGTH = 300

// The line under a refusal: the server's own note in fixed words, or a reviewer's note as written (cut to 300
// characters). Null when the submission isn't refused or has no note.
fun refusalNoteText(state: SubmissionState?): String? {
    if (state?.status != "refused") return null
    val note = state.note?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    SERVER_NOTES[note]?.let { return str(it.text) }
    if (note.length <= MAX_NOTE_LENGTH) return note
    // Never half a character: a cut that would split a surrogate pair stops before it
    val end = if (note[MAX_NOTE_LENGTH - 1].isHighSurrogate()) MAX_NOTE_LENGTH - 1 else MAX_NOTE_LENGTH
    return note.substring(0, end).trimEnd()
}

// The refusal's note says to send the scene again (the upload went missing, or the check didn't finish): the card's
// button then reads Send again
fun refusalSaysResend(state: SubmissionState?): Boolean =
    state?.status == "refused" && SERVER_NOTES[state.note?.trim()]?.resend == true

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

// What stopped a submit, in the terms the sheet speaks
enum class SubmitProblem { OFFLINE, SIGNED_OUT, NO_HANDLE, TERMS, WAITING, TODAY, NAME, IDEA, TOO_BIG, OTHER }

// submitScene's refusals (functions/src/market.ts), word for word: the server sends no reason with them, so the code
// and the words together say which one it was. Never shown: each is mapped to the app's own line.
internal const val SERVER_WAITING = "Too many scenes are waiting"
internal const val SERVER_TODAY = "Too many scenes today"
internal const val SERVER_NAME = "Name it in up to 40 characters"
internal const val SERVER_IDEA = "The idea is up to 500 characters"
internal const val SERVER_HANDLE = "Pick a handle first"
internal const val SERVER_TERMS = "Accept the terms first"

// What a failed submit means. code is the callable's error code (FirebaseFunctionsException.Code's name) and message
// its words; anything not known here is OTHER, whatever the server said. Broken is the one PackRejected a submit
// throws: the scene is over the market's size.
fun submitProblem(error: MarketError, code: String?, message: String?): SubmitProblem = when (error) {
    MarketError.Offline -> SubmitProblem.OFFLINE
    MarketError.SignedOut -> SubmitProblem.SIGNED_OUT
    MarketError.Broken -> SubmitProblem.TOO_BIG
    MarketError.Gone -> SubmitProblem.OTHER
    MarketError.Refused -> when (code to message?.trim()) {
        "RESOURCE_EXHAUSTED" to SERVER_WAITING -> SubmitProblem.WAITING
        "RESOURCE_EXHAUSTED" to SERVER_TODAY -> SubmitProblem.TODAY
        "INVALID_ARGUMENT" to SERVER_NAME -> SubmitProblem.NAME
        "INVALID_ARGUMENT" to SERVER_IDEA -> SubmitProblem.IDEA
        "FAILED_PRECONDITION" to SERVER_HANDLE -> SubmitProblem.NO_HANDLE
        "FAILED_PRECONDITION" to SERVER_TERMS -> SubmitProblem.TERMS
        else -> SubmitProblem.OTHER
    }
}

// The line for a submit that didn't go. maxWaiting and maxPerDay are config/market's (the server's defaults when it
// couldn't be read). Offline is the line under OFFLINE_HEAD.
fun submitProblemText(problem: SubmitProblem, maxWaiting: Int = DEFAULT_MAX_WAITING, maxPerDay: Int = DEFAULT_MAX_PER_DAY): Txt = when (problem) {
    SubmitProblem.OFFLINE -> txt(R.string.market_offline_line)
    SubmitProblem.SIGNED_OUT -> txt(R.string.submit_copy_sign_in_to_share_a)
    SubmitProblem.NO_HANDLE -> txt(R.string.submit_problem_handle)
    SubmitProblem.TERMS -> txt(R.string.submit_problem_terms)
    SubmitProblem.WAITING -> plural(R.plurals.submit_problem_waiting, maxWaiting)
    SubmitProblem.TODAY -> plural(R.plurals.submit_problem_today, maxPerDay)
    SubmitProblem.NAME -> txt(R.string.submit_problem_name)
    SubmitProblem.IDEA -> txt(R.string.submit_problem_idea)
    SubmitProblem.TOO_BIG -> txt(R.string.submit_problem_too_big)
    SubmitProblem.OTHER -> txt(R.string.submit_copy_couldn_t_send_it_try)
}

// Which attempt the market part is on: each send, take-out or cleared line starts a new one. A failure's line that
// took a while (it waited on config/market) is shown only while its attempt is still the latest, so an old line never
// lands on top of a later send that went through.
class Attempts {
    private var latest = 0L

    @Synchronized
    fun next(): Long = ++latest

    @Synchronized
    fun isLatest(attempt: Long): Boolean = attempt == latest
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
