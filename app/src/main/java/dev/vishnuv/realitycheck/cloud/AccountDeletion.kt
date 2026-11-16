package dev.vishnuv.realitycheck.cloud

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Deleting the account from the phone: the server deletes everything under it but purchase records, then this phone
// forgets which scenes it made (they can't be fixed any more) and what it sent to the market, and signs out. The
// scenes themselves stay.

sealed interface DeleteState {
    data object Idle : DeleteState
    data object Working : DeleteState
    data class Failed(val message: String) : DeleteState
    data object Done : DeleteState
}

interface DeleteSteps {
    suspend fun callServer()
    suspend fun forgetLocal()
    suspend fun signOut()
}

val DELETE_FAILED: String get() = str(R.string.account_deletion_couldn_t_delete_the_account)

// Nothing local changes until the server is done, so a failure leaves the user signed in to try again. After it,
// a local failure mustn't keep them signed in to an account that's gone.
suspend fun runDeletion(steps: DeleteSteps): DeleteState {
    try {
        steps.callServer()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        return DeleteState.Failed(DELETE_FAILED)
    }
    runCatching { steps.forgetLocal() }
    steps.signOut()
    return DeleteState.Done
}

// What the confirm dialog says goes. credits: null while unknown.
fun deleteAccountLines(credits: Int?): List<String> = listOf(
    when {
        credits == null || credits <= 0 -> str(R.string.account_deletion_unused_credits_go_and_don)
        credits == 1 -> str(R.string.account_deletion_your_1_credit_goes_and)
        else -> str(R.string.account_deletion_your_credits_go_and_don, credits)
    },
    str(R.string.account_deletion_the_server_s_copies_of),
    str(R.string.account_deletion_you_re_signed_out),
    str(R.string.account_deletion_scenes_on_this_phone_stay),
)

// Runs the deletion in its own scope, as Account does, so leaving Settings mid-call doesn't cancel it
@Singleton
class AccountDeleter @Inject constructor(private val account: Account, private val ourAi: OurAi, private val market: Market) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow<DeleteState>(DeleteState.Idle)
    val state: StateFlow<DeleteState> = _state.asStateFlow()

    private val steps = object : DeleteSteps {
        override suspend fun callServer() = account.callDeleteAccount()
        override suspend fun forgetLocal() = withContext(Dispatchers.IO) {
            // The market's account links first: they don't wait on a fetch
            market.forgetAccount()
            ourAi.forgetAccount()
        }
        // The server has deleted the account's document; emptying its push token would write it again
        override suspend fun signOut() = account.signOut(forgetPush = false)
    }

    init {
        // Done (or Failed) belongs to the account it was about: the next sign-in starts from Idle
        scope.launch { account.user.collect { if (it != null) reset() } }
    }

    fun start() {
        val now = _state.value
        if (now == DeleteState.Working || !_state.compareAndSet(now, DeleteState.Working)) return
        scope.launch { _state.value = runDeletion(steps) }
    }

    fun reset() {
        val now = _state.value
        if (now != DeleteState.Working) _state.compareAndSet(now, DeleteState.Idle)
    }
}
