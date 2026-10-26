package dev.vishnuv.realitycheck.reel

data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val area: Long get() = if (right > left && bottom > top) (right - left).toLong() * (bottom - top) else 0L

    fun intersect(other: Box) = Box(maxOf(left, other.left), maxOf(top, other.top), minOf(right, other.right), minOf(bottom, other.bottom))
}

// The part of an accessibility node the detectors read. On a device every call is a binder round trip
// into the reel app, so detectors look nodes up by view ID and walk only small subtrees.
interface ReelNode {
    val viewId: String?
    val text: String?
    val description: String?
    val bounds: Box
    val childCount: Int
    fun child(index: Int): ReelNode?
    fun findByViewId(id: String): List<ReelNode>
}

// Identifies the reel on screen; null when the app isn't showing one (or it can't be told apart)
fun interface ReelDetector {
    fun fingerprint(root: ReelNode, screen: Box): String?
}
