package dev.vishnuv.realitycheck.ui

import android.app.Activity
import android.content.Context
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.cloud.Account
import dev.vishnuv.realitycheck.cloud.Pack
import dev.vishnuv.realitycheck.cloud.Shop
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** How a sign-in ended. Closing the account picker is not a failure and shows nothing. */
enum class SignInOutcome { SIGNED_IN, CLOSED, FAILED }

// What went wrong is never shown: Credential Manager's messages are for developers
suspend fun Account.trySignIn(activityContext: Context): SignInOutcome = try {
    signIn(activityContext)
    SignInOutcome.SIGNED_IN
} catch (e: CancellationException) {
    throw e
} catch (e: GetCredentialCancellationException) {
    SignInOutcome.CLOSED
} catch (e: Exception) {
    SignInOutcome.FAILED
}

@HiltViewModel
class OurAiViewModel @Inject constructor(private val account: Account, private val shop: Shop) : ViewModel() {
    val user = account.user
    val credits = account.credits.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val packs = shop.packs
    val signInReady get() = account.signInReady

    // Each failed sign-in, for the pill ("Couldn't sign in." with Try again)
    private val _signInFailed = Channel<Unit>(Channel.CONFLATED)
    val signInFailed = _signInFailed.receiveAsFlow()

    fun refresh() = shop.refresh()

    // activityContext: the sign-in sheet shows over the activity
    fun signIn(activityContext: Context) = viewModelScope.launch {
        when (account.trySignIn(activityContext)) {
            SignInOutcome.SIGNED_IN -> shop.refresh()
            SignInOutcome.CLOSED -> Unit
            SignInOutcome.FAILED -> _signInFailed.trySend(Unit)
        }
    }

    fun signOut() = viewModelScope.launch { account.signOut() }

    fun buy(activity: Activity, pack: Pack) = shop.buy(activity, pack)

    fun dismiss() {
        shop.dismissMessage()
    }
}
