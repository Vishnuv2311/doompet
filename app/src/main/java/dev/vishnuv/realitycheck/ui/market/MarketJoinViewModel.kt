package dev.vishnuv.realitycheck.ui.market

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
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
import dev.vishnuv.realitycheck.market.JoinStart
import dev.vishnuv.realitycheck.market.JoinStep
import dev.vishnuv.realitycheck.market.MarketError
import dev.vishnuv.realitycheck.market.RULES_VERSION
import dev.vishnuv.realitycheck.market.afterHandle
import dev.vishnuv.realitycheck.market.canAgree
import dev.vishnuv.realitycheck.market.firstJoinStep
import dev.vishnuv.realitycheck.market.joinProblem
import dev.vishnuv.realitycheck.market.marketError
import dev.vishnuv.realitycheck.market.refusalReason
import dev.vishnuv.realitycheck.market.rulesLoadNeeded
import dev.vishnuv.realitycheck.market.rulesOutdated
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
private val SIGN_IN_FAILED: String get() = str(R.string.market_join_view_model_couldn_t_sign_in_try)
private val JOIN_FAILED: String get() = str(R.string.market_join_view_model_couldn_t_join_the_market)
private val HANDLE_TAKEN: String get() = str(R.string.market_join_view_model_that_handle_is_taken)
private val HANDLE_NOT_ALLOWED: String get() = str(R.string.market_join_view_model_that_handle_isn_t_allowed)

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
    // The market asks for newer rules than this app has: the rules step says to update, and nobody agrees here
    val rulesOutdated: Boolean = false,
    val rules: String = "",
    val agreed: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val joined: String? = null,
    // The account already has a handle (the handle step then says "Change")
    val hasHandle: Boolean = false,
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

    // The handle is read again whenever the account changes (a sign-in, a sign-out)
    init {
        viewModelScope.launch {
            account.user.collect { user ->
                _handle.value = if (user == null) null else try {
                    market.myHandle()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                }
            }
        }
    }

    // Starts a join for a sheet about to open. ASK: the sheet opens. READY: the account is ready already, and the caller
    // goes straight on. FAILED: the account couldn't be read, so the sheet stays shut and the caller says so.
    suspend fun begin(changing: Boolean): JoinStart {
        val signedIn = account.uid != null
        var handle: String? = null
        var terms = 0
        var accepted = false
        if (signedIn) {
            try {
                handle = market.myHandle()
                terms = market.config().termsVersion
                accepted = termsAccepted(market.myTerms(), terms)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A joined person is not asked for a handle because the network failed. If this was the step after a
                // sign-in, the sheet is already open and shows the line.
                _state.update { it.copy(step = JoinStep.SIGN_IN, changing = changing, busy = false, error = CANT_REACH) }
                return JoinStart.FAILED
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
            rulesOutdated = rulesOutdated(terms),
            // Read for every start, so the rules are there whichever way the step gets to them later
            rules = if (signedIn) readRules() else "",
            joined = if (step == null) handle else null,
            hasHandle = handle != null,
        )
        return if (step != null) JoinStart.ASK else JoinStart.READY
    }

    // Reads the rules again when the step is the rules and the text isn't there (also the retry line's button)
    fun ensureRules() {
        val now = _state.value
        if (!rulesLoadNeeded(now.step, now.rules)) return
        viewModelScope.launch {
            val text = readRules()
            _state.update { it.copy(rules = text) }
        }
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
        // Rules newer than this app's can't be joined under from here, even by someone who agreed to them elsewhere
        val next = afterHandle(now.termsOk && !now.rulesOutdated)
        if (next == null) {
            join()
        } else {
            _state.update { it.copy(step = next, error = null, agreed = false) }
            ensureRules()
        }
    }

    // Joins with the handle as typed, agreeing to the rules this app shows (RULES_VERSION). A refusal goes back to the
    // step that can fix it.
    fun join() {
        val now = _state.value
        val handle = Handles.normalize(now.text) ?: return
        if (now.busy) return
        // Nobody agrees to rules they can't read, or to older ones than the market asks for
        if (now.step == JoinStep.RULES && !canAgree(now.rules, now.agreed, now.busy, now.rulesOutdated)) return
        _state.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                market.join(handle, RULES_VERSION)
                _handle.value = handle
                _state.update { it.copy(busy = false, step = null, joined = handle) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val functionsError = e as? FirebaseFunctionsException
                _state.update { refusal(it, e, functionsError?.code?.name, refusalReason(functionsError?.details)) }
                ensureRules()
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

    private fun refusal(now: JoinUi, e: Exception, code: String?, reason: String?): JoinUi = when (joinProblem(code, reason)) {
        JoinProblem.TAKEN -> now.copy(busy = false, step = JoinStep.HANDLE, error = HANDLE_TAKEN)
        JoinProblem.NOT_ALLOWED -> now.copy(busy = false, step = JoinStep.HANDLE, error = HANDLE_NOT_ALLOWED)
        // The market's rules are newer than this app's: the rules step says to update, with nothing to agree to
        JoinProblem.OLD_RULES -> now.copy(busy = false, step = JoinStep.RULES, agreed = false, termsOk = false, rulesOutdated = true, error = null)
        JoinProblem.OTHER -> now.copy(busy = false, error = if (marketError(e) == MarketError.Offline) CANT_REACH else JOIN_FAILED)
    }
}
