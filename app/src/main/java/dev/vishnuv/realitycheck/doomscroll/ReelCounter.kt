package dev.vishnuv.realitycheck.doomscroll

import dev.vishnuv.realitycheck.doomscroll.detect.Detection

// Decides which detections are new reels. Accessibility fires many events per reel,
// and users swipe back, so a reel counts only the first time its key is seen today.
class ReelCounter {

    private var day: Long? = null
    private var lastKey: String? = null
    private val seenToday = HashSet<String>()

    fun onDetection(packageName: String, detection: Detection, dayStart: Long): Boolean {
        if (day != dayStart) {
            day = dayStart
            lastKey = null
            seenToday.clear()
        }
        if (detection !is Detection.Reel) return false

        val key = "$packageName|${detection.fingerprint}"
        if (key == lastKey) return false
        lastKey = key
        return seenToday.add(key)
    }
}
