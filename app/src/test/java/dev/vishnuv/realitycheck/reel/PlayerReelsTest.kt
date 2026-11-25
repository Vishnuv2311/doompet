package dev.vishnuv.realitycheck.reel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

// TikTok, TikTok Lite, Instagram Lite and Facebook Lite, read by their player's view id, and YouTube Kids and ReVanced
// through YouTube's detector. No dump of our own exists for these apps yet: the TikTok trees follow the bounds in
// Scrolless's TikTok captures (player 0..2160 on a 1080 px phone, counters down the right edge, the author's button at
// the bottom left, the bottom bar under the player).
class PlayerReelsTest {
    private val tt = "com.zhiliaoapp.musically:id/"
    private val tiktok = Detectors.forPackage(Detectors.TIKTOK)!!

    // landscape: a landscape video, played letterboxed in the middle of its page, so its player is only as tall as it
    private fun page(author: String, caption: String, likes: String, top: Int, pager: Box, prefix: String = tt, player: String = "player_view", landscape: Boolean = false) =
        Node(
            className = "android.widget.FrameLayout",
            bounds = Box(0, top, 1080, top + 2160).intersect(pager),
            children = listOf(
                Node(
                    viewId = prefix + player,
                    className = "android.widget.FrameLayout",
                    bounds = (if (landscape) Box(0, top + 780, 1080, top + 1388) else Box(0, top, 1080, top + 2160)).intersect(pager),
                ),
                Node(text = likes, className = "android.widget.Button", bounds = Box(900, top + 1436, 1080, top + 1460).intersect(pager)),
                Node(text = "1,204", className = "android.widget.Button", bounds = Box(908, top + 1605, 1071, top + 1628).intersect(pager)),
                // An exposed author ID with an obfuscated caption must still use the page reader.
                Node(viewId = prefix + "title", text = author, className = "android.widget.Button", bounds = Box(34, top + 1836, 445, top + 1898).intersect(pager)),
                Node(text = caption, className = "android.widget.TextView", bounds = Box(34, top + 1900, 880, top + 1980).intersect(pager)),
                Node(text = "original sound - $author", className = "android.widget.TextView", bounds = Box(34, top + 2000, 700, top + 2050).intersect(pager)),
            ),
        )

    // A For You feed: the current reel at y (0 when settled) and the next one under it, the tabs over the pager and
    // the bottom bar under it. extra: more nodes on the current page (a comment box).
    private fun feed(
        author: String = "@anna",
        caption: String = "caption A #fyp",
        likes: String = "12.3K",
        y: Int = 0,
        extra: List<Node> = emptyList(),
        prefix: String = tt,
        player: String = "player_view",
        landscape: Boolean = false,
    ): Node {
        val pager = Box(0, 0, 1080, 2160)
        val current = page(author, caption, likes, y, pager, prefix, player, landscape)
        val next = page("@bob", "caption B", "88", y + 2160, pager, prefix, player, landscape)
        return Node(
            bounds = DumpNode.PHONE,
            children = listOf(
                Node(
                    className = "androidx.viewpager.widget.ViewPager",
                    bounds = pager,
                    children = listOf(if (extra.isEmpty()) current else current.with(extra), next),
                ),
                Node(text = "Following", bounds = Box(300, 120, 520, 200)),
                Node(text = "For You", bounds = Box(560, 120, 780, 200)),
                Node(
                    bounds = Box(0, 2160, 1080, 2298),
                    children = listOf("Home", "Friends", "Inbox", "Profile").mapIndexed { i, t -> Node(text = t, bounds = Box(i * 270, 2160, i * 270 + 270, 2298)) },
                ),
            ),
        )
    }

    @Test fun `a tiktok reel is the words on its page, without counters`() {
        assertEquals(ReelScreen("@anna|caption A #fyp|original sound - @anna"), tiktok.read(feed(), PHONE))
    }

    @Test fun `different tiktok reels get different fingerprints`() {
        assertNotEquals(tiktok.read(feed(), PHONE), tiktok.read(feed(author = "@cara", caption = "caption C"), PHONE))
    }

