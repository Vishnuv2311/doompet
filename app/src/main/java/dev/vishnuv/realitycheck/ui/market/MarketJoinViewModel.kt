package dev.vishnuv.realitycheck.ui.market

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.functions.FirebaseFunctionsException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.vishnuv.realitycheck.cloud.Account
import dev.vishnuv.realitycheck.cloud.Market
import dev.vishnuv.realitycheck.market.Handles
import dev.vishnuv.realitycheck.market.JoinProblem
import dev.vishnuv.realitycheck.market.JoinStep
import dev.vishnuv.realitycheck.market.MarketError
import dev.vishnuv.realitycheck.market.afterHandle
import dev.vishnuv.realitycheck.market.firstJoinStep
import dev.vishnuv.realitycheck.market.joinProblem
import dev.vishnuv.realitycheck.market.marketError
import dev.vishnuv.realitycheck.market.termsAccepted
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RULES_FILE = "market-rules.md"
private const val SIGN_IN_FAILED = "Couldn't sign in. Try again."
private const val JOIN_FAILED = "Couldn't join the market. Try again."
private const val HANDLE_TAKEN = "That handle is taken."
private const val HANDLE_NOT_ALLOWED = "That handle isn't allowed."
private const val TERMS_CHANGED = "The market rules changed. Read them again."

// Where the join sheet is: the step on screen and what it holds. joined: the handle, once the account has one.
@Immutable
data class JoinUi(
    val step: JoinStep? = null,
    // The handle is being changed: its step comes first, whatever else is set
    val changing: Boolean = false,
    val text: String = "",
    // The account has accepted the terms at the current version
    val termsOk: Boolean = false,
    val termsVersion: Int = 0,
    val rules: String = "",
    val agreed: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val joined: String? = null,
)

// Joining the market from the app: sign in, a handle, the rules. Whatever is missing is asked for, in order. Nothing
// here logs a handle; the server's refusals become the lines a person reads.
@HiltViewModel
class MarketJoinViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val market: Market,
    private val account: Account,
) : ViewModel() {
    private val _state = MutableStateFlow(JoinUi())
    val state: StateFlow<JoinUi> = _state.asStateFlow()

    private val _handle = MutableStateFlow<String?>(null)
    // The handle this account has, for the settings row; null when none is picked or nobody is signed in
    val handle: StateFlow<String?> = _handle.asStateFlow()

    fun refreshHandle() {
        viewModelScope.launch {
            _handle.value = try {
                market.myHandle()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }

    // Starts a join for a sheet about to open. Returns whether anything is to be asked: false means the account is
    // ready already, and the caller goes straight on.
    suspend fun begin(changing: Boolean): Boolean {
        val signedIn = account.uid != null
        var handle: String? = null
        var terms = 0
        var accepted = false
        var error: String? = null
        if (signedIn) {
            try {
                handle = market.myHandle()
                terms = market.config().termsVersion
                accepted = termsAccepted(market.myTerms(), terms)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = CANT_REACH
            }
        }
        val step = firstJoinStep(signedIn, handle, changing, accepted)
        _handle.value = handle
        _state.value = JoinUi(
            step = step,
            changing = changing,
            text = handle.orEmpty(),
            termsOk = accepted,
            termsVersion = terms,
            rules = if (step == JoinStep.RULES) readRules() else "",
            error = error,
            joined = if (step == null) handle else null,
        )
        return step != null
    }

    fun signIn(activity: Context) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                account.signIn(activity)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GetCredentialCancellationException) {
                // Closing the account picker is not a failure
                _state.update { it.copy(busy = false) }
                return@launch
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = SIGN_IN_FAILED) }
                return@launch
            }
            // Signed in: carry on from the first step still needed (the same as a fresh start)
            begin(_state.value.changing)
        }
    }

    fun setText(text: String) = _state.update { it.copy(text = text, error = null) }

    fun setAgreed(agreed: Boolean) = _state.update { it.copy(agreed = agreed) }

    // The handle step's Continue: the rules when they aren't accepted yet, else the join goes through
    fun continueHandle() {
        val now = _state.value
        if (now.busy || Handles.normalize(now.text) == null) return
        val next = afterHandle(now.termsOk)
        if (next == null) join() else _state.update { it.copy(step = next, error = null, agreed = false) }
    }

    // Joins with the handle as typed, at the terms version the server has now. A refusal goes back to the step that can
    // fix it.
    fun join() {
        val now = _state.value
        val handle = Handles.normalize(now.text) ?: return
        if (now.busy) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                val terms = market.config().termsVersion
                market.join(handle, terms)
                _handle.value = handle
                _state.update { it.copy(busy = false, step = null, joined = handle, termsVersion = terms) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val code = (e as? FirebaseFunctionsException)?.code?.name
                _state.update { refusal(it, e, code) }
            }
        }
    }

    private suspend fun readRules(): String = withContext(Dispatchers.IO) {
        try {
            context.assets.open(RULES_FILE).bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            ""
        }
    }

    private fun refusal(now: JoinUi, e: Exception, code: String?): JoinUi = when (joinProblem(code)) {
        JoinProblem.TAKEN -> now.copy(busy = false, step = JoinStep.HANDLE, error = HANDLE_TAKEN)
        JoinProblem.NOT_ALLOWED -> now.copy(busy = false, step = JoinStep.HANDLE, error = HANDLE_NOT_ALLOWED)
        // The rules changed under the user: they read and agree again, and the next join uses the new version
        JoinProblem.TERMS_CHANGED -> now.copy(busy = false, step = JoinStep.RULES, agreed = false, termsOk = false, error = TERMS_CHANGED)
        JoinProblem.OTHER -> now.copy(busy = false, error = if (marketError(e) == MarketError.Offline) CANT_REACH else JOIN_FAILED)
    }
}
