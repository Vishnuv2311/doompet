package dev.vishnuv.realitycheck.health

/**
 * Whether DoomPet is still watching, as the daily check sees it. Android turns accessibility services off after
 * some updates and force stops, and some phones (Xiaomi, Oppo, Vivo, Realme) stop them to save power, leaving
 * them listed as on but not running. The user sees nothing: the pet just stops getting hit.
 *
 * [enabled]: listed in Android's enabled accessibility services. [watchedToday]/[watchedYesterday]: a watch_days
 * row, which the service writes on connect and at the first app switch of each day, so a running service on a
 * phone that was used has one.
 */
data class TrackingFacts(
    val onboarded: Boolean,
    val everConnected: Boolean,
    val enabled: Boolean,
    val watchedToday: Boolean,
    val watchedYesterday: Boolean,
)

enum class TrackingState {
    // Watching, or never set up (nothing to say to someone who never turned it on)
    FINE,

    // Switched off in Android's settings
    OFF,

    // Listed as on, but hasn't run today or yesterday: Android stopped it
    STALLED,
}

fun trackingState(f: TrackingFacts): TrackingState = when {
    !f.onboarded || !f.everConnected -> TrackingState.FINE
    !f.enabled -> TrackingState.OFF
    !f.watchedToday && !f.watchedYesterday -> TrackingState.STALLED
    else -> TrackingState.FINE
}

/**
 * The warning's own pace: once every [GAP_DAYS] days at most, and [MAX_IN_A_ROW] times before giving up until
 * tracking comes back (someone who turned it off on purpose shouldn't be nagged forever).
 */
data class WarnLog(val lastDay: Long? = null, val inARow: Int = 0) {
    fun shouldWarn(state: TrackingState, today: Long): Boolean =
        state != TrackingState.FINE && inARow < MAX_IN_A_ROW && (lastDay == null || today - lastDay >= GAP_DAYS)

    fun warned(today: Long) = WarnLog(today, inARow + 1)

    companion object {
        const val GAP_DAYS = 2
        const val MAX_IN_A_ROW = 3
        val RESET = WarnLog()
    }
}
