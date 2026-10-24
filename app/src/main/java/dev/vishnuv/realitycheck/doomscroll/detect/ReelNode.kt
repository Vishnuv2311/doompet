package dev.vishnuv.realitycheck.doomscroll.detect

// The slice of AccessibilityNodeInfo the detectors need, so they can run on the JVM against fake trees
interface ReelNode {
    val packageName: String?
    val viewId: String?
    val text: String?
    val contentDescription: String?
    val className: String?
    val isVisibleToUser: Boolean
    val boundsWidth: Int
    val boundsHeight: Int
    val hasRangeInfo: Boolean
    // Equal for the same on-screen view across reads; null when unknown
    val stableId: Any?
    val childCount: Int
    fun child(index: Int): ReelNode?
    fun findByViewId(viewId: String): List<ReelNode>
}

sealed interface Detection {
    data object NotReelScreen : Detection
    // On the feed but nothing to fingerprint: never counted and never shows the animal
    data object ReelScreenUnknown : Detection
    data class Reel(val fingerprint: String) : Detection
}

fun interface ReelDetector {
    fun detect(root: ReelNode): Detection
}

// Breadth-first walk capped at maxNodes, since feed trees can be huge
fun ReelNode.bfs(maxNodes: Int): Sequence<ReelNode> = sequence {
    val queue = ArrayDeque<ReelNode>()
    queue.addLast(this@bfs)
    var visited = 0
    while (queue.isNotEmpty() && visited < maxNodes) {
        val node = queue.removeFirst()
        visited++
        yield(node)
        for (i in 0 until node.childCount) node.child(i)?.let(queue::addLast)
    }
}
