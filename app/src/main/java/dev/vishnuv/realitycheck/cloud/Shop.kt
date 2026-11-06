package dev.vishnuv.realitycheck.cloud

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.google.firebase.functions.FirebaseFunctions
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

// A credit pack as the shop shows it. price is Play's formatted price; priceMicros and currencyCode give its rate a credit.
data class Pack(
    val productId: String,
    val credits: Int,
    val price: String,
    val priceMicros: Long,
    val currencyCode: String,
    internal val details: ProductDetails,
)

/** What the shop has to say after a tap or a purchase; ShopCopy has the words. */
sealed interface ShopNote {
    data class Added(val credits: Int) : ShopNote
    /** Buying needs an account. */
    data object SignIn : ShopNote
    /** The shop's own sign-in didn't work (closing the picker isn't this). */
    data object SignInFailed : ShopNote
    /** Paid, but the credits weren't granted yet; the next start redeems it. */
    data object Redeem : ShopNote
    /** Play holds the payment (cash, a slow bank); the credits come when it clears. */
    data object Pending : ShopNote
    /** Play's flow failed. Nothing was charged. */
    data object Failed : ShopNote
}

/** What Play's purchase answer means to the person (null: say nothing). Cancelling stays silent. */
fun purchaseNote(responseCode: Int, anyPending: Boolean): ShopNote? = when (responseCode) {
    BillingClient.BillingResponseCode.OK -> if (anyPending) ShopNote.Pending else null
    BillingClient.BillingResponseCode.USER_CANCELED -> null
    // Bought before and not consumed yet: the next refresh redeems it
    BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> ShopNote.Redeem
    else -> ShopNote.Failed
}

// Credit packs through Google Play (one-time, consumable). The server checks every purchase with Play
// and grants its credits; only then is it consumed so it can be bought again.
@Singleton
class Shop @Inject constructor(@ApplicationContext context: Context, private val account: Account) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener { result, purchases ->
            val list = purchases.orEmpty()
            purchaseNote(result.responseCode, list.any { it.purchaseState == Purchase.PurchaseState.PENDING })?.let { _message.value = it }
            if (result.responseCode == BillingClient.BillingResponseCode.OK) redeem(list)
        }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()
    private val connecting = Mutex()
    // Purchase tokens being redeemed now. A start, the Settings card and Play's listener can each ask at once;
    // the server grants a token only once anyway, this just saves the second call and its message.
    private val redeeming = mutableSetOf<String>()

    private val _packs = MutableStateFlow<List<Pack>>(emptyList())
    // Empty until the packs exist in Play Console (and on phones without Play)
    val packs = _packs.asStateFlow()

    private val _packsLoaded = MutableStateFlow(false)
    // True once a refresh has finished, with packs or without (no Play, no connection), so the shop can stop waiting
    val packsLoaded = _packsLoaded.asStateFlow()

    private val _message = MutableStateFlow<ShopNote?>(null)
    val message = _message.asStateFlow()

    fun dismissMessage() {
        _message.value = null
    }

    fun show(note: ShopNote) {
        _message.value = note
    }

    private val _sheets = MutableStateFlow(0)
    // How many packs sheets are open; a sheet shows the message itself, so the activity's dialog waits
    val sheets = _sheets.asStateFlow()

    fun sheetShown() = _sheets.update { it + 1 }

    fun sheetGone() = _sheets.update { maxOf(0, it - 1) }

    // Loads the packs and redeems anything bought but not yet granted (the app may have closed mid-way). The server says
    // which packs are on offer. Redeeming doesn't depend on that answer: what was paid for must still arrive.
    fun refresh() = scope.launch {
        try {
            if (!connect()) return@launch
            val offered = runCatching {
                parseOurAiOptions(FirebaseFunctions.getInstance().getHttpsCallable("ourAiOptions").call().await().getData() as Map<*, *>).packs
            }.getOrDefault(emptyList())
            _packs.value = if (offered.isEmpty()) emptyList() else playPacks(offered)
            val owned = suspendCancellableCoroutine { cont ->
                client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { _, list ->
                    cont.resume(list)
                }
            }
            redeem(owned)
        } finally {
            _packsLoaded.value = true
        }
    }

    // What Play sells of those. Play has the real price; a product not made in Play Console doesn't come back.
    private suspend fun playPacks(offered: List<OfferedPack>): List<Pack> {
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            offered.map {
                QueryProductDetailsParams.Product.newBuilder().setProductId(it.productId).setProductType(BillingClient.ProductType.INAPP).build()
            },
        ).build()
        val details = suspendCancellableCoroutine { cont ->
            client.queryProductDetailsAsync(params) { _, result -> cont.resume(result.productDetailsList) }
        }
        return details.mapNotNull { d ->
            val credits = offered.firstOrNull { it.productId == d.productId }?.credits ?: return@mapNotNull null
            // buy() passes no offer token, so a product without the plain one-time offer can't be bought as built
            val offer = d.oneTimePurchaseOfferDetails ?: return@mapNotNull null
            Pack(d.productId, credits, offer.formattedPrice, offer.priceAmountMicros, offer.priceCurrencyCode, d)
        }.sortedBy { it.credits }
    }

    fun buy(activity: Activity, pack: Pack) {
        val uid = account.uid ?: return run { _message.value = ShopNote.SignIn }
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(pack.details).build()))
            // Ties the purchase to this account; the server checks it before granting credits
            .setObfuscatedAccountId(accountTag(uid))
            .build()
        client.launchBillingFlow(activity, params)
    }

    private fun redeem(purchases: List<Purchase>) = scope.launch {
        for (purchase in purchases) {
            if (purchase.purchaseState != Purchase.PurchaseState.PURCHASED) continue
            val productId = purchase.products.firstOrNull() ?: continue
            // Only touched on the main thread (the scope's dispatcher)
            if (!redeeming.add(purchase.purchaseToken)) continue
            runCatching {
                val answer = FirebaseFunctions.getInstance().getHttpsCallable("redeemPurchase")
                    .call(mapOf("productId" to productId, "purchaseToken" to purchase.purchaseToken)).await()
                // The server consumes it too; consuming here as well covers a failure there
                suspendCancellableCoroutine { cont ->
                    client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()) { _, _ -> cont.resume(Unit) }
                }
                ((answer.getData() as Map<*, *>)["granted"] as? Number)?.toInt() ?: 0
            }.onSuccess { granted -> if (granted > 0) _message.value = ShopNote.Added(granted) }
                .onFailure { _message.value = ShopNote.Redeem }
            redeeming.remove(purchase.purchaseToken)
        }
    }

    private suspend fun connect(): Boolean = connecting.withLock {
        if (client.isReady) return true
        suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                }

                override fun onBillingServiceDisconnected() {
                    if (cont.isActive) cont.resume(false)
                }
            })
        }
    }

    companion object {
        // SHA-256 of "doompet:" + uid in hex; must match accountTag in functions/src/tags.ts
        fun accountTag(uid: String): String =
            MessageDigest.getInstance("SHA-256").digest("doompet:$uid".toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
