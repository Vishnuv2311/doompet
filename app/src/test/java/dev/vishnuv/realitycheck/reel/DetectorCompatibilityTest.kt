package dev.vishnuv.realitycheck.reel

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Regression shapes inferred from upstream detectors, not captures from a tester's phone. */
class DetectorCompatibilityTest {
    private val screen = DumpNode.PHONE

    @Test fun `shorts identity does not depend on the progress bar or its language`() {
        for (dump in listOf("youtube_shorts_1", "youtube_shorts_v21_1", "youtube_shorts_v21_2")) {
            val original = YouTubeShortsDetector.read(DumpNode.load(dump), screen)
            val missing = YouTubeShortsDetector.read(DumpNode.load(dump) {
                it.replace(Regex("""content-desc="\d+ minutes? [^"]* of [^"]*""""), "content-desc=\"\"")
            }, screen)
            assertNotNull(original?.fingerprint)
            assertEquals(dump, original, missing)
        }
    }

    @Test fun `two shorts from one channel with equal duration count separately by caption`() {
        val a = DumpNode.load("youtube_shorts_v21_1")
        val b = DumpNode.load("youtube_shorts_v21_1") { it.replace("G giohwki zcnp", "Another caption") }
        assertNotEquals(YouTubeShortsDetector.read(a, screen), YouTubeShortsDetector.read(b, screen))
    }

    @Test fun `shorts reaction and progress updates do not create a new identity`() {
        val original = YouTubeShortsDetector.read(DumpNode.load("youtube_shorts_v21_1"), screen)
        val changed = YouTubeShortsDetector.read(DumpNode.load("youtube_shorts_v21_1") {
            it.replace("10 jedovzsl", "11 jedovzsl").replace("View 81 comments", "View 82 comments")
                .replace("0 minutes 3 seconds", "0 minutes 9 seconds")
        }, screen)
        assertEquals(original, changed)
    }

    @Test fun `a loading short waits for its caption instead of counting twice`() {
        val loading = DumpNode.load("youtube_shorts_v21_1") {
            it.replace("&quot;G giohwki zcnp, g iznehbkwr zcnp&quot;", "")
        }
        assertEquals(ReelScreen(null, swiping = true), YouTubeShortsDetector.read(loading, screen))
        assertNotNull(YouTubeShortsDetector.read(DumpNode.load("youtube_shorts_v21_1"), screen)?.fingerprint)
    }

    @Test fun `revisiting a short or changing its progress bar counts it only once`() {
        val counter = ReelCounter()
        val today = LocalDate.of(2026, 11, 21)
        fun accept(dump: String, rewrite: (String) -> String = { it }): Boolean = counter.accept(
            today, Detectors.YOUTUBE, YouTubeShortsDetector.read(DumpNode.load(dump, rewrite), screen)!!.fingerprint!!,
        )
        assertTrue(accept("youtube_shorts_v21_1"))
        assertFalse(accept("youtube_shorts_v21_1") { it.replace("0 minutes 3 seconds", "0 minutes 9 seconds") })
        assertTrue(accept("youtube_shorts_v21_2"))
        assertFalse(accept("youtube_shorts_v21_1"))
    }

    private val videoBox = Box(0, 0, 1080, 2160)
    private fun tiktok(caption: String = "Первое видео", comments: Boolean = false): CompatNode {
        val prefix = Detectors.TIKTOK + ":id/"
        var player = CompatNode(viewId = prefix + "player_view", bounds = videoBox)
        repeat(5) { player = CompatNode(bounds = videoBox, children = listOf(player)) }
        return CompatNode(children = listOf(
            player,
            CompatNode(viewId = prefix + "title", description = "@tester", bounds = Box(40, 1800, 700, 1850)),
            CompatNode(viewId = prefix + "desc", description = caption, bounds = Box(40, 1900, 850, 2000)),
        ) + if (comments) listOf(CompatNode(className = "android.widget.EditText", bounds = Box(40, 2100, 850, 2200))) else emptyList())
    }

    @Test fun `tiktok finds explicit author and caption outside nested player wrappers`() {
        val detector = Detectors.forPackage(Detectors.TIKTOK)!!
        val one = detector.read(tiktok(), screen)
        val two = detector.read(tiktok("Второе видео"), screen)
        assertNotNull(one?.fingerprint)
        assertNotNull(two?.fingerprint)
        assertNotEquals(one, two)
    }

    // A landscape video plays letterboxed: the author and caption sit under its player, not over it
    @Test fun `tiktok reads the author and caption of a letterboxed landscape video`() {
        val prefix = Detectors.TIKTOK_LITE + ":id/"
        var player = CompatNode(viewId = prefix + "simplayer_api_player_view", bounds = Box(0, 780, 1080, 1388))
        repeat(3) { player = CompatNode(bounds = Box(0, 780, 1080, 1388), children = listOf(player)) }
        val page = CompatNode(bounds = videoBox, children = listOf(
            player,
            CompatNode(viewId = prefix + "title", description = "@tester", bounds = Box(40, 1800, 700, 1850)),
            CompatNode(viewId = prefix + "desc", description = "Пейзаж", bounds = Box(40, 1900, 850, 2000)),
        ))
        val pager = CompatNode(className = "androidx.viewpager.widget.ViewPager", scrollable = true, bounds = videoBox, children = listOf(page))
        assertEquals(ReelScreen("@tester|Пейзаж"), Detectors.forPackage(Detectors.TIKTOK_LITE)!!.read(CompatNode(children = listOf(pager)), screen))
    }

    @Test fun `tiktok sibling comments editor prevents counting underlying video`() {
        assertEquals(ReelScreen(null), Detectors.forPackage(Detectors.TIKTOK)!!.read(tiktok(comments = true), screen))
    }

    private fun facebookLite(caption: String, reactions: String): CompatNode {
        val page = CompatNode(className = "android.view.ViewGroup", bounds = videoBox, children = listOf(
            CompatNode(viewId = Detectors.FACEBOOK_LITE + ":id/video_view", bounds = videoBox),
            CompatNode(description = "Автор", bounds = Box(40, 1800, 700, 1850)),
            CompatNode(description = caption, bounds = Box(40, 1900, 850, 2000)),
            CompatNode(description = reactions, bounds = Box(930, 1400, 1080, 1500)),
        ))
        return CompatNode(className = "androidx.recyclerview.widget.RecyclerView", scrollable = true, bounds = videoBox, children = listOf(page))
    }

    @Test fun `facebook lite tells reels apart by page, even where words show`() {
        val detector = Detectors.forPackage(Detectors.FACEBOOK_LITE)!!
        val tree = facebookLite("Первое видео", "Нравится 9")
        val one = detector.read(tree, screen)
        assertNull(one?.fingerprint)
        assertEquals(tree.child(0).key, one?.page)
        // Another page is another reel, whatever its words
        assertNotEquals(one?.page, detector.read(facebookLite("Первое видео", "Нравится 9"), screen)?.page)
    }

    // Facebook 588's Reels tab: a list, an item whose description is the caption, the viewer button, the author's button
    private fun facebook(author: Boolean = true, inList: Boolean = true, itemBox: Box = videoBox): CompatNode {
        val item = CompatNode(className = "android.widget.Button", bounds = itemBox, children = listOfNotNull(
            CompatNode(description = "Посмотреть видео Reels Автор", bounds = Box(40, 1800, 700, 1850)).takeIf { author },
        ))
        val parent = CompatNode(description = "Подпись", bounds = itemBox, children = listOf(item))
        return CompatNode(className = if (inList) "androidx.recyclerview.widget.RecyclerView" else "android.widget.FrameLayout",
            scrollable = inList, bounds = videoBox, children = listOf(parent))
    }

    @Test fun `facebook finds a viewer with an unknown label by its shape and author button`() {
        assertEquals(ReelScreen("Автор|Подпись"), FacebookReelsDetector.read(facebook(), screen))
    }

    @Test fun `facebook shape alone is not a reel`() {
        assertNull(FacebookReelsDetector.read(facebook(author = false), screen))
        assertNull(FacebookReelsDetector.read(facebook(inList = false), screen))
        assertNull(FacebookReelsDetector.read(facebook(itemBox = Box(200, 0, 1080, 2160)), screen))
    }
}

private class CompatNode(
    override val viewId: String? = null,
    override val text: String? = null,
    override val description: String? = null,
    override val className: String? = null,
    override val scrollable: Boolean = false,
    override val longClickable: Boolean = false,
    override val bounds: Box = DumpNode.PHONE,
    private val children: List<CompatNode> = emptyList(),
) : ReelNode {
    override var parent: ReelNode? = null
    override val key: Any get() = this
    init { children.forEach { it.parent = this } }
    override val childCount get() = children.size
    override fun child(index: Int): ReelNode = children[index]
    override fun findByViewId(id: String): List<ReelNode> =
        listOfNotNull(this.takeIf { viewId == id }) + children.flatMap { it.findByViewId(id) }
}
