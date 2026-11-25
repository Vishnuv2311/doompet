package dev.vishnuv.realitycheck.reel

// Fingerprints for reels told apart only by their page (ReelScreen.page). A read that finds a different page than the
// last one is a new reel; reads of the same page (a pause, an opened caption, a playing video, leaving the app and
// coming back) keep its fingerprint, so ReelCounter counts it once. A swipe back lands on another page, so it counts
// again. The fingerprint holds the time it was made, so one made after a restart is never one counted before it.
// Reader thread only.
class PageVisits {
    private var last: Pair<String, Any>? = null
    private var fingerprint: String? = null

    fun fingerprint(packageName: String, page: Any, now: Long): String {
        val seen = packageName to page
        val kept = fingerprint
        if (seen == last && kept != null) return kept
        last = seen
        return "page@$now".also { fingerprint = it }
    }
}
