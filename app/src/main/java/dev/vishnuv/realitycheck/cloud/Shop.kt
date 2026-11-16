package dev.vishnuv.realitycheck.cloud

import android.app.Activity
import android.content.Context
import android.os.SystemClock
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
import com.google.firebase.functions.FirebaseFunctionsException
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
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
    /** Paid; the server is adding the credits. Set only by Play's answer to a purchase made now, never by a start or return redeem. */
    data class Adding(val productId: String) : ShopNote
    /** [balance] is the server's balance right after the grant (null: it didn't say), ahead of the account's own copy. */
    data class Added(val credits: Int, val productId: String, val balance: Int? = null) : ShopNote
    /** Buying needs an account. */
    data object SignIn : ShopNote
    /** The shop's own sign-in didn't work (closing the picker isn't this). */
    data object SignInFailed : ShopNote
    /** Paid, but the credits weren't granted yet; it's tried again soon, when the app comes back and at the next start. */
    data object Redeem : ShopNote
    /** Play holds the payment (cash, a slow bank); the credits come when it clears. */
    data object Pending : ShopNote
    /** Play's flow failed. Nothing was charged. */
    data object Failed : ShopNote
}

/**
 * What Play's purchase answer means to the person (null: say nothing). Cancelling stays silent. [bought] is the product
 * of the purchase that went through, which the server is now adding.
 */
fun purchaseNote(responseCode: Int, anyPending: Boolean, bought: String?): ShopNote? = when (responseCode) {
    BillingClient.BillingResponseCode.OK -> if (anyPending) ShopNote.Pending else bought?.let(ShopNote::Adding)
    BillingClient.BillingResponseCode.USER_CANCELED -> null
    // Bought before and not consumed yet: the shop redeems it at once
    BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> ShopNote.Redeem
    else -> ShopNote.Failed
}

// A redeem of productId that ended without saying anything (granted before, or signed out mid-way) takes its own
// "adding" away, so the spinner can't stay; any other note stays
internal fun clearAdding(note: ShopNote?, productId: String): ShopNote? = if (note == ShopNote.Adding(productId)) null else note

// The note once the server has answered for a purchase: what it added now, or, when it had added it on an earlier try
// whose answer never arrived (granted 0), no more "credits on the way", because they're in
internal fun noteAfterAnswer(note: ShopNote?, granted: Int, productId: String, balance: Int?): ShopNote? = when {
    granted > 0 -> ShopNote.Added(granted, productId, balance)
    note == ShopNote.Redeem -> null
    else -> note
}

// What a closing sheet leaves behind: "adding" stays, so a sheet opened again (or rebuilt after turning the phone)
// still shows the purchase on its way; the pill never says it. Anything else was seen and goes.
internal fun noteAfterClose(note: ShopNote?): ShopNote? = note as? ShopNote.Adding

// How long to wait before trying a failed redeem again in this session (the attempt that failed, from 0); null: stop
// trying until the app comes back or starts again
internal fun redeemRetryDelayMs(failed: Int): Long? = REDEEM_RETRY_MS.getOrNull(failed)

private val REDEEM_RETRY_MS = listOf(5_000L, 20_000L, 60_000L)

// Whether trying a redeem again could help. The server's refusals (not this account's purchase, unknown product, not
// paid yet, signed out) answer the same until something else changes; anything else (offline, a timeout) may pass.
internal fun redeemRetryable(functionsCode: String?): Boolean =
    functionsCode !in setOf("INVALID_ARGUMENT", "PERMISSION_DENIED", "FAILED_PRECONDITION", "UNAUTHENTICATED")

// Whether the account signed in now ([uid]) may redeem a purchase Play holds with this tag; buy() tags each purchase
// with accountTag. One another account made on this phone is refused by the server as not this account's, so it isn't
// sent: it waits for that account to sign in here again. One without a tag (none comes from buy()) is the server's to judge.
internal fun mayRedeem(tag: String?, uid: String?): Boolean = tag == null || (uid != null && tag == Shop.accountTag(uid))

// When the only purchases waiting are another account's, nothing is on its way to this one: "credits on the way" goes
internal fun noteWithoutOthers(note: ShopNote?): ShopNote? = if (note == ShopNote.Redeem) null else note

// The app coming back looks for unredeemed purchases at most this often
internal const val RETURN_CHECK_MS = 60_000L

// Opening the shop wakes the server at most this often; an idle server stays up longer than this
internal const val WARM_EVERY_MS = 5 * 60_000L

// Whether opening the shop now should wake the server ([lastAt] null: not woken in this run)
internal fun warmDue(lastAt: Long?, now: Long): Boolean = lastAt == null || now - lastAt >= WARM_EVERY_MS

