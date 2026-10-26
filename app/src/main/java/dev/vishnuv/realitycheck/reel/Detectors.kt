package dev.vishnuv.realitycheck.reel

object Detectors {
    private val byPackage = mapOf(
        "com.instagram.android" to InstagramDetector,
        "com.google.android.youtube" to YouTubeShortsDetector,
    )

    fun forPackage(packageName: String): ReelDetector? = byPackage[packageName]
}

// Reels viewer: a pager of clips_video_container pages, each described "Reel by <author>. ...".
// The caption sits under clips_caption_component and stays put when the comments sheet opens.
object InstagramDetector : ReelDetector {
    private const val ID = "com.instagram.android:id/"

    override fun fingerprint(root: ReelNode, screen: Box): String? {
        if (root.findByViewId(ID + "clips_viewer_view_pager").isEmpty()) return null
        val video = root.findByViewId(ID + "clips_video_container").mostVisible(screen) ?: return null
        val author = video.description?.substringBefore(". ")?.takeIf { it.startsWith("Reel by ") } ?: return null
        val caption = root.findByViewId(ID + "clips_caption_component").mostVisible(screen)
            ?.firstLabel { it.description ?: it.text }
        return listOfNotNull(author, caption).joinToString("|")
    }
}

// Shorts player: the channel button ("Go to channel @x") lives in reel_player_overlay_root and the
// time bar reads "<position> of <duration>"; the duration tells two shorts of one channel apart.
// The comments panel covers the channel button, so a short is only identified while it is unobstructed.
object YouTubeShortsDetector : ReelDetector {
    private const val ID = "com.google.android.youtube:id/"

    override fun fingerprint(root: ReelNode, screen: Box): String? {
        val overlay = root.findByViewId(ID + "reel_player_overlay_root").mostVisible(screen) ?: return null
        val channel = overlay.firstLabel { it.description?.takeIf { d -> d.startsWith("Go to channel ") } } ?: return null
        val duration = root.findByViewId(ID + "reel_time_bar").firstOrNull()
            ?.firstLabel { it.description?.substringAfter(" of ", "")?.ifEmpty { null } }
        return listOfNotNull(channel.removePrefix("Go to channel "), duration).joinToString("|")
    }
}

// The pager keeps neighbouring pages in the tree; the current one covers the most of the screen
private fun List<ReelNode>.mostVisible(screen: Box): ReelNode? =
    filter { it.bounds.intersect(screen).area > 0 }.maxByOrNull { it.bounds.intersect(screen).area }

// Breadth-first, capped: every node read is a binder call into the reel app
private fun ReelNode.firstLabel(maxNodes: Int = 200, label: (ReelNode) -> String?): String? {
    val queue = ArrayDeque(listOf(this))
    var seen = 0
    while (queue.isNotEmpty() && seen++ < maxNodes) {
        val node = queue.removeFirst()
        label(node)?.let { return it }
        for (i in 0 until node.childCount) node.child(i)?.let(queue::addLast)
    }
    return null
}
