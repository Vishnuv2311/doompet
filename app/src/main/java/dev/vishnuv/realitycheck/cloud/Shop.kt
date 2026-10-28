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
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

// A credit pack as the shop shows it
data class Pack(val productId: String, val credits: Int, val price: String, internal val details: ProductDetails)

// Credit packs through Google Play (one-time, consumable). The server checks every purchase with Play
// and grants its credits; only then is it consumed so it can be bought again.
@Singleton
class Shop @Inject constructor(@ApplicationContext context: Context, private val account: Account) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener { result, purchases -> if (result.responseCode == BillingClient.BillingResponseCode.OK) redeem(purchases.orEmpty()) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()
    private val connecting = Mutex()

    private val _packs = MutableStateFlow<List<Pack>>(emptyList())
    // Empty until the packs exist in Play Console (and on phones without Play)
    val packs = _packs.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    fun dismissMessage() {
        _message.value = null
    }

    // Loads the packs and redeems anything bought but not yet granted (the app may have closed mid-way)
    fun refresh() = scope.launch {
        if (!connect()) return@launch
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            PRODUCTS.keys.map {
                QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.INAPP).build()
            },
        ).build()
        val details = suspendCancellableCoroutine { cont ->
            client.queryProductDetailsAsync(params) { _, result -> cont.resume(result.productDetailsList) }
        }
        _packs.value = details.mapNotNull { d ->
            val credits = PRODUCTS[d.productId] ?: return@mapNotNull null
            Pack(d.productId, credits, d.oneTimePurchaseOfferDetails?.formattedPrice ?: "", d)
        }.sortedBy { it.credits }
        val owned = suspendCancellableCoroutine { cont ->
            client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { _, list ->
                cont.resume(list)
            }
        }
        redeem(owned)
    }

    fun buy(activity: Activity, pack: Pack) {
        val uid = account.uid ?: return run { _message.value = "Sign in first" }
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
            val productId = purchase.products.firstOrNull { it in PRODUCTS } ?: continue
            runCatching {
                FirebaseFunctions.getInstance().getHttpsCallable("redeemPurchase")
                    .call(mapOf("productId" to productId, "purchaseToken" to purchase.purchaseToken)).await()
                // The server consumes it too; consuming here as well covers a failure there
                suspendCancellableCoroutine { cont ->
                    client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()) { _, _ -> cont.resume(Unit) }
                }
            }.onSuccess { _message.value = "Added ${PRODUCTS[productId]} credits" }
                .onFailure { _message.value = "Your purchase is safe; credits will be added next time you open DoomPet" }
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
        // Placeholder Play products until the real ones exist in Play Console: product id -> credits.
        // Must match PRODUCTS in functions/src/index.ts.
        val PRODUCTS = mapOf("credits_5" to 5, "credits_15" to 15, "credits_40" to 40)

        // SHA-256 of "doompet:" + uid in hex; must match accountTag in functions/src/tags.ts
        fun accountTag(uid: String): String =
            MessageDigest.getInstance("SHA-256").digest("doompet:$uid".toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
