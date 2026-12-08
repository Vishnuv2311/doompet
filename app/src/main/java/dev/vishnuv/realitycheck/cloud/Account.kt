package dev.vishnuv.realitycheck.cloud

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats

// How long the credits listener waits before starting again after this many failures in a row: 1 s, doubling, at most 30 s
internal fun creditsRetryDelayMs(failures: Int): Long = minOf(30_000L, 1_000L shl failures.coerceIn(0, 5))

// The signed-in account (Google Sign-In only) and its Our AI credits. Credits are kept by the server;
// the app only reads them.
@Singleton
class Account @Inject constructor(@ApplicationContext private val context: Context) {
    private val auth = FirebaseAuth.getInstance()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val user: StateFlow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.stateIn(scope, SharingStarted.Eagerly, auth.currentUser)

    private val prefs = context.getSharedPreferences("account", Context.MODE_PRIVATE)

    init {
        // A save that failed (offline at sign-in) is retried on the next start; one already saved isn't rewritten
        scope.launch {
            user.filterNotNull().collect {
                runCatching { savePushToken(FirebaseMessaging.getInstance().token.await()) }
            }
        }
    }

    // null while signed out. A listener that fails (a permission error while the sign-in refreshes, the server dropping it) is started again after a wait,
    // and nothing is emitted for the failure, so the last balance stays rather than reading as 0.
    @OptIn(ExperimentalCoroutinesApi::class)
    val credits: Flow<Int?> = user.flatMapLatest { user ->
        if (user == null) flowOf(null)
        else {
            // Failures in a row; a snapshot that arrives starts the waits over
            var failures = 0
            userDoc(user.uid).snapshots()
                .map { (it.getLong("credits") ?: 0L).toInt() }
                .onEach { failures = 0 }
                .retryWhen { _, _ ->
                    delay(creditsRetryDelayMs(failures++))
                    true
                }
        }
    }

    // Whether this account's free first scene is spent (the server keeps the job that spent it); null while signed
    // out or not yet known. Firestore shares one listener between this and credits, as they watch the same document.
    @OptIn(ExperimentalCoroutinesApi::class)
    val freeSceneUsed: Flow<Boolean?> = user.flatMapLatest { user ->
        if (user == null) flowOf(null)
        else {
            var failures = 0
            userDoc(user.uid).snapshots()
                .map<_, Boolean?> { it.getString("freeSceneJob") != null }
                .onEach { failures = 0 }
                .retryWhen { _, _ ->
                    delay(creditsRetryDelayMs(failures++))
                    true
                }
        }
    }

    // The OAuth web client id the google-services plugin writes once Google sign-in is turned on for the
    // Firebase project; looked up by name so the app builds before that
    private val webClientId: String? =
        context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
            .takeIf { it != 0 }?.let(context::getString)

    val signInReady: Boolean get() = webClientId != null

    val uid: String? get() = auth.currentUser?.uid

    // activityContext: Credential Manager shows its sheet over an activity
    suspend fun signIn(activityContext: Context) {
        val clientId = webClientId ?: error("Google sign-in isn't set up yet")
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
            .build()
        val result = CredentialManager.create(activityContext).getCredential(activityContext, request)
        val idToken = GoogleIdTokenCredential.createFrom(result.credential.data).idToken
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        Stats.log(StatEvent.SignedIn)
    }

    // [forgetPush]: empty the account's push token first, so its job and market pushes stop reaching this phone (the rules
    // let the app write only a string there, and the server skips an empty one). Not after deleting the account: its
    // document is gone by then, and the write would make it again. Offline, the write waits in Firestore's queue under
    // this account; signing out doesn't wait for it longer than FORGET_PUSH_MS.
    suspend fun signOut(forgetPush: Boolean = true) {
        val uid = uid
        if (forgetPush && uid != null) {
            // So signing in to this account again saves the token again
            prefs.edit().remove(SAVED_TOKEN).apply()
            withTimeoutOrNull(FORGET_PUSH_MS) {
                runCatching { userDoc(uid).set(mapOf("fcmToken" to ""), SetOptions.merge()).await() }
            }
        }
        auth.signOut()
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }

    // Deletes this account on the server: everything under it except purchase records, then the sign-in itself.
    // Safe to call again after a failure. Waits as long as the function may run (its timeoutSeconds).
    suspend fun callDeleteAccount() {
        FirebaseFunctions.getInstance().getHttpsCallable("deleteAccount").withTimeout(DELETE_TIMEOUT_S, TimeUnit.SECONDS).call().await()
    }

    // Where Our AI sends "your images are ready"
    suspend fun savePushToken(token: String) {
        val uid = uid ?: return
        val saved = "$uid:$token"
        if (prefs.getString(SAVED_TOKEN, null) == saved) return
        userDoc(uid).set(mapOf("fcmToken" to token), SetOptions.merge()).await()
        prefs.edit().putString(SAVED_TOKEN, saved).apply()
    }

    private fun userDoc(uid: String) = FirebaseFirestore.getInstance().collection("users").document(uid)

    private companion object {
        const val SAVED_TOKEN = "saved_token"
        const val FORGET_PUSH_MS = 5_000L
        // deleteAccount's timeoutSeconds in functions/src/index.ts
        const val DELETE_TIMEOUT_S = 300L
    }
}