    @Test fun `counts changing while a tiktok plays keep its fingerprint`() {
        assertEquals(tiktok.read(feed(likes = "12.3K"), PHONE), tiktok.read(feed(likes = "12.4K"), PHONE))
        assertEquals(tiktok.read(feed(likes = "999"), PHONE), tiktok.read(feed(likes = "1.2M"), PHONE))
    }

    @Test fun `a tiktok mid-swipe isn't read, so one reel can't get two fingerprints`() {
        assertEquals(ReelScreen(null, swiping = true), tiktok.read(feed(y = -1000), PHONE))
        assertEquals(ReelScreen(null, swiping = true), tiktok.read(feed(y = -2000), PHONE))
        // A sliver under 2% of the next page: the same reel as settled
        assertEquals(tiktok.read(feed(), PHONE), tiktok.read(feed(y = -20), PHONE))
    }

    @Test fun `a text box over the tiktok player counts nothing`() {
        val comments = Node(
            bounds = Box(0, 700, 1080, 2298),
            children = listOf(
                Node(text = "nice one", bounds = Box(217, 793, 906, 844)),
                Node(text = "Add comment...", className = "android.widget.EditText", bounds = Box(202, 2151, 697, 2238)),
            ),
        )
        assertEquals(ReelScreen(null), tiktok.read(feed(extra = listOf(comments)), PHONE))
    }

    @Test fun `tiktok screens without a full-screen player aren't the reel viewer`() {
        val inbox = Node(bounds = PHONE, children = listOf(Node(text = "Inbox", bounds = Box(0, 2160, 1080, 2298))))
        assertNull(tiktok.read(inbox, PHONE))
        // A profile's grid plays a preview in a tile
        val grid = Node(bounds = PHONE, children = listOf(Node(viewId = tt + "player_view", bounds = Box(0, 900, 360, 1380))))
        assertNull(tiktok.read(grid, PHONE))
    }

    @Test fun `every tiktok looks up its own package's ids`() {
        val asia = Detectors.forPackage(Detectors.TIKTOK_ASIA)!!
        assertEquals(tiktok.read(feed(), PHONE), asia.read(feed(prefix = "com.ss.android.ugc.trill:id/"), PHONE))
        assertNull(asia.read(feed(), PHONE))
        val douyin = Detectors.forPackage(Detectors.DOUYIN)!!
        assertNotNull(douyin.read(feed(prefix = "com.ss.android.ugc.aweme:id/"), PHONE)?.fingerprint)
    }

    @Test fun `tiktok lite has a player of its own`() {
        val lite = Detectors.forPackage(Detectors.TIKTOK_LITE)!!
        val liteFeed = feed(prefix = "com.zhiliaoapp.musically.go:id/", player = "simplayer_api_player_view")
        assertEquals(tiktok.read(feed(), PHONE), lite.read(liteFeed, PHONE))
        assertNull(lite.read(feed(prefix = "com.zhiliaoapp.musically.go:id/"), PHONE))
    }

    // TikTok Lite on a tester's POCO (22 Nov 2026): the pet went away on every landscape video, and none counted. A landscape
    // video plays letterboxed, its player only as tall as the video, on a page that still fills the pager.
    @Test fun `a letterboxed landscape tiktok is still a reel`() {
        val lite = Detectors.forPackage(Detectors.TIKTOK_LITE)!!
        val liteFeed = { y: Int -> feed(y = y, prefix = "com.zhiliaoapp.musically.go:id/", player = "simplayer_api_player_view", landscape = true) }
        assertEquals(tiktok.read(feed(), PHONE), lite.read(liteFeed(0), PHONE))
        assertEquals(tiktok.read(feed(), PHONE), tiktok.read(feed(landscape = true), PHONE))
        // Mid-swipe it's still the viewer, so the pet stays, but nothing is read until the page settles
        assertEquals(ReelScreen(null, swiping = true), lite.read(liteFeed(-1000), PHONE))
        assertEquals(ReelScreen(null, swiping = true), lite.read(liteFeed(-300), PHONE))
    }

