package dev.vishnuv.realitycheck.reel

// The reel apps and their detectors. The view ids and labels the detectors look for are built in, and
// config/detectors (DetectorConfig) can replace them when an app renames a view or a translation is missing,
// without an app release. Only those strings change remotely; what the detectors do with them is code.
object Detectors {
    const val INSTAGRAM = "com.instagram.android"
    const val YOUTUBE = "com.google.android.youtube"
    const val SNAPCHAT = "com.snapchat.android"

    @Volatile private var byPackage: Map<String, ReelDetector> = build(DetectorConfig())

    fun forPackage(packageName: String): ReelDetector? = byPackage[packageName]

    // From the service's reader thread and the config refresh; a read in flight finishes with the old detector
    fun use(config: DetectorConfig) {
        byPackage = build(config)
    }

    private fun build(c: DetectorConfig): Map<String, ReelDetector> = mapOf(
        INSTAGRAM to InstagramReels(c.instagram),
        YOUTUBE to YouTubeShorts(c.youtube),
        SNAPCHAT to SnapchatSpotlight(c.snapchat),
    )

    // Apps whose reel pager sends no scroll events: moving to the next snap shows only as content changes
    val contentDriven = setOf(SNAPCHAT)

    // Short fixed names for statistics, never the package
    fun shortName(packageName: String): String? = when (packageName) {
        INSTAGRAM -> "instagram"
        YOUTUBE -> "youtube"
        SNAPCHAT -> "snapchat"
        else -> null
    }
}

val InstagramDetector: ReelDetector = InstagramReels(InstagramIds())
val YouTubeShortsDetector: ReelDetector = YouTubeShorts(YouTubeIds())
val SnapchatSpotlightDetector: ReelDetector = SnapchatSpotlight(SnapchatIds())

// Reels viewer: a pager of clips_video_container pages, each described "Reel by <author>. ...".
// The caption sits under clips_caption_component and stays put when the comments sheet opens.
// Instagram translates "Reel by ", so a description no listed label starts is still read: its first sentence
// ("Reel de <author>", in any language) names the reel as well, it just isn't parsed.
data class InstagramReels(val ids: InstagramIds) : ReelDetector {
    private val prefix = "com.instagram.android:id/"

    override fun read(root: ReelNode, screen: Box): ReelScreen? {
        ids.pager.find(root, prefix).mostVisible(screen) ?: return null
        val video = ids.video.find(root, prefix).mostVisible(screen) ?: return ReelScreen(null)
        val author = video.description?.let { reelAuthor(it, ids.reelBy) } ?: return ReelScreen(null)
        val caption = ids.caption.find(root, prefix).mostVisible(screen)
            ?.firstLabel { it.description ?: it.text }
        return ReelScreen(listOfNotNull(author, caption).joinToString("|"))
    }
}

// Shorts player: the channel button ("Go to channel @x") lives in reel_player_overlay_root and the
// time bar reads "<position> of <duration>"; the duration tells two shorts of one channel apart.
// The comments panel covers the channel button, so a short is only identified while it is unobstructed.
data class YouTubeShorts(val ids: YouTubeIds) : ReelDetector {
    private val prefix = "com.google.android.youtube:id/"

    override fun read(root: ReelNode, screen: Box): ReelScreen? {
        ids.recycler.find(root, prefix).mostVisible(screen) ?: return null
        val overlay = ids.overlay.find(root, prefix).mostVisible(screen) ?: return ReelScreen(null)
        val channel = overlay.firstLabel { node ->
            node.description?.let { d -> ids.channel.firstOrNull { d.startsWith(it) }?.let { d.removePrefix(it) } }
        } ?: overlay.firstLabel { node -> node.description?.let(::channelHandle) } ?: return ReelScreen(null)
        val duration = ids.timeBar.find(root, prefix).firstOrNull()
            ?.firstLabel { node -> node.description?.let { d -> ids.of.firstNotNullOfOrNull { d.substringAfter(it, "").ifEmpty { null } } } }
        return ReelScreen(listOfNotNull(channel, duration).joinToString("|"))
    }
}

// Spotlight: opera_viewer pages snaps, each page described "opera_content_index:". Snapchat obfuscates
// most view IDs, so the page's strings (creator, caption, song) are the fingerprint. Like and view
// counters change while a snap plays, and a "Is this video relevant to you?" survey appears partway
// through some snaps; both are left out.
data class SnapchatSpotlight(val ids: SnapchatIds) : ReelDetector {
    private val prefix = "com.snapchat.android:id/"

    override fun read(root: ReelNode, screen: Box): ReelScreen? {
        ids.container.find(root, prefix).mostVisible(screen) ?: return null
        val viewer = ids.viewer.find(root, prefix).mostVisible(screen) ?: return ReelScreen(null)
        val page = viewer.walk(100).filter { it.description?.let { d -> ids.page.any { p -> d.startsWith(p) } } == true }.toList().mostVisible(screen)
            ?: return ReelScreen(null)
        val survey = ids.survey.find(page, prefix).flatMap { it.walk().mapNotNull(ReelNode::text) }.toSet()
        val texts = page.walk(300)
            .mapNotNull { it.text?.trim()?.ifEmpty { null } }
            .filterNot { text -> text in survey || text.all { it in COUNTER_CHARS } }
            .toList()
        return ReelScreen(texts.ifEmpty { null }?.joinToString("|"))
    }

    private companion object {
        const val COUNTER_CHARS = "0123456789kKmM.,+ "
    }
}

// "Reel by <author>" for a listed label; else the first sentence of a description in any language
internal fun reelAuthor(description: String, labels: List<String>): String? {
    val first = description.substringBefore(". ")
    if (labels.any { first.startsWith(it) }) return first
    // Only a described reel ("<words>. Double tap to play or pause."), never a bare loading label
    val sentence = SENTENCE_END.find(description) ?: return null
    return description.substring(0, sentence.range.first).trim().ifEmpty { null }
}

// The channel button in any language: "Go to channel @x", "Ir al canal @x", "@x चैनल पर जाएं". A description that is
// only a handle (a commenter, in the comments panel) isn't the button.
internal fun channelHandle(description: String): String? {
    val handle = HANDLE.find(description) ?: return null
    if (description.trim() == handle.value) return null
    return handle.value
}

private val SENTENCE_END = Regex("""[.。।]\s""")
private val HANDLE = Regex("""@[\p{L}\p{N}._\-]{3,30}""")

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
