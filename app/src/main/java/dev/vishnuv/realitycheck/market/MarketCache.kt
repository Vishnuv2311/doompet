package dev.vishnuv.realitycheck.market

import java.io.File

// Downloaded market packs waiting to be tried or used, one file per listing revision, kept under a size cap. Ids
// come from the network, so a file name is never the id as given: anything outside plain names is replaced and
// told apart by a hash, and the file always sits directly in root.
class MarketCache(private val root: File, private val maxBytes: Long = 32L * 1024 * 1024) {
    fun file(listingId: String, revision: Int): File {
        root.mkdirs()
        val name = if (PLAIN.matches(listingId) && listingId != "." && listingId != "..") {
            listingId
        } else {
            listingId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(40) + "-" + Integer.toHexString(listingId.hashCode())
        }
        return File(root, "$name-r$revision$SUFFIX")
    }

    // Oldest-modified files go first until what is left fits. A download in progress isn't counted or touched.
    fun trim() {
        val files = root.listFiles { f -> f.isFile && f.name.endsWith(SUFFIX) }.orEmpty().sortedBy { it.lastModified() }
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= maxBytes) break
            val size = f.length()
            if (f.delete()) total -= size
        }
    }

    fun drop(listingId: String, revision: Int) {
        file(listingId, revision).delete()
    }

    // Downloads cut off by a kill or a cancel leave their .part file; nothing reads one, so they all go
    fun clearPartials() {
        root.listFiles { f -> f.isFile && f.name.endsWith(PART) }.orEmpty().forEach { it.delete() }
    }

    // Where a download is written until it is whole; the cache file appears only by renaming this one
    fun partial(listingId: String, revision: Int): File = File(file(listingId, revision).path + PART)

    private companion object {
        const val SUFFIX = ".doompet"
        const val PART = ".part"
        val PLAIN = Regex("[A-Za-z0-9_-]{1,128}")
    }
}
