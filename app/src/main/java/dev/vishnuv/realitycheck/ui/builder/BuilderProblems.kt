package dev.vishnuv.realitycheck.ui.builder

import android.graphics.ImageDecoder
import android.os.Build
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.storage.StorageException
import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.cloud.StartFailure
import dev.vishnuv.realitycheck.cloud.refusedByModeration
import dev.vishnuv.realitycheck.ui.market.GONE
import dev.vishnuv.realitycheck.ui.market.NO_IDEA
import dev.vishnuv.realitycheck.util.str
import java.io.FileNotFoundException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

// What the builder says when something goes wrong (owner's pick, 2026-11-06: right where it happened, with a sheet
// only for a paid scene that failed). Approved words: .agent/errors/site/data.js, rows ai-*, redo-*, preview, ya-*.
// Nothing here ever carries the server's words or an exception's message.

/** What a problem's button does. The screen that shows the problem decides how. */
enum class ProblemAction {
    TRY_AGAIN, MAKE, MAKE_AGAIN, CHANGE_WORDS, GET_CREDITS, SIGN_IN, WRITE_TO_US, OK, PICK_PHOTO, REMAKE, YOUR_AI,
    REMOVE, REMOVE_ALL, ADD_AGAIN, ADD_MORE, START_OVER, CLOSE,
}

fun ProblemAction.label(): String = str(
    when (this) {
        ProblemAction.TRY_AGAIN -> R.string.problem_try_again
        ProblemAction.MAKE -> R.string.builder_problem_make
        ProblemAction.MAKE_AGAIN -> R.string.builder_problem_make_again
        ProblemAction.CHANGE_WORDS -> R.string.builder_problem_change_words
        ProblemAction.GET_CREDITS -> R.string.builder_problem_get_credits
        ProblemAction.SIGN_IN -> R.string.builder_problem_sign_in
        ProblemAction.WRITE_TO_US -> R.string.builder_problem_write_to_us
        ProblemAction.OK -> R.string.problem_ok
        ProblemAction.PICK_PHOTO -> R.string.builder_problem_pick_photo
        ProblemAction.REMAKE -> R.string.builder_problem_remake
        ProblemAction.YOUR_AI -> R.string.builder_problem_your_ai
        ProblemAction.REMOVE -> R.string.builder_problem_remove
        ProblemAction.REMOVE_ALL -> R.string.your_ai_remove_all
        ProblemAction.ADD_AGAIN -> R.string.builder_problem_add_again
        ProblemAction.ADD_MORE -> R.string.builder_problem_add_more
        ProblemAction.START_OVER -> R.string.scene_preview_start_over
        ProblemAction.CLOSE -> R.string.builder_problem_close
    },
)

/** A problem in words: an optional bold [head], the [text], and what its button does. [offline] shows the no-network mark. */
data class ProblemCopy(val head: String?, val text: String, val action: ProblemAction? = null, val offline: Boolean = false)

private fun credits(n: Int) = if (n == 1) "$n credit" else "$n credits"

/** Our AI didn't start a scene. A listing taken out of the market meanwhile is refused as not found. */
fun startProblem(failure: StartFailure, code: String?, fromListing: Boolean): ProblemCopy = when {
    fromListing && code == "NOT_FOUND" -> ProblemCopy(null, GONE)
    else -> when (failure) {
        is StartFailure.PriceChanged -> ProblemCopy(null, str(R.string.make_price_changed, credits(failure.credits)), ProblemAction.MAKE)
        StartFailure.NoIdea -> ProblemCopy(null, NO_IDEA)
        StartFailure.NoCredits -> ProblemCopy(str(R.string.make_credits_head), str(R.string.make_credits), ProblemAction.GET_CREDITS)
        StartFailure.Paused -> ProblemCopy(str(R.string.make_paused_head), str(R.string.make_paused), ProblemAction.WRITE_TO_US)
        StartFailure.SignedOut -> ProblemCopy(null, str(R.string.make_sign_in), ProblemAction.SIGN_IN)
        StartFailure.SceneDeleted -> ProblemCopy(null, str(R.string.make_view_model_that_scene_was_deleted), ProblemAction.OK)
        StartFailure.Offline -> ProblemCopy(str(R.string.make_offline_head), str(R.string.make_offline), ProblemAction.TRY_AGAIN, offline = true)
        StartFailure.Unavailable -> ProblemCopy(str(R.string.make_busy_head), str(R.string.make_busy), ProblemAction.TRY_AGAIN)
        StartFailure.PhotoRefused -> photoProblem()
        // Only a redo is refused for these; a new scene never is
        StartFailure.TooOld, StartFailure.RedoRunning, StartFailure.Other ->
            ProblemCopy(null, str(R.string.make_start_other), ProblemAction.TRY_AGAIN)
    }
}