    @Test fun `a full width video that isn't on a full page isn't a tiktok reel`() {
        // A row in a list, such as a chat's video
        val row = Node(
            bounds = PHONE,
            children = listOf(
                Node(
                    className = RECYCLER,
                    bounds = Box(0, 200, 1080, 2160),
                    scrollable = true,
                    children = listOf(
                        Node(bounds = Box(0, 800, 1080, 1500), children = listOf(Node(viewId = tt + "player_view", bounds = Box(0, 800, 1080, 1400)))),
                    ),
                ),
            ),
        )
        assertNull(tiktok.read(row, PHONE))
        // No list around it at all
        val bare = Node(bounds = PHONE, children = listOf(Node(bounds = PHONE, children = listOf(Node(viewId = tt + "player_view", bounds = Box(0, 800, 1080, 1400))))))
        assertNull(tiktok.read(bare, PHONE))
    }

    @Test fun `a page with no list above its player is read a few levels up`() {
        // No ViewPager or RecyclerView class reported: the page is taken three levels above the player
        val tree = Node(
            bounds = PHONE,
            children = listOf(
                Node(
                    bounds = Box(0, 0, 1080, 2160),
                    children = listOf(
                        Node(
                            bounds = Box(0, 0, 1080, 2160),
                            children = listOf(
                                Node(viewId = tt + "player_view", bounds = Box(0, 0, 1080, 2160)),
                                Node(text = "@anna", bounds = Box(34, 1836, 445, 1898)),
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertEquals(ReelScreen("@anna"), tiktok.read(tree, PHONE))
    }

    private val igl = "com.instagram.lite:id/"
    private val instagramLite = Detectors.forPackage(Detectors.INSTAGRAM_LITE)!!

    private fun liteReel(author: String, top: Int, list: Box) = Node(
        bounds = Box(0, top, 1080, top + 2280).intersect(list),
        children = listOf(
            Node(viewId = igl + "video_view", bounds = Box(0, top + 300, 1080, top + 1700).intersect(list)),
            Node(text = author, bounds = Box(40, top + 1900, 500, top + 1960).intersect(list)),
        ),
    )

    @Test fun `instagram lite reels are the list at the top of the app`() {
        val list = Box(0, 0, 1080, 2280)
        val reels = Node(
            viewId = igl + "main_layout",
            bounds = list,
            children = listOf(Node(className = RECYCLER, bounds = list, scrollable = true, children = listOf(liteReel("anna", 0, list)))),
        )
        assertEquals(ReelScreen("anna"), instagramLite.read(reels, PHONE))
    }

    @Test fun `instagram lite's feed and stories play the same video but aren't reels`() {
        val main = Box(0, 0, 1080, 2280)
        val list = Box(0, 200, 1080, 2280)
        val feed = Node(
            viewId = igl + "main_layout",
            bounds = main,
            children = listOf(
                Node(text = "Instagram", bounds = Box(0, 0, 1080, 200)),
                Node(className = RECYCLER, bounds = list, scrollable = true, children = listOf(liteReel("anna", 200, list))),
            ),
        )
        assertNull(instagramLite.read(feed, PHONE))
        val story = Node(viewId = igl + "main_layout", bounds = main, children = listOf(Node(viewId = igl + "video_view", bounds = main)))
        assertNull(instagramLite.read(story, PHONE))
    }

    @Test fun `instagram lite's letterboxed landscape reel still counts`() {
        val list = Box(0, 0, 1080, 2280)
        val reel = Node(
            className = "android.widget.FrameLayout",
            bounds = list,
            children = listOf(
                Node(viewId = igl + "video_view", bounds = Box(0, 800, 1080, 1400)),
                Node(text = "anna", bounds = Box(40, 1900, 500, 1960)),
            ),
        )
        val reels = Node(viewId = igl + "main_layout", bounds = list, children = listOf(Node(className = RECYCLER, bounds = list, scrollable = true, children = listOf(reel))))
        assertEquals(ReelScreen("anna"), instagramLite.read(reels, PHONE))
    }

    // Facebook Lite's layouts, as fractions of the screen's height, from Scrolless's captures of Facebook Lite 535 on a
    // Pixel 8 Pro (Android 14) and a Pixel 9 Pro Fold (Android 16) emulator (its PR 217). Each step is the view group the
    // next one sits in; the last one holds the player, which has player of the screen's height.
    private val facebookLite = Detectors.forPackage(Detectors.FACEBOOK_LITE)!!

    private fun fbLite(list: Double, vararg holders: Pair<Double, Boolean>, player: Double, listScrolls: Boolean = true): Node {
        val fbl = "com.facebook.lite:id/"
        fun box(f: Double) = Box(0, 2400 - (2400 * f).toInt(), 1080, 2400)
        var inner = Node(viewId = fbl + "video_view", className = "android.widget.FrameLayout", bounds = box(player))
        for ((f, clickable) in holders.reversed()) {
            val text = if (f == holders.last().first) listOf(Node(text = "Anna Lee", bounds = Box(40, 2200, 500, 2260))) else emptyList()
            inner = Node(className = "android.view.ViewGroup", bounds = box(f), clickable = clickable, children = listOf(inner) + text)
        }
        return Node(bounds = PHONE, children = listOf(Node(className = RECYCLER, bounds = box(list), scrollable = listScrolls, children = listOf(inner))))
    }

    // The list's item around the player
    private fun Node.listItem(): ReelNode = child(0)!!.child(0)!!

    @Test fun `facebook lite reels count from the reels tab, the feed and a foldable`() {
        // Reels tab, under the tab bar: list > page > player's holder > player
        val tab = fbLite(0.88, 0.88 to false, 0.8 to false, player = 0.8)
        assertEquals(ReelScreen(null, page = tab.listItem().key), facebookLite.read(tab, PHONE))
        // A reel opened from the feed
        val feed = fbLite(0.93, 0.93 to false, 0.8 to false, player = 0.8)
        assertEquals(ReelScreen(null, page = feed.listItem().key), facebookLite.read(feed, PHONE))
        // A foldable's inner screen: the page holds the player
        val fold = fbLite(0.85, 0.85 to false, player = 0.85)
        assertEquals(ReelScreen(null, page = fold.listItem().key), facebookLite.read(fold, PHONE))
    }

    @Test fun `a facebook lite reel is its page, never its words`() {
        // Facebook Lite 539 (Pixel 8, 2026-11-25) draws the author and caption itself: the only words on a reel's
        // page are the play button's label and the time, the same on every reel. The player isn't in the tree's
        // walk, but a lookup by its id finds it in the frame around the play button.
        val reel = DumpNode.load("facebook_lite_539_reel") {
            it.replace(
                """resource-id="" class="android.widget.FrameLayout" package="com.facebook.lite" content-desc="" selected="false" clickable="false" long-clickable="false" scrollable="false" bounds="[0,348][1080,2268]"""",
                """resource-id="com.facebook.lite:id/video_view" class="android.widget.FrameLayout" package="com.facebook.lite" content-desc="" selected="false" clickable="false" long-clickable="false" scrollable="false" bounds="[0,348][1080,2268]"""",
            )
        }
        val seen = facebookLite.read(reel, PHONE)
        assertNull(seen?.fingerprint)
        // The page: the list's item that holds the player
        val list = reel.findByViewId("com.facebook.lite:id/root_layout").single().child(6)!!
        assertEquals(list.child(0)!!.key, seen?.page)
    }

    @Test fun `facebook lite feed videos aren't reels`() {
        // A phone: the post around the player can be clicked
        assertNull(facebookLite.read(fbLite(0.83, 0.59 to false, 0.59 to true, player = 0.49), PHONE))
        // A foldable: a feed video fills the feed, so only the click tells it apart
        assertNull(facebookLite.read(fbLite(0.8, 0.8 to false, 0.8 to true, player = 0.8), PHONE))
        assertNull(facebookLite.read(fbLite(0.8, 0.66 to true, player = 0.66), PHONE))
    }

    @Test fun `facebook lite's more videos list, stories and carousels aren't reels`() {
        // More videos: the post holds a header and buttons too, so the player never fills it
        assertNull(facebookLite.read(fbLite(0.93, 0.48 to false, player = 0.25), PHONE))
        assertNull(facebookLite.read(fbLite(0.93, 0.83 to false, player = 0.68), PHONE))
        assertNull(facebookLite.read(fbLite(0.93, 0.93 to false, player = 0.8), PHONE))
        // A list that doesn't scroll, and a small carousel of reel previews
        assertNull(facebookLite.read(fbLite(0.88, 0.88 to false, player = 0.8, listScrolls = false), PHONE))
        assertNull(facebookLite.read(fbLite(0.3, 0.3 to false, player = 0.3), PHONE))
        // A story: no list around the player
        val story = Node(
            bounds = PHONE,
            children = listOf(Node(className = "android.view.ViewGroup", bounds = PHONE, children = listOf(Node(viewId = "com.facebook.lite:id/video_view", bounds = PHONE)))),
        )
        assertNull(facebookLite.read(story, PHONE))
    }

    @Test fun `youtube kids and revanced are read as youtube is`() {
        val youtube = YouTubeShortsDetector.read(DumpNode.load("youtube_shorts_1"), PHONE)
        assertNotNull(youtube?.fingerprint)
        val kids = DumpNode.load("youtube_shorts_1") { it.replace("com.google.android.youtube:id/", "com.google.android.apps.youtube.kids:id/") }
        assertEquals(youtube, Detectors.forPackage(Detectors.YOUTUBE_KIDS)!!.read(kids, PHONE))
        val revanced = Detectors.forPackage(Detectors.REVANCED)!!
        // Its ids may carry either package's name
        assertEquals(youtube, revanced.read(DumpNode.load("youtube_shorts_1"), PHONE))
        val renamed = DumpNode.load("youtube_shorts_1") { it.replace("com.google.android.youtube:id/", "app.revanced.android.youtube:id/") }
        assertEquals(youtube, revanced.read(renamed, PHONE))
        assertNull(revanced.read(DumpNode.load("youtube_home"), PHONE))
    }

    @Test fun `every new app has a detector and a short name`() {
        val apps = listOf(
            Detectors.TIKTOK, Detectors.TIKTOK_ASIA, Detectors.DOUYIN, Detectors.TIKTOK_LITE,
            Detectors.INSTAGRAM_LITE, Detectors.FACEBOOK_LITE, Detectors.YOUTUBE_KIDS, Detectors.REVANCED,
        )
        for (app in apps) {
            assertNotNull(app, Detectors.forPackage(app))
            assertNotNull(app, Detectors.shortName(app))
        }
        assertEquals("tiktok", Detectors.shortName(Detectors.TIKTOK_ASIA))
    }

    private companion object {
        val PHONE = DumpNode.PHONE
        const val RECYCLER = "androidx.recyclerview.widget.RecyclerView"
    }
}

// A hand-made node with its parent linked, full screen unless told otherwise
private class Node(
    override val viewId: String? = null,
    override val text: String? = null,
    override val className: String? = null,
    override val bounds: Box = DumpNode.PHONE,
    private val children: List<Node> = emptyList(),
    override val clickable: Boolean = false,
    override val scrollable: Boolean = false,
) : ReelNode {
    override val description: String? = null
    override val key: Any get() = this
    override var parent: Node? = null
        private set

    init {
        children.forEach { it.parent = this }
    }

    // A copy with more children (a node keeps one parent, so the old ones are rebuilt)
    fun with(more: List<Node>): Node = Node(viewId, text, className, bounds, children.map { it.copy() } + more, clickable, scrollable)

    private fun copy(): Node = Node(viewId, text, className, bounds, children.map { it.copy() }, clickable, scrollable)

    override val childCount: Int get() = children.size
    override fun child(index: Int): ReelNode = children[index]
    override fun findByViewId(id: String): List<ReelNode> =
        (listOf(this).filter { it.viewId == id } + children.flatMap { it.findByViewId(id) })
}
