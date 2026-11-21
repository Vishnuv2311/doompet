package dev.vishnuv.realitycheck.util

/** The reel service as the user should hear about it. */
enum class Watch {
    /** Listed in Android's settings and connected: reels are counted. */
    ON,

    /** Not listed: never turned on, or turned off. */
    OFF,

    /** Listed, so Android's settings say on, but the service isn't connected. */
    STOPPED,
}

fun watchOf(listed: Boolean, running: Boolean): Watch = when {
    !listed -> Watch.OFF
    running -> Watch.ON
    else -> Watch.STOPPED
}

/**
 * A stopped read is read once more after [wait]: on a cold start, or back from Settings, Android may not have connected
 * the service yet, and saying "stopped" in that moment would be wrong.
 */
suspend fun settleWatch(read: () -> Watch, wait: suspend () -> Unit): Watch {
    val first = read()
    if (first != Watch.STOPPED) return first
    wait()
    return read()
}

/** How long Android gets to connect the service: a few seconds from the process's start, else a moment (Scrolless's). */
fun bindGraceMs(processAgeMs: Long): Long = maxOf(SERVICE_BIND_GRACE_MS, COLD_START_BIND_GRACE_MS - processAgeMs)

private const val SERVICE_BIND_GRACE_MS = 1_500L
private const val COLD_START_BIND_GRACE_MS = 5_000L
