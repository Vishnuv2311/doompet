package dev.vishnuv.realitycheck.pack

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

// What a zip from the user's AI holds: its pictures in name order (2.png before 10.png), and a scene plan if it has
// a .json file. The zip is untrusted: folders and names only order the pictures, sizes are counted while inflating,
// and an entry that isn't a PNG, JPEG or WebP by its first bytes is skipped.
data class ZipContents(val images: List<ByteArray>, val plan: String?)

object ZipImages {
    data class Limits(
        val maxImages: Int = 60,
        val maxEntries: Int = 500,
        val maxImageBytes: Int = 25 * 1024 * 1024,
        val maxPlanBytes: Int = 256 * 1024,
        // Every picture is held in memory until the whole zip is read, so this stays well under the heap (256 MiB on a
        // Pixel 8) with room for the entry being read and the app itself
        val maxTotalBytes: Long = 96L * 1024 * 1024,
    )

    fun isZip(head: ByteArray): Boolean =
        head.size >= 4 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte() && head[2] == 3.toByte() && head[3] == 4.toByte()

    // Null when it isn't a readable zip, holds nothing usable, or goes over a cap
    fun read(input: InputStream, limits: Limits = Limits()): ZipContents? = try {
        val found = mutableListOf<Pair<String, ByteArray>>()
        var plan: String? = null
        var total = 0L
        var entries = 0
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (++entries > limits.maxEntries) return null
                val name = entry.name
                val leaf = name.substringAfterLast('/')
                // A Mac's resource forks and hidden files hold no pictures
                if (entry.isDirectory || name.startsWith("__MACOSX/") || leaf.startsWith(".")) continue
                val isPlan = leaf.endsWith(".json", ignoreCase = true)
                val bytes = readCapped(zip, if (isPlan) limits.maxPlanBytes else limits.maxImageBytes) ?: return null
                total += bytes.size
                if (total > limits.maxTotalBytes) return null
                when {
                    // A pack's manifest isn't a plan; scene.json wins over any other .json
                    isPlan && leaf != "manifest.json" && (plan == null || leaf == "scene.json") -> plan = bytes.decodeToString()
                    isImage(bytes) -> {
                        if (found.size >= limits.maxImages) return null
                        found += name to bytes
                    }
                }
            }
        }
        // A file that only starts like a zip reads as one with no entries
        if (found.isEmpty() && plan == null) null
        else ZipContents(found.sortedWith { a, b -> naturalCompare(a.first, b.first) }.map { it.second }, plan)
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        // The pictures read so far are garbage now; a phone with a smaller heap gets nothing rather than a crash
        null
    }

    private fun isImage(b: ByteArray): Boolean {
        fun at(i: Int, vararg v: Int) = b.size >= i + v.size && v.indices.all { b[i + it] == v[it].toByte() }
        return at(0, 0x89, 0x50, 0x4E, 0x47) || at(0, 0xFF, 0xD8, 0xFF) || (at(0, 0x52, 0x49, 0x46, 0x46) && at(8, 0x57, 0x45, 0x42, 0x50))
    }

    // Counts what is actually inflated; a zip's own size fields can lie
    private fun readCapped(input: InputStream, max: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > max) return null
            out.write(buffer, 0, n)
        }
    }

    // Runs of digits compare as numbers, so frame_2 comes before frame_10; letters ignore case
    fun naturalCompare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            if (a[i].isDigit() && b[j].isDigit()) {
                val si = i
                val sj = j
                while (i < a.length && a[i].isDigit()) i++
                while (j < b.length && b[j].isDigit()) j++
                val na = a.substring(si, i).trimStart('0')
                val nb = b.substring(sj, j).trimStart('0')
                if (na.length != nb.length) return na.length - nb.length
                val c = na.compareTo(nb)
                if (c != 0) return c
            } else {
                val c = a[i].lowercaseChar().compareTo(b[j].lowercaseChar())
                if (c != 0) return c
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }
}
