package dev.vishnuv.realitycheck.reel

import java.time.LocalDate

// Counts a reel once per day per app. Fingerprints hold captions, so only a hash is remembered.
class ReelCounter(private val maxRemembered: Int = 2000) {
    private var day: LocalDate? = null
    private val seen = LinkedHashSet<Long>()

    fun accept(day: LocalDate, packageName: String, fingerprint: String): Boolean {
        if (day != this.day) {
            this.day = day
            seen.clear()
        }
        if (!seen.add(fnv1a("$packageName|$fingerprint"))) return false
        if (seen.size > maxRemembered) seen.remove(seen.first())
        return true
    }
}

private fun fnv1a(s: String): Long {
    var hash = -0x340d631b7bdddcdbL
    for (c in s) {
        hash = hash xor c.code.toLong()
        hash *= 0x100000001b3L
    }
    return hash
}
