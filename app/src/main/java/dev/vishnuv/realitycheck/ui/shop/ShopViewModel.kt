package dev.vishnuv.realitycheck.ui.shop

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.cloud.Account
import dev.vishnuv.realitycheck.cloud.Pack
import dev.vishnuv.realitycheck.cloud.Shop
import dev.vishnuv.realitycheck.cloud.ShopNote
import dev.vishnuv.realitycheck.stats.ShopSource
import dev.vishnuv.realitycheck.stats.StatEvent
import dev.vishnuv.realitycheck.stats.Stats
import dev.vishnuv.realitycheck.ui.SignInOutcome
import dev.vishnuv.realitycheck.ui.trySignIn
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ShopViewModel @Inject constructor(private val shop: Shop, private val account: Account) : ViewModel() {
    // True from the start, so the first frame is the spinner and not the packs of an earlier open
    private val refreshing = MutableStateFlow(true)
    private var refresh: Job? = null

    // A tap on a price while Play's sheet is still coming up
    private var buying = false

    // The pack last tapped, for Try again after Play's flow failed
    private var lastPack: Pack? = null

    val packs = shop.packs

    val signInReady get() = account.signInReady

    // Shop.packsLoaded stays true once set, so a refresh would show the old packs and no spinner. This one is
    // false again while a refresh that open() started is running.
    val packsLoaded = combine(shop.packsLoaded, refreshing) { loaded, busy -> loaded && !busy }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // Why a purchase did nothing or what it did ("Sign in to buy credits.", "Added 5 credits"), shown in the sheet
    val message = shop.message

    // Loads the packs afresh (prices and what's on offer change), and redeems anything bought but not yet granted
    fun open() {
        shop.warmUp()
        if (refresh?.isActive == true) return
        refreshing.value = true
        refresh = viewModelScope.launch {
            try {
                shop.refresh().join()
            } finally {
                refreshing.value = false
            }
        }
    }

    fun opened(source: ShopSource) = Stats.log(StatEvent.ShopOpened(source))

    fun buy(activity: Activity, pack: Pack) {
        if (buying) return
        buying = true
        lastPack = pack
        shop.dismissMessage()
        Stats.log(StatEvent.BuyStarted(pack.productId))
        shop.buy(activity, pack)
        // Play's sheet takes a moment to cover the screen; a second tap in that time would start a second flow
        viewModelScope.launch {
            delay(BUY_GUARD_MS)
            buying = false
        }
    }

    fun buyAgain(activity: Activity) {
        lastPack?.let { buy(activity, it) }
    }

    // The sheet's own Sign in, for a tap on a price while signed out
    fun signIn(activityContext: Context) {
        viewModelScope.launch {
            when (account.trySignIn(activityContext)) {
                SignInOutcome.SIGNED_IN -> {
                    shop.dismissMessage()
                    open()
                }
                SignInOutcome.CLOSED -> Unit
                SignInOutcome.FAILED -> shop.show(ShopNote.SignInFailed)
            }
        }
    }

    fun sheetClosed() = shop.sheetClosed()

    fun sheetShown() = shop.sheetShown()

    fun sheetGone() = shop.sheetGone()

    private companion object {
        const val BUY_GUARD_MS = 1_000L
    }
}
