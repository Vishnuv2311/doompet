package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.cloud.SubmissionState

// How a scene's own page asks to put it in the market (owner's picks, 2026-11-11, options site
// .agent/market-upload/site/ask.html): the pet asks in a bubble at most once a day, a Share button in the top bar
// offers the market first, and a chip under the name always says where the scene stands. Pure, so it is tested on
// the JVM.

// What one visit to a scene's page does about the market: the pet asks, the Share button shows its tip, or nothing
enum class VisitAsk { NONE, PET, TIP }

// The chip under the scene's name. ONLY_HERE: never sent, or taken out by its maker.
enum class MarketChip { ONLY_HERE, CHECKING, WAITING, LIVE, REFUSED, TAKEN_OUT }

// The chip for a scene, or null for none: until it is known to be one the user can send (not from the market), and
// until its submission has been read
fun marketChip(canSubmit: Boolean?, statusLoaded: Boolean, status: SubmissionState?, liveListing: String?): MarketChip? {
    if (canSubmit != true || !statusLoaded) return null
    return when (status?.status) {
        "checking" -> MarketChip.CHECKING
        "waiting", "approved" -> MarketChip.WAITING
        "live" -> MarketChip.LIVE
        "refused" -> MarketChip.REFUSED
        "removed" -> MarketChip.TAKEN_OUT
        else -> if (liveListing.isNullOrBlank()) MarketChip.ONLY_HERE else MarketChip.LIVE
    }
}

// The pet asks only about a scene that is only on the phone, and at most once a day across all scenes
fun marketAskDue(chip: MarketChip?, lastAskDay: String?, today: String): Boolean =
    chip == MarketChip.ONLY_HERE && lastAskDay != today

// The tip on the Share button shows once ever, for a scene only on the phone, and never over the pet's question
fun marketTipDue(chip: MarketChip?, tipShown: Boolean, asking: Boolean): Boolean =
    chip == MarketChip.ONLY_HERE && !tipShown && !asking
