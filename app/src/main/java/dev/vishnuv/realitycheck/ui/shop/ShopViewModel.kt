package dev.vishnuv.realitycheck.ui.shop

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.vishnuv.realitycheck.cloud.Pack
import dev.vishnuv.realitycheck.cloud.Shop
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class ShopViewModel @Inject constructor(private val shop: Shop) : ViewModel() {
    private val refreshing = MutableStateFlow(false)

    val packs = shop.packs

    // Shop.packsLoaded stays true once set, so a refresh would show the old packs and no spinner. This one is
    // false again while a refresh that open() started is running.
    val packsLoaded = combine(shop.packsLoaded, refreshing) { loaded, busy -> loaded && !busy }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // Loads the packs afresh (prices and what's on offer change), and redeems anything bought but not yet granted
    fun open() {
        if (refreshing.value) return
        refreshing.value = true
        viewModelScope.launch {
            try {
                shop.refresh().join()
            } finally {
                refreshing.value = false
            }
        }
    }

    fun buy(activity: Activity, pack: Pack) = shop.buy(activity, pack)
}
