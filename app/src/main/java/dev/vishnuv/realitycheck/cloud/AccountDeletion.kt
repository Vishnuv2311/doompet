package dev.vishnuv.realitycheck.cloud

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

const val DELETE_FAILED = "Couldn't delete the account. Check the connection and try again."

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
        credits == null || credits <= 0 -> "Unused credits go, and don't come back."
        credits == 1 -> "Your 1 credit goes, and doesn't come back."
        else -> "Your $credits credits go, and don't come back."
    },
    "The server's copies of your Our AI scenes are deleted, and a scene still being made stops.",
    "You're signed out.",
    "Scenes on this phone stay, but can't be fixed any more.",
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
        override suspend fun signOut() = account.signOut()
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
