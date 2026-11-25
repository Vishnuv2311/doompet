package dev.vishnuv.realitycheck.reel

data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val area: Long get() = if (right > left && bottom > top) (right - left).toLong() * (bottom - top) else 0L
    val height: Int get() = if (right > left && bottom > top) bottom - top else 0
    val width: Int get() = if (right > left && bottom > top) right - left else 0

    fun intersect(other: Box) = Box(maxOf(left, other.left), maxOf(top, other.top), minOf(right, other.right), minOf(bottom, other.bottom))
}

// The part of an accessibility node the detectors read. On a device every call is a binder round trip
// into the reel app, so detectors look nodes up by view ID and walk only small subtrees (or, where an app strips its
// ids, only the nodes that cover most of the screen).
interface ReelNode {
    val viewId: String?
    val text: String?
    val description: String?
    // The class the view reports to accessibility ("androidx.viewpager.widget.ViewPager"); read only where a detector
    // needs to know a list or a text box
    val className: String? get() = null
    val clickable: Boolean get() = false
    val longClickable: Boolean get() = false
    val scrollable: Boolean get() = false
    val bounds: Box
    val childCount: Int
    fun child(index: Int): ReelNode?
    val parent: ReelNode?
    // Equal for reads of the same view, while that view lives; null where nothing tells views apart
    val key: Any? get() = null
    fun findByViewId(id: String): List<ReelNode>
}

// The app is showing its reel viewer. fingerprint identifies the reel on screen; null when it can't be
// told apart right now (a panel covers it, or it is still loading). swiping: null because two pages show mid-swipe,
// or a short has just landed without its caption, so a read moments later will tell the reel apart. covered: null
// because a panel (the comments) lies over the reel, so the pet hides too until it goes. page: for an app whose reels
// show no words of their own, the key of the pager's page on screen; the service counts each new page (PageVisits).
data class ReelScreen(val fingerprint: String?, val swiping: Boolean = false, val covered: Boolean = false, val page: Any? = null)

// Reads the reel app's screen; null when it isn't showing its reel viewer
fun interface ReelDetector {
    fun read(root: ReelNode, screen: Box): ReelScreen?
}
