package dev.vishnuv.realitycheck.ui.settings

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str

// What Settings' account group shows. Kept apart from the composables so each case is tested on the JVM.

sealed interface AccountState {
    /** This build has no Google sign-in, so Our AI can't be used. */
    data object Unavailable : AccountState
    data object SignedOut : AccountState

    /** [credits] is null while they load. */
    data class SignedIn(val email: String?, val credits: Int?) : AccountState
}

fun accountState(signInReady: Boolean, signedIn: Boolean, email: String?, credits: Int?): AccountState = when {
    !signInReady -> AccountState.Unavailable
    !signedIn -> AccountState.SignedOut
    else -> AccountState.SignedIn(email, credits)
}

/** "9 credits", "1 credit", and while the count loads, a line that says so rather than a number. */
fun creditsLabel(credits: Int?): String = when (credits) {
    null -> str(R.string.account_state_checking_credits)
    1 -> "1 credit"
    else -> "$credits credits"
}

/** The avatar's letter: the email's first character in capitals, or null when there's no email. */
fun avatarLetter(email: String?): String? {
    val first = email?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return String(Character.toChars(first.codePointAt(0))).uppercase()
}
