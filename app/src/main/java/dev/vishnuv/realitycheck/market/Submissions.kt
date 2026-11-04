package dev.vishnuv.realitycheck.market

private val IN_PROGRESS = setOf("checking", "waiting", "approved")

// Whether a retry of "submit this scene" may use the submission id it already has. The server keeps the first
// upload of an id and can't take another, so a pack that has changed since (a redo) needs a new id. For the same
// pack: reuse when the server has no record (the upload or the call got lost, or it can't be read) or the
// submission is still going. One that ended, or is live, starts again with a new id.
fun reuseSubmission(status: String?, sameRevision: Boolean): Boolean =
    sameRevision && (status == null || status in IN_PROGRESS)

// How long to wait before listening for a submission again after the listener failed: 2 s, 5 s, then doubling to 30 s
fun submissionRetryMs(attempt: Int): Long = when {
    attempt <= 0 -> 2_000L
    attempt == 1 -> 5_000L
    else -> minOf(30_000L, 5_000L shl minOf(attempt - 1, 4))
}
