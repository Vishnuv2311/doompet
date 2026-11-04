package dev.vishnuv.realitycheck.reel

object Detectors {
    private val byPackage = mapOf(
        "com.instagram.android" to InstagramDetector,
        "com.google.android.youtube" to YouTubeShortsDetector,
        "com.snapchat.android" to SnapchatSpotlightDetector,
    )

    fun forPackage(packageName: String): ReelDetector? = byPackage[packageName]

    // Apps whose reel pager sends no scroll events: moving to the next snap shows only as content changes
    val contentDriven = setOf("com.snapchat.android")
}

// Reels viewer: a pager of clips_video_container pages, each described "Reel by <author>. ...".
// The caption sits under clips_caption_component and stays put when the comments sheet opens.
object InstagramDetector : ReelDetector {
    private const val ID = "com.instagram.android:id/"

    override fun read(root: ReelNode, screen: Box): ReelScreen? {
        root.findByViewId(ID + "clips_viewer_view_pager").mostVisible(screen) ?: return null
        val video = root.findByViewId(ID + "clips_video_container").mostVisible(screen) ?: return ReelScreen(null)
        val author = video.description?.substringBefore(". ")?.takeIf { it.startsWith("Reel by ") } ?: return ReelScreen(null)
        val caption = root.findByViewId(ID + "clips_caption_component").mostVisible(screen)
            ?.firstLabel { it.description ?: it.text }
        return ReelScreen(listOfNotNull(author, caption).joinToString("|"))
    }
}

// Shorts player: the channel button ("Go to channel @x") lives in reel_player_overlay_root and the
// time bar reads "<position> of <duration>"; the duration tells two shorts of one channel apart.
// The comments panel covers the channel button, so a short is only identified while it is unobstructed.
object YouTubeShortsDetector : ReelDetector {
    private const val ID = "com.google.android.youtube:id/"

    override fun read(root: ReelNode, screen: Box): ReelScreen? {
        root.findByViewId(ID + "reel_recycler").mostVisible(screen) ?: return null
        val overlay = root.findByViewId(ID + "reel_player_overlay_root").mostVisible(screen) ?: return ReelScreen(null)
        val channel = overlay.firstLabel { it.description?.takeIf { d -> d.startsWith("Go to channel ") } } ?: return ReelScreen(null)
        val duration = root.findByViewId(ID + "reel_time_bar").firstOrNull()
            ?.firstLabel { it.description?.substringAfter(" of ", "")?.ifEmpty { null } }
        return ReelScreen(listOfNotNull(channel.removePrefix("Go to channel "), duration).joinToString("|"))
    }
}

// Spotlight: opera_viewer pages snaps, each page described "opera_content_index:". Snapchat obfuscates
// most view IDs, so the page's strings (creator, caption, song) are the fingerprint. Like and view
// counters change while a snap plays, and a "Is this video relevant to you?" survey appears partway
// through some snaps; both are left out.
object SnapchatSpotlightDetector : ReelDetector {
    private const val ID = "com.snapchat.android:id/"
    private const val PAGE = "opera_content_index"
    private const val COUNTER_CHARS = "0123456789kKmM.,+ "

    override fun read(root: ReelNode, screen: Box): ReelScreen? {
        root.findByViewId(ID + "spotlight_container").mostVisible(screen) ?: return null
        val viewer = root.findByViewId(ID + "opera_viewer").mostVisible(screen) ?: return ReelScreen(null)
        val page = viewer.walk(100).filter { it.description?.startsWith(PAGE) == true }.toList().mostVisible(screen)
            ?: return ReelScreen(null)
        val survey = page.findByViewId(ID + "spotlight_cta_survey").flatMap { it.walk().mapNotNull(ReelNode::text) }.toSet()
        val texts = page.walk(300)
            .mapNotNull { it.text?.trim()?.ifEmpty { null } }
            .filterNot { text -> text in survey || text.all { it in COUNTER_CHARS } }
            .toList()
        return ReelScreen(texts.ifEmpty { null }?.joinToString("|"))
    }
}

// The pager keeps neighbouring pages in the tree; the current one covers the most of the screen
private fun List<ReelNode>.mostVisible(screen: Box): ReelNode? =
    filter { it.bounds.intersect(screen).area > 0 }.maxByOrNull { it.bounds.intersect(screen).area }

// Breadth-first, capped: every node read is a binder call into the reel app
private fun ReelNode.walk(maxNodes: Int = 200): Sequence<ReelNode> = sequence {
    val queue = ArrayDeque(listOf(this@walk))
    var seen = 0
    while (queue.isNotEmpty() && seen++ < maxNodes) {
        val node = queue.removeFirst()
        yield(node)
        for (i in 0 until node.childCount) node.child(i)?.let(queue::addLast)
    }
}

private fun ReelNode.firstLabel(maxNodes: Int = 200, label: (ReelNode) -> String?): String? =
    walk(maxNodes).firstNotNullOfOrNull(label)
