package dev.vishnuv.realitycheck.reel

// The reel apps and their detectors. The view ids and labels the detectors look for are built in, and
// config/detectors (DetectorConfig) can replace them when an app renames a view or a translation is missing,
// without an app release. Only those strings change remotely; what the detectors do with them is code.
object Detectors {
    const val INSTAGRAM = "com.instagram.android"
    const val YOUTUBE = "com.google.android.youtube"
    const val SNAPCHAT = "com.snapchat.android"
    const val FACEBOOK = "com.facebook.katana"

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
        FACEBOOK to FacebookReels(c.facebook),
    )

    // Apps whose reel pager sends no scroll events: moving to the next snap shows only as content changes
    val contentDriven = setOf(SNAPCHAT)

    // Short fixed names for statistics, never the package
    fun shortName(packageName: String): String? = when (packageName) {
        INSTAGRAM -> "instagram"
        YOUTUBE -> "youtube"
        SNAPCHAT -> "snapchat"
        FACEBOOK -> "facebook"
        else -> null
    }
}

val InstagramDetector: ReelDetector = InstagramReels(InstagramIds())
val YouTubeShortsDetector: ReelDetector = YouTubeShorts(YouTubeIds())
val SnapchatSpotlightDetector: ReelDetector = SnapchatSpotlight(SnapchatIds())
val FacebookReelsDetector: ReelDetector = FacebookReels(FacebookLabels())

// Reels viewer: a pager of clips_video_container pages, each described "Reel by <author>. ...".
// The caption sits under clips_caption_component and stays put when the comments sheet opens.
// Instagram translates "Reel by ", so a description no listed label starts is still read: its first sentence
// ("Reel de <author>", in any language) names the reel as well, it just isn't parsed.
data class InstagramReels(val ids: InstagramIds) : ReelDetector {
    private val prefix = "com.instagram.android:id/"

    override fun read(root: ReelNode, screen: Box): ReelScreen? {
        val pager = ids.pager.find(root, prefix).mostVisible(screen) ?: return null
        val videos = ids.video.find(root, prefix)
        val video = videos.mostVisible(screen) ?: return ReelScreen(null)
        // The caption is looked up on its own, so mid-swipe it could be the other page's
        if (!onePageShown(videos.map { it.bounds }, pager.bounds.intersect(screen))) return ReelScreen(null, swiping = true)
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
        val recycler = ids.recycler.find(root, prefix).mostVisible(screen) ?: return null
        val overlays = ids.overlay.find(root, prefix)
        val overlay = overlays.mostVisible(screen) ?: return ReelScreen(null)
        // The time bar is looked up on its own, so mid-swipe its duration could be the other short's
        if (!onePageShown(overlays.map { it.bounds }, recycler.bounds.intersect(screen))) return ReelScreen(null, swiping = true)
        val channel = overlay.firstLabel { node ->
            node.description?.let { d -> ids.channel.firstOrNull { d.startsWith(it) }?.let { d.removePrefix(it) } }
        } ?: overlay.firstLabel { node -> node.description?.let(::channelHandle) } ?: return ReelScreen(null)
        // As a short lands, the time bar is briefly gone: a read then would give the channel alone, and the next one
        // the channel and duration, so one short would count twice. Read again once it's back. A time bar in a
        // language with no listed separator still counts by the channel alone.
        val bar = ids.timeBar.find(root, prefix).firstOrNull()?.takeIf { it.firstLabel { n -> n.description } != null }
            ?: return ReelScreen(null, swiping = true)
        val duration = bar.firstLabel { node -> node.description?.let { d -> ids.of.firstNotNullOfOrNull { d.substringAfter(it, "").ifEmpty { null } } } }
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

// Facebook strips its view ids. Its reel viewer is the full-screen button described "Reels tab details" on the Reels
// tab, or "Reel details" for a reel opened from the feed or a profile, in Facebook's own language (an in-app setting,
// apart from the phone's). It's found by layout, then its description is looked up in the labels of every listed
// language: the walk opens only nodes that cover half the screen or more (the path down to the viewer, about 25
// nodes), so a read costs the same however many languages are listed. The Home tab keeps the Reels page in the tree
// at zero width, and a reel playing in the feed is smaller, so neither counts. A reel is its author's button
// ("View <name>'s reels") and its caption, the description of the viewer's parent. Counters, the friends who liked
// it and the Follow button change while a reel plays, so they are left out. The comments sheet is a window of its
// own: nothing is counted under it.
data class FacebookReels(val labels: FacebookLabels) : ReelDetector {
    private val viewerLabels = labels.viewer.toHashSet()

    override fun read(root: ReelNode, screen: Box): ReelScreen? {
        val viewer = viewer(root, screen) ?: return null
        val author = viewer.firstLabel(AUTHOR_NODES) { node -> node.description?.let { d -> labels.author.firstNotNullOfOrNull { fill(it, d) } } }
        val caption = viewer.parent?.description?.trim()?.ifEmpty { null }
        return ReelScreen(listOfNotNull(author, caption).ifEmpty { null }?.joinToString("|"))
    }

    private fun viewer(root: ReelNode, screen: Box): ReelNode? {
        val half = screen.area / 2
        val queue = ArrayDeque(listOf(root))
        var found: ReelNode? = null
        var foundArea = 0L
        var seen = 0
        while (queue.isNotEmpty() && seen++ < MAX_WALK) {
            val node = queue.removeFirst()
            val area = node.bounds.intersect(screen).area
            if (node.description in viewerLabels) {
                if (area > foundArea) {
                    found = node
                    foundArea = area
                }
                continue
            }
            for (i in 0 until node.childCount) node.child(i)?.takeIf { it.bounds.intersect(screen).area >= half }?.let(queue::addLast)
        }
        return found
    }

    private companion object {
        // The name in a description made from a template such as "View %s's reels", or null. Spaces next to the name
        // don't count: some names end in one, and Facebook doubles the space after them in some languages.
        fun fill(template: String, description: String): String? {
            val before = template.substringBefore("%s").trimEnd()
            val after = template.substringAfter("%s").trimStart()
            if (!description.startsWith(before) || !description.endsWith(after) || description.length <= before.length + after.length) return null
            return description.substring(before.length, description.length - after.length).trim().ifEmpty { null }
        }

        // Full-screen nodes only; the viewer is about 25 deep
        const val MAX_WALK = 80
        // The viewer's subtree is about 50 nodes; the author's button sits about halfway through
        const val AUTHOR_NODES = 120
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

/**
 * Whether the pager has settled on one page. Mid-swipe two pages show, and a read that takes the author from one
 * and the caption (or a short's duration) from the other gives one reel two fingerprints, so two hits. A read
 * counts only while the second page on screen shows under 2% of the pager's height: with a tenth showing, the old
 * page's caption can still be on screen. One page alone is always settled, however small its player (the comments
 * sheet shrinks it).
 */
internal fun onePageShown(pages: List<Box>, pager: Box): Boolean {
    val shown = pages.map { it.intersect(pager).height }.filter { it > 0 }.sortedDescending()
    return shown.size < 2 || shown[1] * 50 < pager.height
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
