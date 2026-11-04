package dev.vishnuv.realitycheck.market

// Joining the market (a handle, then the rules), as a sequence of steps. Pure, so the order is tested on the JVM.
enum class JoinStep { SIGN_IN, HANDLE, RULES }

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

// "Agree and join" works only with the rules text on screen to be agreed to
fun canAgree(rules: String, agreed: Boolean, busy: Boolean): Boolean = rules.isNotBlank() && agreed && !busy

// How a start ended: something to ask (open the sheet), nothing to ask (carry on), or the account couldn't be read
enum class JoinStart { ASK, READY, FAILED }

fun handleHeading(hasHandle: Boolean): String = if (hasHandle) "Change your handle" else "Pick a handle"

enum class JoinProblem { TAKEN, NOT_ALLOWED, TERMS_CHANGED, OTHER }

// What the server's refusal of joinMarket means, by its error code
fun joinProblem(code: String?): JoinProblem = when (code) {
    "ALREADY_EXISTS" -> JoinProblem.TAKEN
    "INVALID_ARGUMENT" -> JoinProblem.NOT_ALLOWED
    "FAILED_PRECONDITION" -> JoinProblem.TERMS_CHANGED
    else -> JoinProblem.OTHER
}
