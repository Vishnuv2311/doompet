package dev.vishnuv.realitycheck.market

import java.io.File
import java.security.MessageDigest

// The market's stills as downloaded, kept on disk so opening the market again shows them without the network. A
// still's path holds its listing's revision, so a file never goes stale. Paths come from the network: a file's name
// is a hash of the path, and the file always sits directly in root. Oldest-used files go first past the cap.
class StillStore(private val root: File, private val maxBytes: Long = 16L * 1024 * 1024) {
    // The still's bytes, or null when it isn't here. A read marks it used.
    fun read(path: String): ByteArray? {
        val file = file(path)
        if (!file.isFile) return null
        return try {
            file.readBytes().also { file.setLastModified(System.currentTimeMillis()) }
        } catch (e: java.io.IOException) {
            null
        }
    }

    // Written whole or not at all: a kill midway leaves only a .part file, which nothing reads
    fun write(path: String, bytes: ByteArray) {
        root.mkdirs()
        val file = file(path)
        val part = File(file.path + PART)
        try {
            part.writeBytes(bytes)
            if (!part.renameTo(file)) part.delete()
        } catch (e: java.io.IOException) {
            part.delete()
            return
        }
        trim()
    }

    // A still that wouldn't decode: the next look fetches it again
    fun drop(path: String) {
        file(path).delete()
    }

    fun trim() {
        val files = root.listFiles { f -> f.isFile }.orEmpty()
        files.filter { it.name.endsWith(PART) }.forEach { it.delete() }
        val kept = files.filter { it.name.endsWith(SUFFIX) && it.exists() }.sortedBy { it.lastModified() }
        var total = kept.sumOf { it.length() }
        for (f in kept) {
            if (total <= maxBytes) break
            val size = f.length()
            if (f.delete()) total -= size
        }
    }

    internal fun file(path: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(path.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(root, hash.take(32) + SUFFIX)
    }

    private companion object {
        const val SUFFIX = ".still"
        const val PART = ".part"
    }
}