// Credit packs through Google Play (one-time, consumable). The server checks every purchase with Play
// and grants its credits; only then is it consumed so it can be bought again.
@Singleton
class Shop @Inject constructor(@ApplicationContext context: Context, private val account: Account) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener { result, purchases ->
            val list = purchases.orEmpty()
            val bought = list.firstOrNull { it.purchaseState == Purchase.PurchaseState.PURCHASED }?.products?.firstOrNull()
            purchaseNote(result.responseCode, list.any { it.purchaseState == Purchase.PurchaseState.PENDING }, bought)?.let { _message.value = it }
            if (result.responseCode == BillingClient.BillingResponseCode.OK) redeem(list)
            // Bought before and still not granted: redeem it now, not only at the next start
            if (result.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) scope.launch { redeemOwned() }
        }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()
    private val connecting = Mutex()
    // Purchase tokens being redeemed now. A start, the Settings card and Play's listener can each ask at once;
    // the server grants a token only once anyway, this just saves the second call and its message.
    private val redeeming = mutableSetOf<String>()
    // When owned purchases were last looked up (elapsedRealtime), to space the checks made when the app comes back.
    // Only touched on the main thread.
    private var ownedCheckedAt = Long.MIN_VALUE
    // Purchases whose "credits come later" note was shown in this run, so a try on each return doesn't say it again
    private val toldLater = mutableSetOf<String>()
    // When the server was last woken (elapsedRealtime). Only touched on the main thread.
    private var warmedAt: Long? = null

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

    // A packs sheet closed: its note goes, except a purchase still being added (noteAfterClose)
    fun sheetClosed() = _message.update(::noteAfterClose)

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
            redeemOwned()
        } finally {
            _packsLoaded.value = true
        }
    }

    // The app came back to the front. The process can live for days (the reel service keeps it), so a purchase whose
    // redeem failed is tried again here, not only at a start; Play refunds one that isn't acknowledged in 3 days.
    // Spaced to once a minute, and only while signed in. Call on the main thread.
    fun onReturn() {
        if (account.uid == null) return
        val now = SystemClock.elapsedRealtime()
        if (ownedCheckedAt != Long.MIN_VALUE && now - ownedCheckedAt < RETURN_CHECK_MS) return
        ownedCheckedAt = now
        scope.launch { redeemOwned() }
    }

    // The shop opened, so a purchase may follow: wakes redeemPurchase now, because a cold server takes about 13 s to
    // grant and a warm one about 2. Signed in only (it needs an account), at most every WARM_EVERY_MS; the answer and
    // any failure are ignored. Call on the main thread.
    fun warmUp() {
        if (account.uid == null) return
        val now = SystemClock.elapsedRealtime()
        if (!warmDue(warmedAt, now)) return
        warmedAt = now
        scope.launch {
            runCatching { FirebaseFunctions.getInstance().getHttpsCallable("redeemPurchase").call(mapOf("warm" to true)).await() }
        }
    }

    // Redeems what Play says is bought and not yet consumed
    private suspend fun redeemOwned() {
        ownedCheckedAt = SystemClock.elapsedRealtime()
        if (!connect()) return
        val owned = suspendCancellableCoroutine { cont ->
            client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { _, list ->
                cont.resume(list)
            }
        }
        redeem(owned)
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

    // Each purchase is redeemed on its own, so one waiting to try again doesn't hold up the next
    private fun redeem(purchases: List<Purchase>) = scope.launch {
        val paid = purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        val (mine, others) = paid.partition { mayRedeem(it.accountIdentifiers?.obfuscatedAccountId, account.uid) }
        if (mine.isEmpty() && others.isNotEmpty()) _message.update(::noteWithoutOthers)
        for (purchase in mine) {
            val productId = purchase.products.firstOrNull() ?: continue
            // Only touched on the main thread (the scope's dispatcher). The token stays in it through the retries, so
            // a start or a return meanwhile doesn't redeem it a second time.
            if (!redeeming.add(purchase.purchaseToken)) continue
            launch {
                try {
                    var failed = 0
                    while (true) {
                        val result = runCatching { redeemOne(productId, purchase.purchaseToken) }
                        val answer = result.getOrNull()
                        if (answer != null) {
                            _message.update { noteAfterAnswer(it, answer.granted, productId, answer.balance) }
                            break
                        }
                        val error = result.exceptionOrNull()
                        if (error is CancellationException) throw error
                        // Said once a run; a later try that works replaces it with what was added
                        if (toldLater.add(purchase.purchaseToken)) _message.value = ShopNote.Redeem
                        val wait = redeemRetryDelayMs(failed)
                            ?.takeIf { redeemRetryable((error as? FirebaseFunctionsException)?.code?.name) }
                            ?: break
                        failed++
                        delay(wait)
                        if (account.uid == null) break
                    }
                } finally {
                    redeeming.remove(purchase.purchaseToken)
                    _message.update { clearAdding(it, productId) }
                }
            }
        }
    }

    private class Redeemed(val granted: Int, val balance: Int?)

    // Asks the server to grant one purchase's credits: how many it granted now (0: granted before), and the balance
    // after, which can arrive before the account's own copy does
    private suspend fun redeemOne(productId: String, purchaseToken: String): Redeemed {
        val answer = FirebaseFunctions.getInstance().getHttpsCallable("redeemPurchase")
            .call(mapOf("productId" to productId, "purchaseToken" to purchaseToken)).await()
        // The server consumes it too; consuming here as well covers a failure there
        suspendCancellableCoroutine { cont ->
            client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(purchaseToken).build()) { _, _ -> cont.resume(Unit) }
        }
        val data = answer.getData() as Map<*, *>
        return Redeemed((data["granted"] as? Number)?.toInt() ?: 0, (data["credits"] as? Number)?.toInt())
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