/** The photo picked for Our AI won't open, or the server won't take it. */
fun photoProblem(): ProblemCopy = ProblemCopy(null, str(R.string.make_photo), ProblemAction.PICK_PHOTO)

/** Sign-in failed for any reason but the person closing the picker, which says nothing. */
fun signInProblem(): ProblemCopy = ProblemCopy(null, str(R.string.make_sign_in_failed), ProblemAction.TRY_AGAIN)

/** The price, or what's on offer, didn't come from the server. */
fun priceProblem(): ProblemCopy = ProblemCopy(null, str(R.string.make_price_load), ProblemAction.TRY_AGAIN)

/** A job that failed: refused by moderation, or a technical failure. Credits are mentioned only when they came back. */
data class JobFailure(val head: String, val text: String, val refused: Boolean)

fun jobFailure(error: String?, refunded: Boolean): JobFailure =
    if (refusedByModeration(error)) {
        JobFailure(str(R.string.make_refused_head), str(if (refunded) R.string.make_refused_credits_back else R.string.make_refused), refused = true)
    } else {
        JobFailure(str(R.string.make_failed_head), str(if (refunded) R.string.make_credits_back else R.string.make_failed_try_again), refused = false)
    }

/**
 * The failed job's buttons, on its card and its sheet. A refused job is never offered as it was: the same words and
 * photo would be refused again, and each refusal counts toward pausing the account. A Make it mine scene has no words
 * of the person's own, so a refused one asks for another photo, or Your AI ([yourAi]: that tab can be reached; a
 * whole remake has none).
 */
data class FailureButtons(val primary: ProblemAction, val secondary: ProblemAction?)

fun failureButtons(refused: Boolean, fromListing: Boolean, yourAi: Boolean): FailureButtons = when {
    refused && fromListing -> FailureButtons(ProblemAction.PICK_PHOTO, if (yourAi) ProblemAction.YOUR_AI else ProblemAction.OK)
    refused -> FailureButtons(ProblemAction.CHANGE_WORDS, null)
    fromListing -> FailureButtons(ProblemAction.MAKE_AGAIN, null)
    else -> FailureButtons(ProblemAction.MAKE_AGAIN, ProblemAction.CHANGE_WORDS)
}

/** A redo the server didn't start. */
fun redoStartProblem(failure: StartFailure): ProblemCopy = when (failure) {
    StartFailure.TooOld -> ProblemCopy(null, str(R.string.redo_old), ProblemAction.MAKE_AGAIN)
    StartFailure.RedoRunning -> ProblemCopy(null, str(R.string.redo_running), ProblemAction.OK)
    is StartFailure.PriceChanged -> ProblemCopy(null, str(R.string.redo_price_changed, credits(failure.credits)), ProblemAction.REMAKE)
    // The fix screen has no sign-in of its own
    StartFailure.SignedOut -> ProblemCopy(null, str(R.string.make_sign_in), ProblemAction.OK)
    else -> startProblem(failure, code = null, fromListing = false)
}

/** A redo that ran and failed. */
fun redoFailure(error: String?, refunded: Boolean): ProblemCopy {
    val text = when {
        refusedByModeration(error) -> str(if (refunded) R.string.redo_refused_credits_back else R.string.redo_refused)
        refunded -> str(R.string.make_credits_back)
        else -> str(R.string.make_failed_try_again)
    }
    return ProblemCopy(str(R.string.redo_failed_head), text, ProblemAction.TRY_AGAIN)
}

/** The picked photo couldn't be read on the phone (gone, or not a picture): a photo problem, though it is an IOException. */
fun photoUnreadable(e: Throwable): Boolean = causes(e).any {
    it is FileNotFoundException || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && it is ImageDecoder.DecodeException)
}

/**
 * Whether a failed call never reached the server: no network, or the connection dropped. Functions wraps the
 * network's exception in INTERNAL or DEADLINE_EXCEEDED; Storage gives up after its retries. Other IOExceptions (a
 * photo that won't read, a full disk) aren't the network's.
 */
fun isOffline(e: Throwable): Boolean = causes(e).any {
    it is UnknownHostException || it is SocketTimeoutException || it is ConnectException || it is NoRouteToHostException ||
        it is FirebaseNetworkException ||
        (it is StorageException && it.errorCode == StorageException.ERROR_RETRY_LIMIT_EXCEEDED)
}

// The exception and its causes, a few deep
private fun causes(e: Throwable): Sequence<Throwable> =
    generateSequence(e) { c -> c.cause.takeIf { it !== c } }.take(MAX_CAUSES)

private const val MAX_CAUSES = 8
