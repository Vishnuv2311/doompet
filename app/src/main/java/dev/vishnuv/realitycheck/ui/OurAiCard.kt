package dev.vishnuv.realitycheck.ui

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.hilt.navigation.compose.hiltViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.cloud.Account
import dev.vishnuv.realitycheck.cloud.Pack
import dev.vishnuv.realitycheck.cloud.Shop
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class OurAiViewModel @Inject constructor(private val account: Account, private val shop: Shop) : ViewModel() {
    val user = account.user
    val credits = account.credits.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val packs = shop.packs
    val shopMessage = shop.message
    val signInReady get() = account.signInReady

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    fun refresh() = shop.refresh()

    // activityContext: the sign-in sheet shows over the activity
    fun signIn(activityContext: Context) = viewModelScope.launch {
        runCatching { account.signIn(activityContext) }
            .onSuccess { shop.refresh() }
            .onFailure { _error.value = "Couldn't sign in. ${it.message.orEmpty()}".trim() }
    }

    fun signOut() = viewModelScope.launch { account.signOut() }

    fun buy(activity: Activity, pack: Pack) = shop.buy(activity, pack)

    fun dismiss() {
        _error.value = null
        shop.dismissMessage()
    }
}

// Our AI on the home screen: sign in, see credits, buy a pack
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OurAiCard(model: OurAiViewModel = hiltViewModel()) {
    val user by model.user.collectAsState()
    val credits by model.credits.collectAsState()
    val packs by model.packs.collectAsState()
    val error by model.error.collectAsState()
    val shopMessage by model.shopMessage.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(user?.uid) { if (user != null) model.refresh() }

    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Our AI", style = MaterialTheme.typography.titleMedium)
            val signedIn = user
            when {
                !model.signInReady -> Text("Our AI isn't available in this version yet.")
                signedIn == null -> {
                    Text("Let DoomPet's AI make every image from your photo, no other app needed. One scene costs one credit.")
                    Button(onClick = { model.signIn(context) }) { Text("Sign in with Google") }
                }
                else -> {
                    Text("${signedIn.email ?: "Signed in"} · ${credits ?: "…"} credits")
                    if (packs.isEmpty()) {
                        Text("Credit packs aren't on sale yet.")
                    } else {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            packs.forEach { pack ->
                                OutlinedButton(onClick = { (context as? Activity)?.let { model.buy(it, pack) } }) {
                                    Text("${pack.credits} credits · ${pack.price}")
                                }
                            }
                        }
                    }
                    TextButton(onClick = { model.signOut() }) { Text("Sign out") }
                }
            }
        }
    }
    (error ?: shopMessage)?.let { text ->
        AlertDialog(
            onDismissRequest = model::dismiss,
            confirmButton = { TextButton(onClick = model::dismiss) { Text("OK") } },
            text = { Text(text) },
        )
    }
}
