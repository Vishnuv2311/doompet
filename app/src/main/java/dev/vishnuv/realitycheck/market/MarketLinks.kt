package dev.vishnuv.realitycheck.market

import dev.vishnuv.realitycheck.R
import dev.vishnuv.realitycheck.util.str
import dev.vishnuv.realitycheck.cloud.KeyValues

// The scene a remake came from, to credit it
data class RemixSource(val listingId: String, val name: String, val handle: String)

// What a remake's scene page says under its name
val RemixSource.credit: String get() = str(R.string.market_links_idea_from_by, name, handle)

fun Listing.asSource() = RemixSource(id, name, handle)

// How this phone's scenes tie to the market: which listing and revision a local scene was installed from, which
// submission it was sent in, which scene it is a remake of, and whether it was made here. Like SceneLinks, it only
// remembers; a deleted scene calls forget.
class MarketLinks(private val values: KeyValues) {
    fun installed(listingId: String, revision: Int) = values[INSTALLED + listingId + ":" + revision] as? String

    fun recordInstall(localId: String, listingId: String, revision: Int) {
        values.put(INSTALLED + listingId + ":" + revision, localId)
        values.put(LISTING + localId, listingId)
    }

    fun listingFor(localId: String) = values[LISTING + localId] as? String

    // Stored as "id" or "id\nrevision": the revision of the pack that was submitted. An older record has no revision.
    fun submissionFor(localId: String) = (values[SUBMISSION + localId] as? String)?.substringBefore('\n')
    fun submittedRevision(localId: String) = (values[SUBMISSION + localId] as? String)?.substringAfter('\n', "")?.toIntOrNull()
    fun recordSubmission(localId: String, submissionId: String, revision: Int? = null) =
        values.put(SUBMISSION + localId, if (revision == null) submissionId else "$submissionId\n$revision")

    // The local scene a submission was sent for (a push names only the submission); null when this phone has none
    fun localIdForSubmission(submissionId: String): String? =
        values.keys().firstOrNull { it.startsWith(SUBMISSION) && submissionFor(it.removePrefix(SUBMISSION)) == submissionId }
            ?.removePrefix(SUBMISSION)

    // The listing of this scene that is live now. Kept apart from the latest submission: a new revision being checked
    // or refused leaves the earlier listing live, and the next submit still replaces it.
    fun liveListing(localId: String) = values[LIVE + localId] as? String
    fun recordLiveListing(localId: String, listingId: String) = values.put(LIVE + localId, listingId)
    fun clearLiveListing(localId: String) = values.remove(LIVE + localId)

    fun sourceOf(localId: String) = decode(values[SOURCE + localId])
    fun recordSource(localId: String, source: RemixSource) = values.put(SOURCE + localId, encode(source))

    // A remake that is still being made has a job and no scene yet
    fun recordJobSource(jobId: String, source: RemixSource) = values.put(JOB + jobId, encode(source))
    fun jobSource(jobId: String) = decode(values[JOB + jobId])

    // The job's scene is on the phone: the credit moves to the scene and the job's entry goes. A job fetched again
    // (a redo's revision) has nothing left to move, and its scene keeps the credit it has.
    fun moveJobSource(jobId: String, localId: String) {
        // A damaged entry goes too: it can never be read
        if (values[JOB + jobId] == null) return
        jobSource(jobId)?.let { recordSource(localId, it) }
        values.remove(JOB + jobId)
    }

    // The job was refused, so it will never make a scene
    fun forgetJobSource(jobId: String) = values.remove(JOB + jobId)

    // Scenes made on this phone with Your AI have no job to show it, so it is kept here
    fun recordMadeHere(localId: String) = values.put(MADE_HERE + localId, true)
    fun madeHere(localId: String) = values[MADE_HERE + localId] == true

    // A use of this listing was counted by the server from this phone; it is counted once per phone per listing.
    // Kept past a scene's delete, since a deleted scene used again is not a new use.
    fun counted(listingId: String) = values[COUNTED + listingId] == true
    fun recordCounted(listingId: String) = values.put(COUNTED + listingId, true)

    // An account is signed in. When it isn't the one the links were made under, that account's links go
    // (forgetAccount); the first account seen is only remembered.
    fun signedIn(uid: String) {
        val last = values[ACCOUNT] as? String
        if (last == uid) return
        if (last != null) forgetAccount()
        values.put(ACCOUNT, uid)
    }

    // The links that belong to the signed-in account rather than to this phone's scenes: its submissions, its live
    // listings (which only it can take out or replace) and its Make it mine jobs. They go when another account signs
    // in or this one is deleted. What a scene is (installed from a listing, a remake's credit, made here) stays: using
    // the market needs no account.
    fun forgetAccount() {
        values.keys().filter { it.startsWith(SUBMISSION) || it.startsWith(LIVE) || it.startsWith(JOB) }.forEach(values::remove)
    }

    fun forget(localId: String) {
        values.keys().filter { it.startsWith(INSTALLED) && values[it] == localId }.forEach(values::remove)
        values.remove(LISTING + localId)
        values.remove(SUBMISSION + localId)
        values.remove(LIVE + localId)
        values.remove(SOURCE + localId)
        values.remove(MADE_HERE + localId)
    }

    // One line a part. The words come from other people, so a line break in one is made a space.
    private fun encode(s: RemixSource) = listOf(s.listingId, s.name, s.handle).joinToString("\n") { it.replace('\n', ' ').replace('\r', ' ') }

    private fun decode(raw: Any?): RemixSource? {
        val parts = (raw as? String)?.split('\n') ?: return null
        return if (parts.size == 3) RemixSource(parts[0], parts[1], parts[2]) else null
    }

    private companion object {
        const val INSTALLED = "mi:"
        const val LISTING = "ml:"
        const val SUBMISSION = "ms:"
        const val SOURCE = "mr:"
        const val JOB = "mj:"
        const val MADE_HERE = "mh:"
        const val LIVE = "mv:"
        const val COUNTED = "mc:"
        // The uid the account links were made under
        const val ACCOUNT = "mu"
    }
}
