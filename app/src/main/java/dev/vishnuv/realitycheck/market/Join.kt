package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str

// Joining the market (a handle, then the rules), as a sequence of steps. Pure, so the order is tested on the JVM.
enum class JoinStep { SIGN_IN, HANDLE, RULES }

// The version of the rules text this app shows (assets/market-rules.md). Raise it whenever that text changes: the
// server keeps what was agreed to as this number, and config/market's termsVersion says the lowest one it takes.
const val RULES_VERSION = 1

// The line that stands in for the rules when the market asks for newer ones than this app has
val OLD_RULES_COPY: String get() = str(R.string.join_update_doompet_to_read_the)

// The market asks for rules newer than the ones this app can show: nobody can agree to them here
fun rulesOutdated(marketVersion: Int): Boolean = marketVersion > RULES_VERSION

// The first step a join shows: the sign-in when signed out, the handle when there is none or it is being changed,
// the rules when the current terms aren't accepted yet. Null: nothing to ask, the join can go straight through.
fun firstJoinStep(signedIn: Boolean, handle: String?, changing: Boolean, termsAccepted: Boolean): JoinStep? = when {
    !signedIn -> JoinStep.SIGN_IN
    changing || handle == null -> JoinStep.HANDLE
    !termsAccepted -> JoinStep.RULES
    else -> null
}

// After the handle: the rules when the terms aren't accepted, else the join goes through
fun afterHandle(termsAccepted: Boolean): JoinStep? = if (termsAccepted) null else JoinStep.RULES

// Accepted when the account's terms are at the current version or later (the server refuses any older)
fun termsAccepted(accepted: Int?, current: Int): Boolean = accepted != null && accepted >= current

// The rules are read whenever the step is the rules and the text isn't there yet: whichever way the step was reached
// (the first step, after the handle, after sign-in, or a terms change), a missing text is asked for again
fun rulesLoadNeeded(step: JoinStep?, rules: String): Boolean = step == JoinStep.RULES && rules.isBlank()

// "Agree and join" works only with the rules text on screen to be agreed to, and only when those are the rules the
// market asks for
fun canAgree(rules: String, agreed: Boolean, busy: Boolean, outdated: Boolean = false): Boolean =
    !outdated && rules.isNotBlank() && agreed && !busy

// How a start ended: something to ask (open the sheet), nothing to ask (carry on), or the account couldn't be read
enum class JoinStart { ASK, READY, FAILED }

fun handleHeading(hasHandle: Boolean): String = if (hasHandle) str(R.string.join_change_your_handle) else str(R.string.join_pick_a_handle)

enum class JoinProblem { TAKEN, NOT_ALLOWED, OLD_RULES, OTHER }

// What the server's refusal of joinMarket means, by its error code and its details' reason. "old_rules": the rules
// this app sent are older than the market's, which only an update fixes.
fun joinProblem(code: String?, reason: String? = null): JoinProblem = when {
    code == "ALREADY_EXISTS" -> JoinProblem.TAKEN
    code == "INVALID_ARGUMENT" -> JoinProblem.NOT_ALLOWED
    code == "FAILED_PRECONDITION" && reason == "old_rules" -> JoinProblem.OLD_RULES
    else -> JoinProblem.OTHER
}

// The reason in a callable's error details ({ reason: "..." }); null for anything else. The details are the server's,
// so they are read only as a map holding a string.
fun refusalReason(details: Any?): String? = (details as? Map<*, *>)?.get("reason") as? String
