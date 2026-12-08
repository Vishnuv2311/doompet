package dev.vishnuv.realitycheck.ui.shop

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.cloud.ShopNote
import dev.vishnuv.realitycheck.util.Txt
import dev.vishnuv.realitycheck.util.plural
import dev.vishnuv.realitycheck.util.txt

// What the shop sheet says (words in strings_shop.xml). Prices and packs never appear here: they come from the
// server and Play.

// A way to get the scene without buying: fewer frames that the balance covers, or the free Your AI path
sealed interface FreeRoute {
    data class FewerFrames(val frames: Int, val price: Int) : FreeRoute
    data object YourAi : FreeRoute
}

private fun credits(n: Int) = plural(R.plurals.shop_credits, n)

// need is null when Settings opens the shop without a price to meet
fun shopTitle(need: Int?, have: Int?): Txt = when {
    need == null -> txt(R.string.shop_buy_credits)
    have == null -> txt(R.string.shop_you_need, credits(need))
    else -> txt(R.string.shop_you_need_you_have, credits(need), have)
}

fun shopLine(need: Int?, have: Int?): Txt {
    if (need != null) return txt(R.string.shop_one_time_packs)
    val free = txt(R.string.shop_free_line)
    return if (have == null) free else txt(R.string.shop_you_have, credits(have), free)
}

// Title and second line of a route row
fun routeText(route: FreeRoute): Pair<Txt, Txt> = when (route) {
    is FreeRoute.FewerFrames -> plural(R.plurals.shop_make_it_with_frames, route.frames) to
        if (route.price == 0) txt(R.string.make_copy_free) else txt(R.string.shop_which_you_have, credits(route.price))
    FreeRoute.YourAi -> txt(R.string.shop_make_it_free) to txt(R.string.shop_any_ai)
}

/** The full-width button under the packs after a purchase: close the sheet, or start what the screen was about to. */
enum class ShopButton { DONE, GO }

/** What the sheet draws, before, during and after a purchase. */
data class ShopView(
    /** The title is the balance, rolling, with a "+[chip]" pill. */
    val bigBalance: Boolean,
    val chip: Int?,
    /** The product whose price shows a spinner. */
    val spinnerOn: String?,
    /** The product whose price became a tick. */
    val tickOn: String?,
    /** Prices take taps. */
    val pricesOn: Boolean,
    /** Null: no button. */
    val button: ShopButton?,
    /** The balance to show with [bigBalance]. */
    val balance: Int? = null,
) {
    /** Where the number rolls from: the balance before this purchase. */
    val from: Int? get() = if (balance != null && chip != null) balance - chip else null
}

// "Or without buying" goes once a purchase covered the price; while still short, fewer frames may fit now
fun showsRoutes(view: ShopView): Boolean = !view.bigBalance

// While adding: a spinner on the bought pack and no other price to tap. Once added and the balance covers what's needed
// (always, with no price): the balance big, a tick on that pack, and Done or the screen's own button. Added but still
// short: the sheet as before, with Done. Covered with no purchase (the balance loaded late, a refund came): the
// screen's own button, so there's a way forward. The balance after a purchase is the newer of the account's and the
// server's answer, since the account's copy can lag. canGo: the screen gave its own start.
fun shopView(need: Int?, have: Int?, note: ShopNote?, canGo: Boolean): ShopView {
    fun covers(balance: Int?) = balance != null && (need == null || balance >= need)
    val go = if (canGo) ShopButton.GO else ShopButton.DONE
    return when (note) {
        is ShopNote.Adding -> ShopView(false, null, note.productId, null, false, null)
        is ShopNote.Added -> {
            val balance = listOfNotNull(have, note.balance).maxOrNull()
            if (covers(balance)) ShopView(true, note.credits, null, note.productId, true, if (need != null) go else ShopButton.DONE, balance)
            else ShopView(false, null, null, null, true, ShopButton.DONE, balance)
        }
        else -> ShopView(false, null, null, null, true, if (need != null && covers(have)) go else null)
    }
}

// What the shop says after a tap or a purchase, in the sheet or in the pill
fun shopNoteText(note: ShopNote): Txt = when (note) {
    is ShopNote.Added -> txt(R.string.shop_added_credits, note.credits)
    is ShopNote.Adding -> txt(R.string.shop_adding_credits)
    ShopNote.SignIn -> txt(R.string.shop_sign_in_to_buy)
    ShopNote.SignInFailed -> txt(R.string.account_couldnt_sign_in)
    ShopNote.Redeem -> txt(R.string.shop_paid_credits_later)
    ShopNote.Pending -> txt(R.string.shop_payment_pending)
    ShopNote.Failed -> txt(R.string.shop_payment_failed)
}

/** A good outcome, or one on its way, reads as plain words; the rest get the problem mark. */
fun isProblem(note: ShopNote): Boolean = note !is ShopNote.Added && note !is ShopNote.Adding

/** The button the sheet offers with a note, if any. */
enum class ShopNoteAction { SIGN_IN, BUY_AGAIN }

fun shopNoteAction(note: ShopNote): ShopNoteAction? = when (note) {
    ShopNote.SignIn, ShopNote.SignInFailed -> ShopNoteAction.SIGN_IN
    ShopNote.Failed -> ShopNoteAction.BUY_AGAIN
    else -> null
}
