package dev.vishnuv.realitycheck.reel

// The reel apps and their detectors. The view ids and labels the detectors look for are built in, and
// config/detectors (DetectorConfig) can replace them when an app renames a view or a translation is missing,
// without an app release. Only those strings change remotely; what the detectors do with them is code.
object Detectors {
    const val INSTAGRAM = "com.instagram.android"
    const val YOUTUBE = "com.google.android.youtube"
    const val SNAPCHAT = "com.snapchat.android"
    const val FACEBOOK = "com.facebook.katana"

    // Read from other open-source reel blockers (Scrolless, 2026-11-11), not yet from dumps of our own
    const val TIKTOK = "com.zhiliaoapp.musically"
    const val TIKTOK_ASIA = "com.ss.android.ugc.trill"
    const val DOUYIN = "com.ss.android.ugc.aweme"
    const val TIKTOK_LITE = "com.zhiliaoapp.musically.go"
    const val INSTAGRAM_LITE = "com.instagram.lite"
    const val FACEBOOK_LITE = "com.facebook.lite"
    const val YOUTUBE_KIDS = "com.google.android.apps.youtube.kids"
    const val REVANCED = "app.revanced.android.youtube"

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
        TIKTOK to PlayerReels(c.tiktok, TIKTOK),
        TIKTOK_ASIA to PlayerReels(c.tiktok, TIKTOK_ASIA),
        DOUYIN to PlayerReels(c.tiktok, DOUYIN),
        TIKTOK_LITE to PlayerReels(c.tiktokLite, TIKTOK_LITE),
        INSTAGRAM_LITE to PlayerReels(c.instagramLite, INSTAGRAM_LITE, PlayerViewer.LIST_AT_TOP),
        FACEBOOK_LITE to PlayerReels(c.facebookLite, FACEBOOK_LITE, PlayerViewer.UNCLICKABLE_HOLDER),
        YOUTUBE_KIDS to YouTubeShorts(c.youtube, listOf(YOUTUBE_KIDS)),
        // ReVanced renames YouTube's package; its view ids may keep YouTube's name, so both are tried
        REVANCED to YouTubeShorts(c.youtube, listOf(REVANCED, YOUTUBE)),
    )

    // Apps whose reel pager sends no scroll events: moving to the next snap shows only as content changes
    val contentDriven = setOf(SNAPCHAT)

    // Short fixed names for statistics, never the package
    fun shortName(packageName: String): String? = when (packageName) {
        INSTAGRAM -> "instagram"
        YOUTUBE -> "youtube"
        SNAPCHAT -> "snapchat"
        FACEBOOK -> "facebook"
        TIKTOK, TIKTOK_ASIA -> "tiktok"
        DOUYIN -> "douyin"
        TIKTOK_LITE -> "tiktok_lite"
        INSTAGRAM_LITE -> "instagram_lite"
        FACEBOOK_LITE -> "facebook_lite"
        YOUTUBE_KIDS -> "youtube_kids"
        REVANCED -> "revanced"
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
// packages: whose view ids to look up, in order. YouTube Kids and ReVanced are YouTube's code under another package.
data class YouTubeShorts(val ids: YouTubeIds, val packages: List<String> = listOf(Detectors.YOUTUBE)) : ReelDetector {
    private val prefix = packages.map { "$it:id/" }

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

/**
 * How an app's reel viewer is told from its other screens that play the same player. The rules are Scrolless's
 * (DuarteBarbosaDev/Scrolless: PR 216 for Instagram Lite, open PR 217 for Facebook Lite, both checked on Android 14
 * and 16 emulators), not yet checked against dumps of our own.
 */
enum class PlayerViewer {
    // The player fills the screen. TikTok: a profile grid's preview or a DM's video is smaller.
    FILLS_SCREEN,

    // The scrolling list around the player starts at the top of ids.top. Instagram Lite: its feed and Explore lists sit
    // under a header, and a story's player is in no list. A letterboxed landscape reel is small, so size doesn't count.
    LIST_AT_TOP,

    // The player fills the view group that holds it, that view group can't be clicked, and it sits in a big scrolling
    // list. Facebook Lite: a feed post can be clicked; in "More videos" (a landscape video's list) the post also holds
    // a header and buttons; a story's player is in no list. Position can't help: the Reels tab keeps the tab bar above
    // its list, and on a foldable a feed video fills the whole feed.
    UNCLICKABLE_HOLDER,
}

// TikTok (with TikTok Lite and Douyin), Instagram Lite and Facebook Lite. Other open-source reel blockers know their
// viewers only by the video player's view id; the rest of TikTok's ids are obfuscated. So, as with Snapchat, a reel is
// the words on its page (the author, the caption, the song), read from the nodes over its player: the pager keeps the
// neighbouring pages in the tree, off screen, and the bottom bar sits below the player. Like and comment counts change
// while a reel plays, so a text of counter characters is left out and digits are dropped from the rest.
// A text box over the player (TikTok's comments sheet, if it shares the reel's window) changes the words on screen, so
// nothing is counted under it.
data class PlayerReels(val ids: PlayerIds, val packageName: String, val viewer: PlayerViewer = PlayerViewer.FILLS_SCREEN) : ReelDetector {
    private val prefix = "$packageName:id/"

    override fun read(root: ReelNode, screen: Box): ReelScreen? {
        val players = ids.player.find(root, prefix)
        val player = players.mostVisible(screen) ?: return null
        val shown = player.bounds.intersect(screen)
        // Each parent is a binder call, so the chain is read once
        val up = player.ancestors().toList()
        val list = up.drop(1).firstOrNull { it.isList() }
        val box = when (viewer) {
            PlayerViewer.FILLS_SCREEN -> {
                if (!tall(players, shown, screen, TALL_FILLS_SCREEN)) return null
                screen
            }
            PlayerViewer.LIST_AT_TOP -> {
                if (list == null || !list.scrollable) return null
                val container = ids.top?.find(root, prefix)?.firstOrNull() ?: return null
                if (list.bounds.top > container.bounds.top) return null
                list.bounds.intersect(screen)
            }
            PlayerViewer.UNCLICKABLE_HOLDER -> {
                if (list == null || !list.scrollable || list.className?.contains("RecyclerView") != true) return null
                val listBox = list.bounds.intersect(screen)
                if (listBox.width * 10 < screen.width * 9 || listBox.height * 10 < screen.height * 6) return null
                val holder = up.subList(1, up.indexOf(list)).firstOrNull { it.className == VIEW_GROUP } ?: return null
                if (holder.clickable || !sameSize(shown, holder.bounds.intersect(screen), screen)) return null
                if (!tall(players, shown, screen, TALL_IN_LIST)) return null
                listBox
            }
        }
        if (!onePageShown(players.map { it.bounds }, box)) return ReelScreen(null, swiping = true)
        // The page is the list's item around the player; its words may sit outside the video (Instagram Lite's do).
        // Without a list, the words are only those over the player, which leaves out the neighbours and the bottom bar.
        val listed = up.zipWithNext().firstOrNull { (_, parent) -> parent.isList() }?.first
        val page = listed ?: up.take(PAGE_FALLBACK + 1).last()
        val area = listed?.bounds?.intersect(screen) ?: shown
        val words = ArrayList<String>()
        for (node in page.walk(MAX_PAGE_NODES)) {
            if (node.bounds.intersect(area).area == 0L) continue
            if (node.className?.contains("EditText") == true) return ReelScreen(null)
            val text = node.text?.trim()?.ifEmpty { null } ?: continue
            if (text.all { it in COUNTER_CHARS }) continue
            val word = text.filterNot(Char::isDigit).trim()
            if (word.any(Char::isLetter) && word !in words) words += word
        }
        return ReelScreen(words.ifEmpty { null }?.joinToString("|"))
    }

    private companion object {
        const val COUNTER_CHARS = "0123456789kKmMbB.,+ :/"
        // How far above the player its page may be: a player wraps its video in a few layers
        const val MAX_DEPTH = 12
        // Without a list above the player, its page is taken as this many levels up
        const val PAGE_FALLBACK = 3
        const val MAX_PAGE_NODES = 150
        // Tenths of the screen's height the players must cover
        const val TALL_FILLS_SCREEN = 7
        const val TALL_IN_LIST = 6
        const val VIEW_GROUP = "android.view.ViewGroup"

        // The player, then its parents up to MAX_DEPTH
        fun ReelNode.ancestors(): Sequence<ReelNode> = generateSequence(this) { it.parent }.take(MAX_DEPTH + 1)

        fun ReelNode.isList(): Boolean = className?.let { "ViewPager" in it || "RecyclerView" in it } == true

        // The player is full width and, with the next one under it mid-swipe, covers tenths of the screen's height
        fun tall(players: List<ReelNode>, shown: Box, screen: Box, tenths: Int): Boolean {
            val wide = players.map { it.bounds.intersect(screen) }.filter { it.width * 10 >= screen.width * 9 }
            return shown in wide && wide.sumOf { it.height } * 10 >= screen.height * tenths
        }

        // Within half a percent of the screen each way (about 12 px on a phone), as a player filling its holder is
        fun sameSize(a: Box, b: Box, screen: Box): Boolean =
            kotlin.math.abs(a.width - b.width) * 200 <= screen.width && kotlin.math.abs(a.height - b.height) * 200 <= screen.height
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

// A view looked up under each package's prefix in turn, until one has it
private fun ViewIds.find(root: ReelNode, prefixes: List<String>): List<ReelNode> {
    for (prefix in prefixes) {
        val found = find(root, prefix)
        if (found.isNotEmpty()) return found
    }
    return emptyList()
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
