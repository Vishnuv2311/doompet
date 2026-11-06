package dev.vishnuv.realitycheck.ui

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
    val signInReady get() = account.signInReady

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    fun refresh() = shop.refresh()

    // activityContext: the sign-in sheet shows over the activity
    fun signIn(activityContext: Context) = viewModelScope.launch {
        runCatching { account.signIn(activityContext) }
            .onSuccess { shop.refresh() }
            .onFailure { _error.value = str(R.string.make_view_model_couldn_t_sign_in, it.message.orEmpty()).trim() }
    }

    fun signOut() = viewModelScope.launch { account.signOut() }

    fun buy(activity: Activity, pack: Pack) = shop.buy(activity, pack)

    fun dismiss() {
        _error.value = null
        shop.dismissMessage()
    }
}
