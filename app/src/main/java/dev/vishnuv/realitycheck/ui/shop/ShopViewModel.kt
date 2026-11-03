package dev.vishnuv.realitycheck.ui.shop

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.cloud.Pack
import dev.vishnuv.realitycheck.cloud.Shop
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ShopViewModel @Inject constructor(private val shop: Shop) : ViewModel() {
    // True from the start, so the first frame is the spinner and not the packs of an earlier open
    private val refreshing = MutableStateFlow(true)
    private var refresh: Job? = null

    // A tap on a price while Play's sheet is still coming up
    private var buying = false

    val packs = shop.packs

    // Shop.packsLoaded stays true once set, so a refresh would show the old packs and no spinner. This one is
    // false again while a refresh that open() started is running.
    val packsLoaded = combine(shop.packsLoaded, refreshing) { loaded, busy -> loaded && !busy }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // Why a purchase did nothing or what it did ("Sign in first", "Added 5 credits"), shown in the sheet
    val message = shop.message

    // Loads the packs afresh (prices and what's on offer change), and redeems anything bought but not yet granted
    fun open() {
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

    fun buy(activity: Activity, pack: Pack) {
        if (buying) return
        buying = true
        shop.dismissMessage()
        shop.buy(activity, pack)
        // Play's sheet takes a moment to cover the screen; a second tap in that time would start a second flow
        viewModelScope.launch {
            delay(BUY_GUARD_MS)
            buying = false
        }
    }

    fun dismissMessage() = shop.dismissMessage()

    fun sheetShown() = shop.sheetShown()

    fun sheetGone() = shop.sheetGone()

    private companion object {
        const val BUY_GUARD_MS = 1_000L
    }
}
