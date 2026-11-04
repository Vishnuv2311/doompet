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

enum class JoinProblem { TAKEN, NOT_ALLOWED, TERMS_CHANGED, OTHER }

// What the server's refusal of joinMarket means, by its error code
fun joinProblem(code: String?): JoinProblem = when (code) {
    "ALREADY_EXISTS" -> JoinProblem.TAKEN
    "INVALID_ARGUMENT" -> JoinProblem.NOT_ALLOWED
    "FAILED_PRECONDITION" -> JoinProblem.TERMS_CHANGED
    else -> JoinProblem.OTHER
}
